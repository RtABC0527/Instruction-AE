# Changelog

## [Unreleased] — 2026-12-11（缩短注册 id 与类名）

### Breaking Changes

- 注册 id 变更，**旧存档里的方块与物品会变成未知方块/物品**：
  - 方块 `instruction_ae:instruction_logistics_controller` → `instruction_ae:logistics_controller`
  - 方块实体 `instruction_logistics_controller_block_entity` → `logistics_controller_block_entity`
  - 物品 `instruction_memory` → `memory`、`instruction_memory_card` → `memory_card`
  - 菜单 `instruction_logistics_controller_menu` → `logistics_controller_menu`
- 资源路径同步：方块模型 `models/block/logistics_controller.json`（贴图引用改成 `block/logistics_controller/*`）、
  界面背景 `guis/logistics_controller.png`、AE2 界面描述 `screens/logistics_controller.json`、指南页。
- 翻译 key 同步：`gui.instruction_ae.*.logistics_controller.*`、`*.memory_card.*`、`error.instruction_ae.no_memory`。

### Changed

- 类名缩短：`InstructionLogisticsControllerBlock(Entity)` → `LogisticsControllerBlock(Entity)`、
  `InstructionMemoryCard` → `MemoryCard`、`InstructionLogisticsControllerMenu` → `LogisticsControllerMenu`、
  `InstructionLogisticsControllerScreen` / `InstructionMemoryCardScreen` → `LogisticsControllerScreen` / `MemoryCardScreen`。
- 注册字段同步：`ModItems.MEMORY` / `MEMORY_CARD`、`ModBlocks.LOGISTICS_CONTROLLER`、
  `ModBlockEntities.LOGISTICS_CONTROLLER_BLOCK_ENTITY`、`ModMenus.LOGISTICS_CONTROLLER_MENU`。
- 菜单类型 id 同步为 `logistics_controller`。

### Notes

- 方块模型里的贴图路径与菜单 id 是最容易漏的两处：前者漏了是紫黑格，后者漏了是开不了界面。
- 旧世界不会自动迁移，开发期建议新建世界验证。

---

## [Unreleased] — 2026-12-11（动态订阅）

### Changed

- `ProgramRuntime.subscribedTopics()` 不再硬编码 `tick`：会话打开后从 `HandlerRegistry` 读取脚本真正注册的
  topic，并在每次 dispatch 之后重新对齐；运行期调用 `API.on` / `API.off` 也会即时生效。
- 没有处理器的 topic 不会进队列——这决定了以后加 `me:*`、`redstone:*` 这类高频事件时，不会让每台控制器都付队列成本。
- `tick` 始终订阅：它是打开会话的心跳，不能依赖一个尚未注册的处理器。
- 新增 `HandlerRegistry.topics()` 与 `ProgramSession.subscribedTopics()`。
- `ProgramRuntime.runTick` 同时捕获 `RuntimeException`，避免单个会话的意外异常掀翻整个调度循环。

---

## [Unreleased] — 2026-12-06（事件驱动：调度器 + `API.on` + 移除反复执行）

把「控制器自己每 20 tick 轮询一次」改成「一个调度器发事件、脚本用处理器响应」。
现在**没有**"每次重跑整段程序"的路径了。

### Added

**事件层（`program/event`）**

- `ProgramEvent`：sealed 事件接口（`topic` / `gameTime` / `sequence`）。
- `ProgramTickEvent`：目前唯一的事件实现，topic = `"tick"`，只表示"轮到这台控制器了"。
- `ProgramEventSink`：事件消费者契约（`subscribedTopics()` + `queue()`），抽出来是为了让总线能脱离 Minecraft 测试。
- `EventQueue`：每 runtime 一个、容量 256 的环形队列；满了丢最旧并计数，不抛异常。
- `EventBus`：按 topic 投递、未订阅直接丢弃、pending tick 去重；只入队，从不执行脚本。

**运行时层（`program/runtime`）**

