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
  └ TransferConfig.from(cfg) → 冻结的 TransferConfig 快照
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
| `network` | Six packets: program text, label add/set/clear, highlight, navigate |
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

---

# 架构（中文）

## 1. 三条独立主线

| 主线   | 起点                      | 终点                                 |
|------|-------------------------|------------------------------------|
| 程序加载 | 玩家把**指令内存**放进控制器槽位      | 控制器知道"程序能解析"，`programRevision + 1` |
| 程序运行 | 服务端 tick                | 调度器发事件 → 会话 → 处理器 → `API.*`        |
| 物品搬运 | 处理器里调 `API.IO.transfer` | 源方块少一组、目标方块多一组                     |

三条路线的唯一交叉：`ProgramContextImpl`。脚本拿到的所有能力都挂在它上面。

## 2. 角色分工

| 角色 | 物品 / 方块 | 职责 | 存储 |
|---|---|---|---|
| 程序载体 | `instruction_ae:memory`（`item/Memory`） | 只存 `text` / `lang` | 物品 NBT |
| 标签载体 | `instruction_ae:memory_card`（`item/MemoryCard`） | 只存 `labels` / `labelNow` | 物品 NBT |
| 执行者 | `instruction_ae:logistics_controller` | 编译校验、会话、事件、搬运 | 运行态不落盘 |

四条硬规则：

1. 控制器 NBT **不含**程序文本；程序只有一份，在内存物品上。
2. 内存卡永远不进控制器槽位，也不参与编译，只通过右键把标签交过去。
3. 拔掉内存 = 程序卸载（停执行、关会话）；拔掉内存卡只影响标签。
4. 运行态（会话、处理器、队列）一律不写存档。

## 3. 执行链路

```
BlockEntity#onLoad
  └ ProgramRuntimeRegistry.register(be)        // 建 runtime，订阅 tick
       └ ProgramRuntime                        // 相位 / 队列 / 会话 / revision

ServerTickEvent(END)
  └ ProgramScheduler.onServerTick
      for 每个 ServerLevel → Registry.all(level)      // 快照
        ├ BE 已移除            → unregister
        ├ isDue && isRunnable  → EventBus.publish(ProgramTickEvent)
        └ drain()              → dispatch → session.dispatch(context, event)
                                    └ EventRegistry.matching(topic)
                                        └ 处理器 → API.*

API.IO.transfer
  └ TransferConfig.from(cfg) → 冻结的 TransferConfig 快照
      └ StoragePort.openPort ──PortCache──> ResourcePort
          └ TransferPlanner.plan   // 全部 simulate，产出 List<Move>
              └ TransferExecutor   // 逐 Move：extract → insert，失败即停
                  └ TransferResult
```

## 4. 包职责

| 包 | 职责 |
|---|---|
| `block` / `blockentity` | 控制器方块（外观、交互、破坏掉落）与实体（内存槽、升级、标签、程序校验） |
| `item` | `Memory`（程序）与 `MemoryCard`（标签） |
| `menu` / `screen` | AE2 菜单与界面：控制器、编程页、标签页 |
| `network` | 6 个封包：程序文本、标签增删改、高亮、导航 |
| `program/event` | 事件接口、tick 事件、有界队列、总线 |
| `program/runtime` | 调度器、运行时、注册表、相位数学 |
| `program/program` | 语言注册表、`ProgramSession`、`ProgramContext`、预算、异常 |
| `program/langs/JavaScript` | Graal 集成：语言、会话、处理器表、`API` 门面 |
| `program/services/transfer` | 传输核心：配置、计划、执行、端口、缓存 |
| `program/services/resource` | 资源键、解析器、注册表、`ResourceStack` |
| `program/services/script_class` | 脚本句柄：`ScriptBlock`、`ScriptMEStorage` |
| `program/services/storage` | `StoragePort`（脚本持有的"位置"） |
| `client` | 高亮、导航、渲染类型 |
| `datagen` | 方块状态、模型、掉落、配方、标签 |

## 5. 关键类

### 事件与运行时

