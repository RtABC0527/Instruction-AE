# Architecture

## 1. Three independent flows

| Flow | Start | End |
|---|---|---|
| Program loading | Player inserts an **instruction memory** into the controller slot | The controller knows the program parses, `programRevision + 1` |
| Program execution | Server tick | Scheduler publishes an event → session → handler → `API.*` |
| Item transfer | A handler calls `API.IO.transfer` | The source block loses a stack, the target gains one |

The three flows meet in exactly one place: `ProgramContextImpl`. Everything a script can do hangs
off it.

## 2. Roles

| Role | Item / block | Responsibility | Storage |
|---|---|---|---|
| Program carrier | `instruction_ae:memory` (`item/Memory`) | Stores `text` / `lang` only | Item NBT |
| Label carrier | `instruction_ae:memory_card` (`item/MemoryCard`) | Stores `labels` / `labelNow` only | Item NBT |
| Executor | `instruction_ae:logistics_controller` | Validation, session, events, transfer | Nothing persisted |

Four rules that must hold:

1. The controller NBT **never** contains program text; the program exists only on the memory item.
2. The memory card never enters the controller slot and never participates in compilation; it only
   hands labels over on right click.
3. Removing the memory unloads the program (stops execution, closes the session); removing the card
   only affects labels.
4. Runtime state (session, handlers, queue) is never written to disk.

## 3. Execution chain

```
BlockEntity#onLoad
  └ ProgramRuntimeRegistry.register(be)        // create runtime, subscribe to tick
       └ ProgramRuntime                        // phase / queue / session / revision

ServerTickEvent(END)
  └ ProgramScheduler.onServerTick
      for each ServerLevel → Registry.all(level)      // snapshot
        ├ be removed           → unregister
        ├ isDue && isRunnable  → EventBus.publish(ProgramTickEvent)
        └ drain()              → dispatch → session.dispatch(context, event)
                                    └ EventRegistry.matching(topic)
                                        └ handler → API.*

API.IO.transfer
  └ TransferConfig.from(cfg) → frozen TransferConfig snapshot
      └ StoragePort.openPort ──PortCache──> ResourcePort
          └ TransferPlanner.plan   // all simulate calls, produces List<Move>
              └ TransferExecutor   // per Move: extract → insert, fail-fast
                  └ TransferResult
```

## 4. Packages

| Package | Responsibility |
|---|---|
| `block` / `blockentity` | Controller block (look, interaction, drops) and entity (memory slot, upgrades, labels, validation) |
| `item` | `Memory` (program) and `MemoryCard` (labels) |
| `menu` / `screen` | AE2 menu and screens: controller, program editor, label editor |
| `network` | Three packets: program text, memory-card label action, block highlight |
| `program/event` | Event interface, tick event, bounded queue, bus |
| `program/runtime` | Scheduler, runtime, registry, phase math |
| `program/program` | Language registry, `ProgramSession`, `ProgramContext`, budget, exceptions |
| `program/langs/JavaScript` | Graal integration: language, session, handler registry, `API` facade |
| `program/services/transfer` | Transfer core: config, plan, executor, ports, cache |
| `program/services/resource` | Resource keys, parsers, registry, `ResourceStack` |
| `program/services/script_class` | Script handles: `ScriptBlock`, `ScriptMEStorage` |
| `program/services/storage` | `StoragePort` (a location a script can hold) |
| `client` | Highlight, navigation, render types |
| `datagen` | Blockstates, models, loot, recipes, tags |

## 5. Key classes

### Events and runtime

| Class | Responsibility |
|---|---|
| `ProgramEvent` (sealed) | Event contract: `topic` / `gameTime` / `sequence` |
| `ProgramTickEvent` | The only implementation for now, topic `"tick"`, means "your turn" |
| `ProgramEventSink` | Something that can receive events: `subscribedTopics()` + `queue()` |
| `EventQueue` | One per runtime, capacity 256, drops the oldest and counts it |
| `EventBus` | Topic routing, drops unsubscribed topics, coalesces pending ticks; queues only |
| `TickSchedule` | Pure `phaseOf(hash)` / `isDue(gameTime, phase)` |
| `ProgramRuntime` | Per-controller state: phase, queue, session, subscription, revision; pays energy per event on a handled topic |
| `ProgramRuntimeRegistry` | `dimension + pos → runtime`, idempotent register/unregister, level cleanup |
| `ProgramScheduler` | The single server tick hook: publish, drain, enforce the shared 40 ms script budget, round-robin between runtimes |

### Language and sessions

| Class | Responsibility |
|---|---|
| `ProgramLanguage` | `validate(source)` + `openSession(source, contextSupplier)` |
| `JavaScriptLanguage` | Graal engine, sandboxed `HostAccess`, syntax check, watchdog |
| `JavaScriptSession` | Persistent `Context`, event dispatch, `isStateful`, dies when interrupted |
| `EventRegistry` | Backing store for `API.on/once/off`; intervals count **events**; stores language-neutral `ProgramFunction` |
| `ProgramHost` | Abstract block-entity base: program state, labels, owner, budget, runtime registration, internal AE power cache (FE input) |
| `API` + `WorldAPI`/`IOAPI`/`MEAPI`/`ResourceAPI`/`TransConfigAPI` | Script facade, budget checked at every entry |
| `ProgramContext` / `ProgramContextImpl` | The world view a script sees (level/pos/ME/labels/owner/budget) |

### Data and transfer

| Class | Responsibility |
|---|---|
| `StoragePort` | Describes a location, never owns a handler |
| `ScriptBlock` / `ScriptMEStorage` | Script handles for blocks and the ME network |
| `ResourcePort` + `port/*` | The endpoints that do the real work; handler bound at creation |
| `TransferConfig` | Mutable builder; `freeze()` returns the immutable snapshot used by planner/executor |
| `TransferPlanner` / `TransferExecutor` | Plan with all simulate calls, then move per `Move` |
| `TransferResult` | Status, amounts, lost amount, failure position, reason code |

## 6. Constraints

1. **Server thread only**: scheduling, scripting and transfer are single threaded, no locks.
2. **Never set `HostAccess` to `ALL`**: it is `EXPLICIT + allowArrayAccess + allowListAccess`.
3. **`transfer` must not depend on `script_class` / `langs`**: direction is `langs → transfer → resource/program`.
4. **`program/runtime` must not import `langs/JavaScript`**: go through `ProgramLanguage`.
5. **Program text is the single source of truth**: the controller only stores `programValid` + `programRevision`.

## 7. Session lifecycle

| Moment | Action | State |
|---|---|---|
| Memory inserted / program re-saved | `recompile()`: `revision + 1`, syntax check only | Session rebuilt on the next tick, script state lost |
| First tick (grid active, program parses) | `openSession`: top level runs once | Handlers registered |
| Every tick after that | Events dispatched only, top level no longer runs | Preserved |
| Grid loses power/channel | `isRunnable()` false, no tick published | Session kept, state preserved |
| Watchdog interrupts (`maxMillis + 200ms`) | Session discarded | Rebuilt next tick, state lost |
| Memory pulled / block broken / chunk unloaded | `unregister` → `unsubscribe` + `close()` | Everything dropped |

## 8. Dynamic subscription

A runtime subscribes only to the topics its script actually registered. After the session opens and
after every dispatch it re-reads `EventRegistry`, and re-subscribes when the set changed. `tick` is
the exception: it is always subscribed, because it is the heartbeat that opens the session and cannot
depend on a handler that does not exist yet.