- `TickSchedule`：纯函数 `phaseOf(hash)` / `isDue(gameTime, phase)`，与原 tick 公式逐字一致。
- `ProgramRuntime`：一台控制器的全部运行态（相位、队列、会话、程序 revision）。
- `ProgramRuntimeRegistry`：`维度 + 坐标 → runtime`，幂等注册/注销、关卡卸载清理、`runtimeOf(be)` 反查。
- `ProgramScheduler`：唯一的服务端 tick 钩子；按相位发 tick、drain 队列、统计耗时。

**会话层（`program/services/program` + `langs/JavaScript`）**

- `ProgramSession`：有状态程序接口（`isStateful` / `dispatch` / `isUsable` / `close`）。
- `ProgramLanguage.openSession(...)`：语言层入口；`compile(...)` 改为 `validate(...)`（只校验语法，不返回可执行体）。
- `JavaScriptSession`：一次 eval 的常驻 Graal Context；每次 dispatch 重建 `API` 并注入事件对象；
  看门狗在 `maxMillis + 200ms` 时中断，中断后会话作废、下个 tick 重建。
- `HandlerRegistry`：`API.on/once/off` 的落地；间隔语义为 `gameTime % interval == 0`。
- 脚本 API：`API.on(topic, fn)`、`API.on(topic, interval, fn)`、`API.once(topic, fn)`、`API.off(handle)`。

**测试与文档**

- `src/test`：`EventQueueTest`、`EventBusTest`、`TickScheduleTest`、`HandlerRegistryTest`，全部是纯 Java。
- `docs/event-driven-architecture.md`、`docs/p0-implementation-checklist.md`、`docs/architecture-walkthrough.md`。

### Changed

- 控制器方块不再提供 `BlockEntityTicker`（`getTicker` 返回 `null`），执行权只归 `ProgramScheduler`。
- `LogisticsControllerBlockEntity`：删除静态 `tick` 与 `cachedProgramExecutor`，
  新增 `isProgramValid()` / `getProgramRevision()` / `isGridActive()` / `getBudget()`；
  `onLoad` 注册 runtime，`setRemoved` / `onChunkUnloaded` 注销并关闭会话。
- 每次 dispatch 前 `budget.reset()`；预算数值未变（`10 + 速度卡` ms、`200 + 10×速度卡` 次操作）。
- 程序文本变更时 `programRevision + 1`，运行时据此丢弃旧会话并重建。

### Removed

- `ProgramExecutor` 接口与 `JavaScriptLanguage.execute(...)`（那套"新建 Context 全量重跑"的静态执行路径）。
- `ProgramRuntime` 的 `STATEFUL` / `LEGACY` 双模式与探测期临时执行逻辑。

### Breaking Changes

- **顶层代码不再每个 tick 执行**。程序在会话打开时跑一次，之后只有 `API.on` 注册的处理器响应事件。
  周期逻辑必须自己包起来：
  ```js
  API.on("tick", () => { /* 原来写在顶层的东西 */ });
  ```
- 依赖"每次重跑自动清空变量"的脚本行为会变：变量现在跨事件保留。
- Java 侧：`ProgramLanguage.compile(...)` 删除；`getCachedProgramExecutor()` 删除；
  `ProgramExecutor` 类型不复存在。

### Notes

- 没有任何处理器的程序只会执行一次，并在日志里留一条提示——这是预期行为。
- 会话构建失败会被记住，不会每 tick 重试（否则等于把反复执行从后门放回来）。
- 处理器抛异常只记日志、会话保留；被看门狗中断则整段状态丢失。
- 处理器里请直接用全局 `API`，不要缓存 `API` 对象：每次 dispatch 都会换一个新的。
- 目前只有 `tick` 一个 topic；`grid:state` / `memory:changed` / `labels:applied` 尚未接入。
- 中间曾实现过 `STATEFUL/LEGACY` 双模式，同日被移除，未形成稳定行为。

### 迁移对照