| 类 | 职责 |
|---|---|
| `ProgramEvent`（sealed） | 事件契约：`topic` / `gameTime` / `sequence` |
| `ProgramTickEvent` | 目前唯一的实现，topic = `"tick"`，表示"轮到你了" |
| `ProgramEventSink` | 能收事件的东西：`subscribedTopics()` + `queue()` |
| `EventQueue` | 每 runtime 一个，容量 256，满了丢最旧并计数 |
| `EventBus` | 按 topic 投递、未订阅直接丢、pending tick 去重；只入队不执行 |
| `TickSchedule` | `phaseOf(hash)` / `isDue(gameTime, phase)` 纯函数 |
| `ProgramRuntime` | 一台控制器的运行态：相位、队列、会话、订阅、revision；有处理器 topic 上每个事件扣电 |
| `ProgramRuntimeRegistry` | `维度 + 坐标 → runtime`，幂等注册/注销、关卡清理 |
| `ProgramScheduler` | 唯一的服务端 tick 钩子，负责发事件、drain、40 毫秒共享脚本预算、runtime 间轮转 |

### 语言与会话

| 类 | 职责 |
|---|---|
| `ProgramLanguage` | `validate(源码)` + `openSession(源码, ctxSupplier)` |
| `JavaScriptLanguage` | Graal 引擎、沙箱 `HostAccess`、语法检查、看门狗 |
| `JavaScriptSession` | 常驻 `Context`、事件派发、`isStateful`、中断即作废 |
| `EventRegistry` | `API.on/once/off` 的落地；间隔按**事件个数**计数；存的是与语言无关的 `ProgramFunction` |
| `ProgramHost` | 抽象方块实体基类：程序状态、标签、所有者、预算、运行时注册、内部 AE 能源缓存（FE 输入） |
| `API` + `WorldAPI`/`IOAPI`/`MEAPI`/`ResourceAPI`/`TransConfigAPI` | 脚本门面，入口统一检查预算 |
| `ProgramContext` / `ProgramContextImpl` | 脚本看到的世界视图（level/pos/ME/labels/owner/budget） |

### 数据与传输

| 类 | 职责 |
|---|---|
| `StoragePort` | 只描述位置，不持有 handler |
| `ScriptBlock` / `ScriptMEStorage` | 方块与 ME 的脚本句柄 |
| `ResourcePort` + `port/*` | 真正干活的端点，handler 在创建时绑定 |
| `TransferConfig` | 可变 builder；`freeze()` 返回 planner/executor 使用的不可变快照 |
| `TransferPlanner` / `TransferExecutor` | 先全量模拟出计划，再逐 Move 搬运 |
| `TransferResult` | 状态、数量、丢失量、失败位置、原因码 |

## 6. 约束（破了就会出事）

1. **只在服务端线程**：调度、脚本、传输全单线程，无锁。
2. **`HostAccess` 不能改成 `ALL`**：现在是 `EXPLICIT + allowArrayAccess + allowListAccess`。
3. **`transfer` 包不依赖 `script_class` / `langs`**：方向是 `langs → transfer → resource/program`。
4. **`program/runtime` 不直接 import `langs/JavaScript`**：语言能力一律走 `ProgramLanguage`。
5. **程序文本是唯一真相**：控制器只存 `programValid` + `programRevision`。

## 7. 会话生命周期

| 时机 | 动作 | 状态 |
|---|---|---|
| 插入内存 / 程序重存 | `recompile()`：`revision + 1`，只做语法校验 | 会话在下一个 tick 重建，脚本状态丢失 |
| 第一个 tick（网格活跃、程序可解析） | `openSession`：执行一次顶层代码 | 处理器登记完成 |
| 之后每个 tick | 只派发事件，顶层代码不再执行 | 保留 |
| 网格断频道/断电 | `isRunnable()` 变假，不发 tick | 会话保留，状态不丢 |
| 被看门狗打断（`maxMillis + 200ms`） | 会话作废 | 下一个 tick 重建，状态丢失 |
| 拔内存 / 拆方块 / 区块卸载 | `unregister` → `unsubscribe` + `close()` | 全部丢弃 |

## 8. 动态订阅

运行时只订阅**脚本真正注册过**的 topic：会话打开后和每次 dispatch 之后都会从 `EventRegistry` 重新读一遍，
变了就重新 `subscribe`。`tick` 是例外，永远订阅——它是打开会话的心跳，不能依赖一个还不存在的处理器。
