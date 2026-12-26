# Extending

Four common changes; following the order avoids missing a step.

---

## 1. Add an event topic

### 1.1 Define the event

```java
public record XXXEvent(boolean active, long gameTime, long sequence)
        implements ProgramEvent {
    public static final String TOPIC = "xxx";

    @Override
    public String topic() {
        return TOPIC;
    }
}
```

### 1.2 Register it on the sealed interface

Add it to `permits` in `program/event/ProgramEvent.java`.

### 1.3 Find the publish site

Publish where the thing actually happens; the event carries no business logic.

`runtimeOf` checks the block entity identity. A null result means the controller is not registered
(client side, or already unloaded), so just skip.

### 1.4 Subscription is automatic

**Do not** edit `subscribedTopics()`. Once a script calls `API.on("xxx", fn)`, the runtime adds the
topic at the end of the next dispatch; controllers without such a handler never receive it.

The only exception is `tick`: it is permanently subscribed because it is the heartbeat that opens
the session.

### 1.5 Decide whether it runs the script

`ProgramRuntime.dispatch` treats every topic the same: it checks the grid and the program,
opens the session if needed, resets the dispatch budget and calls `session.dispatch`. There is
no per-topic gate to add.

The scheduler only applies the controller's tick phase to `tick`. Publish any other event yourself
from where it happens; the scheduler drains it on its next pass. Do not delay it until the
controller's tick phase — that would make a rare event wait for the wrong reason.

### 1.6 Decide the coalescing strategy

High-frequency events (redstone, block break, ME changes) need three decisions up front, otherwise
the 256-slot queue starts dropping:

- **coalesce key**: at most one event per `(topic, key)` per tick;
- **per-tick cap**: e.g. at most 8 events per runtime per tick;
- **throttle window**.

Prefer synthesising the event (sample + debounce + threshold) over forwarding a raw callback.

### 1.7 Verify

The log should only show entries on state changes, not every tick.

---

## 2. Add a resource type

1. `ResourceType.register("xxx")` (see the existing `ITEM/FLUID/ENERGY`).
2. Implement `ResourceKey` and `ResourceParser`, register the parser in `InstructionAE.commonSetup`.
3. Implement a `ResourcePort` (or a factory) and register it in `ResourceTransferRegistries`.
   `insert`/`extract` must return the amount actually changed, within `0..stack.amount()`;
   `simulate*` must return how much that request would change, not the handler's total capacity.
   The executor compensates when a port returns more than requested and reports the loss.
4. Add a constructor to `ResourceAPI` (see `item()` / `fluid()` / `energy()`).
5. Add language entries, recipes and documentation.

---

## 3. Add a script API

1. Add the method to the matching `*API` class; it **must** be annotated with `@HostAccess.Export`.
2. Check `ctx.budget().checkTime()` at the entry; add `consumeOperation()` if it moves resources.
3. Returning arrays is fine (array/list indexing is enabled). For objects, export every member used.
4. Convert incoming objects into concrete types before the business layer; never pass a `Value` into
   the transfer layer.

---

## 4. Add a config key

1. Add the field + getter + fluent setter to `TransferConfig` (return `this`, call `checkMutable()`).
2. Copy the new field in `TransferConfig.copy()` — that is what `freeze()` snapshots.
3. Register the key with `.key(name, parser, setter)` on `TransferConfig.CONVERTER` and extend `KNOWN_KEYS`.
4. Snapshot at the `IOAPI` entry; never read the script's builder inside planner/executor.

---

## 5. Manual testing

1. A program with `API.on("tick", ...)` runs every second;
2. A program with only top-level code runs once and logs `registered no event handlers`;
3. Cutting the channel stops it immediately, restoring continues (state preserved);
4. Saving a new program rebuilds the session and resets state;
5. Walking out of the chunk and relogging does not double-run or leak contexts.

When touching the event layer, add one more: controllers that did not register the topic must show no
change in logs or timing.