| 旧写法 | 新写法 |
|---|---|
| 顶层直接 `API.IO.transfer(...)` | `API.on("tick", () => { ... })` |
| 用全局变量记"第几次执行" | 顶层 `let`，处理器里读写（现在真的会保留） |
| 靠每次重跑重置状态 | 显式重置，或 `API.off(handle)` 后重新注册 |
| 定时执行 | `API.on("tick", 20, fn)`（`gameTime % 20 == 0`） |
| 只跑一次 | `API.once("tick", fn)` 或直接写在顶层 |

---

## [Unreleased] — 2026-12-05

本轮改动集中在 **transfer（存取传输）层** 和 **脚本运行环境**：重写搬运流程、把配置改成对象传参、
修掉脚本读不到 Java 数组的 bug、让标签提交不再静默。

### Added

**传输层（`program/services/transfer`）**

- `ResourcePort`：绑定好 handler 的存储端点，一次转移内复用，不再每批重新解析 capability。
- `ResourceTransfer`：端点工厂（函数式接口），替代原先"又做解析又做 IO"的接口。
- `ResourceTransferRegistries`：按 `ResourceType` 注册端点工厂。
- `TransferOptions`：`TransferConfig` 的不可变快照，转移开始时取一次，之后改 cfg 不影响已提交的转移。
- `TransferPlan` / `TransferPlan.Move`：计划与最小搬运单元。
- `TransferPlanner`：计划阶段一次性做完所有 simulate，产出可选执行单元。
- `TransferExecutor`：执行阶段，负责搬运、回滚与结果判定。
- `TransferConfigs`：把脚本传进来的 `null` / `TransferConfig` / JS 对象转换成配置。
- `PortCache`：一次脚本运行内的端点缓存（坐标 + 资源类型 + 进出面）。
- `port/ItemBlockPort`、`port/FluidBlockPort`、`port/EnergyBlockPort`、`port/MEStoragePort`：四种端点的具体实现。

**结果与诊断**

- `TransferResult.getReasonCode()`：结构化失败原因（`SRC_EMPTY`、`ROLLBACK`、`BUDGET` 等）。
- `TransferResult.getLost()`：回滚失败时真正丢失的量。
- `TransferResult.getFailedAt()`：出问题的 `Move` 下标。
- `ProgramExecutionBudget.remainingOperations()`：剩余操作数，供计划阶段截断。

**标签提交反馈**

- 记忆卡右键控制器后显示统计：`已写入 %s 个标签、%s 个方块`。
- 空标签被忽略时提示：`有 %s 个标签没有绑定方块，已忽略`。
- 完全无可用标签时提示：`记忆卡上没有可用标签，控制器保留原有数据`。
- 语言文件新增 `info.instruction_ae.labels_applied`、
  `warn.instruction_ae.empty_labels_ignored`、`warn.instruction_ae.no_usable_labels`（`zh_cn` / `en_us` 各一份）。

### Changed

- **IOAPI**：四个 `transfer` 重载签名不变，最后一个参数由 `TransferConfig` 改为 `Object`；
  内部统一走「解析配置 → 开端点 → 计划 → 执行」。
- **配置改为对象传参**：`API.IO.transfer(a, b, stack, { batchMax: 8, insertSide: "up" })`。
  键名大小写不敏感、忽略下划线（`batch_max` 等价于 `batchMax`）；未知键抛异常并列出合法键。
  传 `null` 表示全部默认值。
- **`StoragePort`**：`asIOPort(ProgramContext)` → `openPort(Level, ResourceType, TransferOptions, PortCache)`；
  `ScriptBlock`、`ScriptMEStorage` 同步实现。
- **`TransferConfig` / `TransferResult`**：从 `program/services/script_class` 迁入 `program/services/transfer`
  （合并 `TransferOutcome` 后，执行器直接返回 `TransferResult`，避免包循环依赖）。
- **预算语义**：每个 `Move` 消耗一次 `consumeOperation()`；计划阶段发现 Move 数超过剩余预算时**截断**，
  而不是让整次转移失败。
- **执行语义**：失败即停（fail-fast），单个 `Move` 内 `extract` 必配 `insert`，插不进去则尽量塞回源。
- **`InstructionAE`**：资源传输注册改为 `ResourceType → 工厂`（`ItemBlockPort::open` 等）。
- **`LogisticsControllerBlockEntity.setLabels`**：返回值 `void` → `boolean`，
  只接受非空标签条目，全空时拒绝并保留原有数据。
- **代码风格**：新增/修改的注释与 Javadoc 统一为英文；`insert0`/`extract0` 重命名为 `rawInsert`/`rawExtract`。

### Removed

- `program/services/IO/` 整包：`IOPort`、`BlockIOPort`、`MEIOPort`、`TransferServices`。
- `resource/resource/ResourceTransfer`、`resource/resource/ResourceTransferRegistries`。
- `resource/item/ItemResourceTransfer`、`resource/fluid/FluidResourceTransfer`、`resource/energy/EnergyResourceTransfer`。
- `transfer/TransferOutcome`：`Status` / `FailureReason` 合并进 `TransferResult`。
- `TransferConfig.totalMax` / `totalMin`：转移量只由传入的 `amount` 决定，由脚本自行计算。
- `TransferConfig.batchMin`：从未参与计划，属于死字段；`validate()` 一并删除。
- `TransferResult.FailureReason.TOTAL_MIN`：随 `totalMin` 移除。

### Fixed

- **脚本读不到 Java 数组**（`getBlocksByLabel("src")[0]` 恒为 `undefined`）：
  `HostAccess.EXPLICIT` 默认关闭数组/列表元素访问。`JavaScriptLanguage` 改为
  `HostAccess.newBuilder(HostAccess.EXPLICIT).allowArrayAccess(true).allowListAccess(true)`，
  保留成员白名单，只放开下标访问。同时修复 `API.ME.list(...)` 与 `ScriptBlock.getTags()`。
- **空白记忆卡右键会清空控制器标签**：`setLabels` 现在过滤空条目并拒绝全空输入。
- **标签提交完全静默**：提交、忽略、拒绝三种结果都会有提示。

### Breaking Changes

- 脚本里调用 `cfg.totalMax(...)`、`cfg.totalMin(...)`、`cfg.batchMin(...)` 会抛 `TypeError`。
- `transfer(..., null)` 由「Invalid transfer config」失败改为「使用默认配置」。
- 配置对象出现未知键会抛异常（例如 `{ totalMax: 64 }`），不再静默忽略。
- `LogisticsControllerBlockEntity.setLabels` 返回类型变更（Java 侧，唯一调用方已同步）。

### Notes

- 传输量、批次、方向、槽位的语义与旧实现保持一致，差异只在实现路径与预算计量。
- `TransferResult` 的 `isSuccess` / `isPartial` / `isFailed` / `isCancelled` / `isOK` /
  `getTransferred` / `getReason` / `getStack` / `getConfig` 全部保留，旧脚本无需改动。
- `API.transcfg.cfg()` 仍可用，返回的 `TransferConfig` 会被 `TransferConfigs` 直接接受。

### 迁移对照

| 旧 | 新 |
|---|---|
| `IOPort` / `BlockIOPort` / `MEIOPort` | `ResourcePort` + `port/*` |
| `ResourceTransfer`（做 IO） | `ResourceTransfer`（工厂）+ `ResourcePort`（做 IO） |
| `TransferServices.transfer*` | `TransferPlanner` + `TransferExecutor` |
| `TransferOutcome` | `TransferResult` |
| `StoragePort.asIOPort` | `StoragePort.openPort` |
| `cfg.totalMax(n)` | 脚本自行 `min(amount, n)` |
| `cfg.batchMin(n)` | 无（已删除） |

---

# 交接文档

给接手的人（或几个月后的自己）看：现在是什么结构、改代码要守哪些约定、还有哪些坑没填。

## 1. 项目概览

| 项 | 值 |
|---|---|
| Mod ID | `instruction_ae` |
| 名称 | Instruction Applied Energistics（指令能源学） |
| 版本 | `0.1.0+1.20.1forge` |
| MC / Forge | 1.20.1 / 47.4.22 |
| 映射 | Parchment `2023.09.03-1.20.1` |
| Java | 17（Gradle 8.2.1） |
| 关键依赖 | AE2 ≥ 15.4、GraalJS、GuideME、Glodium |
| 仓库 | https://github.com/RtABC0527/Instruction-AE（分支 `main`） |
| 提交 | `9d8fbd5` 代码导入 → `b9c52e7` 移除反复执行（完整历史见 `git log`） |

核心玩法：给**控制器方块**通电接频道后，插入**指令内存**（程序载体），
脚本通过 `API.*` 操作方块仓储、读取 ME 库存、搬运物品/流体/FE。
**指令内存卡**只负责标签，跟程序无关。

## 2. 结构与执行链路

```
BlockEntity#onLoad
  └ ProgramRuntimeRegistry.register(be)
       └ ProgramRuntime（每控制器一个：相位、队列、会话）

ServerTickEvent(END)
  └ ProgramScheduler.onServerTick
      ├ ProgramRuntime.isDue(gameTime) && isRunnable()
      │    └ EventBus.publish(ProgramTickEvent)
      │        └ EventQueue（256，丢最旧）
      └ ProgramRuntime.drain()
          └ dispatch(event) → session.dispatch(context, event)
              └ JavaScriptSession（常驻 Graal Context）
                  └ HandlerRegistry 里匹配 topic 的处理器
                      └ API.* → IOAPI → TransferPlanner → TransferExecutor
```

一次转移的完整链路（与上一轮相同）：

```
StoragePort（ScriptBlock / ScriptMEStorage）
  └ openPort(...)  ──PortCache──>  ResourcePort（handler 已绑定）
      └ TransferPlanner：把所有 simulate 做完 → TransferPlan(List<Move>)
          └ TransferExecutor：逐个 Move 搬运 / 回滚 → TransferResult
```

### 包职责

| 包 | 职责 |
|---|---|
| `block` / `blockentity` | 控制器方块（外观、交互、破坏掉落）与实体（内存槽、升级、标签、程序校验） |
| `item` | 记忆卡：标签的增删与提交；程序读写工具（只对指令内存生效） |
| `menu` / `screen` | AE2 菜单与三个界面（控制器、编程页、记忆卡页） |
| `network` | 6 个封包：程序文本、标签增删改、高亮、导航 |
| `program/event` | 事件接口、tick 事件、有界队列、总线 |
| `program/runtime` | 调度器、运行时、注册表、相位数学 |
| `program/services/program` | 语言注册表、`ProgramSession`、`ProgramContext`、预算、异常 |
| `program/langs/JavaScript` | Graal 集成：`JavaScriptLanguage`、`JavaScriptSession`、`HandlerRegistry`、`API` 门面 |
| `program/services/transfer` | 传输核心：配置、计划、执行、端口、缓存 |
| `program/services/resource` | 资源键、解析器与注册表、`ResourceStack` |
| `program/services/script_class` | 暴露给脚本的句柄：`ScriptBlock`、`ScriptMEStorage` |
| `program/services/storage` | `StoragePort`（脚本持有的"位置"，不含 handler） |
| `client` | 方块高亮、导航粒子与描边、渲染类型 |
| `datagen` | 方块状态、物品模型、战利品表、配方、标签 |

### 执行模型（最容易搞错的地方）

- **一个控制器 = 一个 `ProgramSession`**。程序在会话打开时执行一次，之后只有处理器响应事件。
- **没有**"每 tick 重跑整段程序"的路径。曾经有过 `LEGACY` 模式，已删除。
- 会话在三种情况下重建：`programRevision` 变化（改了程序）、被看门狗打断、区块重新加载。
- 会话构建失败会被记住，不会每 tick 重试。

## 3. 运行期约定

- **脚本只在服务端线程执行**，客户端只注册了渲染相关的东西。
- 执行节奏：调度器每 tick 走一遍注册表；某控制器的相位 = `floorMod(pos.hashCode(), 20)`，
  满足 `(gameTime + phase) % 20 == 0` 时才发 `tick`。
- **执行门禁**：`isGridActive()`（有电有频道）且 `isProgramValid()`（程序能解析）。
- 预算是**每次 dispatch 前 `reset()`**：`maxMillis = 10 + 速度卡数`，
  `maxOperations = 200 + 10 × 速度卡数`，日志上限 1000 行，单次转移批次上限 100。
- 看门狗：到 `maxMillis + 200ms` 仍未结束则请求中断；中断后会话作废，下个 tick 重建（状态丢失）。
- 功耗：`20 × 0.5^能量卡数` AE/t，`REQUIRE_CHANNEL`，电缆类型 `GLASS`。
- 事件队列：每 runtime 256 条，满了丢最旧；同一 tick 的 `tick` 只保留一条。
- 程序文本存在指令内存 NBT 的 `text` / `lang`；控制器只在内存里缓存 `programValid` 与 `programRevision`。
- 标签存在记忆卡的 `labels` / `labelNow`，右键提交后复制到控制器的 `labels`。

## 4. 开发规范

### 代码风格

- **注释与 Javadoc 一律英文**，不要中英混排（全角标点也规范成 ASCII）。
- 不要用 `insert0` / `extract0` 这种数字后缀命名，用 `rawInsert` / `rawExtract`。
- 新增方法优先返回"能说明失败原因"的值（`boolean` / 枚举），不要 `void` + 静默失败。

### 分层规则

- `transfer` 包**不依赖** `script_class`、`langs`。方向是：`langs → transfer → resource/program`。
- `script_class` 只放"脚本句柄"，不放业务逻辑。
- `TransferConfig` 是脚本侧可变 builder，**进业务前必须快照成 `TransferOptions`**。
- `program/runtime` 只依赖 `program/services/program` 与 `program/event`，不要直接 import `langs/JavaScript`；
  语言能力一律走 `ProgramLanguage`。
- 资源类型通过 `ResourceType` + 注册表扩展，不要在 `switch` 里硬编码类型。

### 脚本安全

- `HostAccess` 必须是 `EXPLICIT + allowArrayAccess + allowListAccess`。
  **不要改成 `ALL`**——那会让脚本能调 `getClass()` 之类，等于没有沙箱。
- 所有暴露给脚本的方法，入口都要 `ctx.budget().checkTime()`；会产生搬运的还要 `consumeOperation()`。
- 不要在主线程上做无界循环或阻塞等待；看门狗只负责"发中断请求"，不负责强制终止。
- 返回数组的方法可以直接返回 Java 数组（数组访问已放开）；若又出现 `undefined`，
  先查 `HostAccess` 配置。

### 新增一个事件 topic

1. `program/event` 下加一个 `record XxxEvent(...) implements ProgramEvent`，带 `TOPIC` 常量。
2. 把它加进 `ProgramEvent` 的 `permits` 列表。
3. 在**产生它的地方**调 `EventBus.get().publish(runtime, ...)`；runtime 用
   `ProgramRuntimeRegistry.runtimeOf(be)` 反查。频率高的事件先想好合并策略。
4. 订阅是自动的：脚本 `API.on("xxx", ...)` 注册后，runtime 会在下次 dispatch 结束时把 topic 加进订阅。
   `tick` 例外，它是常驻心跳，不依赖处理器。
5. `ProgramRuntime.dispatch` 里决定它是否触发脚本（目前只有 `tick` 会）。
6. 补文档与（如果可能）纯逻辑测试。

### 新增资源类型 / 脚本 API / 配置项

- 资源类型：`ResourceType.register` → 实现 `ResourceKey` / `ResourceParser` 并注册 →
  实现 `ResourcePort` 或在 `ResourceTransferRegistries` 注册工厂 → `ResourceAPI` 加入口。
- 脚本 API：在 `API` 上加 `@HostAccess.Export` 字段/方法，入口检查预算，返回对象要确保成员都导出。
- 配置项：`TransferConfig` 加字段 + fluent setter → `TransferOptions` 加 record 分量 →
  `TransferConfigs.fromMap` 加分支并更新 `KNOWN_KEYS`。

## 5. 已知问题（按优先级）

| # | 位置 | 问题 |
|---|---|---|
| 1 | `API` | **没有 `API.log`**。事件模型下脚本无法输出任何东西，只能靠搬运效果和异常日志判断，调试成本最高 |
| 2 | `WorldAPI.getBlocksByLabel` | "标签不存在""标签是空的""方块未加载"三种情况都返回空数组，脚本无法区分 |
| 3 | `MEAPI` | ME 不能当端口用：`ScriptMEStorage` 实现了 `StoragePort` 却没暴露给脚本，ME 物流无法编写 |
| 4 | `ProgramTextPacket` | 缺少 `packet.lang == null` 判断，未知语言 id 会导致 NPE |
| 5 | `MemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品；`ClearLabelPacket` 无条件清空 `labelNow`，与服务端不一致 |
| 6 | `ProgramScheduler` / `ProgramRuntime` | 只有 `tick` 一个事件源，`grid:state` / `memory:changed` / `labels:applied` 都还没接 |
| 7 | `JavaScriptSession` | 处理器异常只写日志，玩家看不到；被看门狗打断后状态静默丢失 |
| 8 | `LogisticsControllerBlockEntity` | 每次执行都 `setChanged()`，每秒把区块标脏一次 |
| 9 | `ProgramEventLoop` | 空壳类，事件模型落地后已无用途，可以删 |
| 10 | `build.gradle` | `guideme` / `glodium` / `super-factory-manager` 实际未使用，却仍是强制依赖；`ae2guide` 资源未注册；界面 json 里 `switch_sfml` 是死配置 |
| 11 | `ProgramRuntime` | 假定只在服务端线程被调用，没有任何断言或保护；被别的线程碰到会直接崩 Graal |

## 6. 构建与验证

```bash
./gradlew build        # 产出 build/libs/instruction_ae-*.jar
./gradlew test         # 四个纯 Java 测试（队列/总线/相位/间隔）
./gradlew runClient    # 开发客户端（build.gradle 里有 ARM64 LWJGL 原生库处理）
```

- 需要 JDK 17；依赖从 CurseForge Maven 拉取，首次构建需要网络。
- 改动后至少验证：
  1. 带 `API.on("tick", ...)` 的程序每秒执行；`let` 变量能跨 tick 累加；
  2. 只有顶层代码的程序只执行一次，日志里有 `registered no event handlers` 提示；
  3. 断频道立即停、恢复后继续（会话不重建，状态保留）；
  4. 改写程序后会话重建（状态重置），旧程序不会残留；
  5. 走出区块再回来、退服再进，不重复执行、不泄漏 Context。

## 7. 关键文件索引

| 想看什么      | 去哪                                                                     |
|-----------|------------------------------------------------------------------------|
| 脚本什么时候被触发 | `program/runtime/ProgramScheduler#onServerTick`                        |
| 事件总线与队列   | `program/event/EventBus`、`EventQueue`                                  |
| 一台控制器的运行态 | `program/runtime/ProgramRuntime`                                       |
| 脚本环境与沙箱   | `program/langs/JavaScript/JavaScriptLanguage`、`JavaScriptSession`      |
| 脚本能调什么    | `program/langs/JavaScript/API` 与其字段类                                   |
| 处理器注册     | `program/langs/JavaScript/HandlerRegistry`                             |
| 搬运算法      | `transfer/TransferPlanner`、`transfer/TransferExecutor`                 |
| 配置解析      | `transfer/TransferConfigs`、`transfer/TransferOptions`                  |
| 端点实现      | `transfer/port/*`                                                      |
| 标签怎么存     | `item/MemoryCard`、`blockentity/...BlockEntity#setLabels`    |
| 程序怎么校验    | `blockentity/...BlockEntity#recompile`                                 |
| 界面注册      | `client/setup/ClientSetup`、`assets/ae2/screens/*.json`                 |
| 设计文档      | `docs/event-driven-architecture.md`、`docs/architecture-walkthrough.md` |
