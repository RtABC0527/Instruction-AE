# Changelog

## [Unreleased] — 2026-12-06（移除反复执行，单一事件模型）

### Breaking Changes

- **程序不再每个 tick 重跑一遍**。顶层代码在会话打开时执行一次，之后只有 `API.on` 注册的处理器响应事件。
- 依赖"每次重跑清空变量"的旧程序需要改写：把周期逻辑包进 `API.on("tick", fn)`。
- `ProgramLanguage.compile(...)` 与 `ProgramExecutor` 删除，改为 `validate(...)` + `openSession(...)`。
- 控制器不再缓存可执行体：`getCachedProgramExecutor()` 由 `isProgramValid()` / `getProgramRevision()` 取代。

### Changed

- `ProgramRuntime` 删除 `STATEFUL` / `LEGACY` 双模式，只剩一条路径：一个控制器一个会话。
- 会话在程序文本变更（revision +1）、被看门狗打断、或区块重新加载时重建。
- 会话构建失败会被记住，不会每个 tick 重试（否则等于把反复执行从后门放回来）。

### Notes

- 没有注册任何处理器的程序只会执行一次，并在日志里留下一条提示，这是预期行为。
- `JavaScriptLanguage` 里的静态执行方法已删除，看门狗只服务常驻会话。

---

## [Unreleased] — 2026-12-06（P2：API.on 与常驻 Context）

脚本第一次能注册事件处理器、能跨 tick 保留状态；没写 `API.on` 的旧程序行为不变。

### Added

- `ProgramSession`：语言层的"有状态程序"接口（`isStateful` / `dispatch` / `isUsable` / `close`）。
- `ProgramLanguage.openSession(...)`：默认抛 `UnsupportedOperationException`，目前只有 JavaScript 实现。
- `langs/JavaScript/JavaScriptSession`：一次 eval 的常驻 Graal Context；每次 dispatch 重建 `API` 并注入事件对象；
  看门狗在 `maxMillis + 200ms` 时中断，中断后会话作废、下个 tick 重建。
- `HandlerRegistry`：`API.on/once/off` 的落地；间隔语义为 `gameTime % interval == 0`。
- 脚本 API：`API.on(topic, fn)`、`API.on(topic, interval, fn)`、`API.once(topic, fn)`、`API.off(handle)`。

### Changed

- `ProgramRuntime` 引入双模式。首个 tick 做一次探测：注册过处理器 → `STATEFUL`（常驻 Context，只跑处理器）；
  没有注册 → `LEGACY`（每次新建 Context 全量重跑，与旧版一致）。探测那次执行计入首次运行，不会重复执行。
- 程序文本被改写（内存物品重新保存）时丢弃旧会话，下个 tick 重新探测。
- runtime 注销 / 关卡卸载 / 关服时关闭会话，避免 Context 泄漏。
- 每次 dispatch 前 `budget.reset()`。

### Notes

- 间隔只支持整数 tick（`API.on("tick", 20, fn)`）；`"1s"` 之类的字符串尚未支持。
- 处理器抛异常只记日志、会话保留；被看门狗中断则会话作废并重建（脚本状态丢失）。
- 处理器里请直接用全局 `API`，不要在 setup 时把 `API` 存进变量——每次 dispatch 都会换一个新的 `API` 对象。

---

## [Unreleased] — 2026-12-05（P0：事件总线 + 调度器）

只换「谁触发执行」，脚本语义不变。

### Added

- `program/event`：`ProgramEvent`（sealed）、`ProgramTickEvent`、`EventQueue`（有界 256，溢出丢最旧并计数）、
  `EventBus`（按 topic 投递、pending tick 去重）、`ProgramEventSink`。
- `program/runtime`：`TickSchedule`（相位与 due 判定）、`ProgramRuntime`（门禁 + dispatch）、
  `ProgramRuntimeRegistry`（按维度 + 坐标，幂等注册）、`ProgramScheduler`（唯一 tick 钩子）。
- `src/test`：`EventQueueTest`、`EventBusTest`、`TickScheduleTest`（纯 Java，不依赖 Minecraft）。

### Changed

- 控制器不再注册 `BlockEntityTicker`；执行改由 `ProgramScheduler` 在 `ServerTickEvent` 的 END 阶段统一驱动。
- `InstructionLogisticsControllerBlockEntity`：删除静态 `tick`，新增 `isGridActive()` / `getBudget()` /
  `getCachedProgramExecutor()`，在 `onLoad` 注册、`setRemoved` / `onChunkUnloaded` 注销。
- 旧语义逐字保留：20 tick 周期、`(gameTime + phase) % 20`、网格门禁、`ProgramException` 只记日志、
  每次执行后 `setChanged()`。

### Notes

- P0 只统计每 tick 耗时（超 20ms 时每 200 tick 打一条 warn），**不截断**；时间片留到 P2。
- 控制器之间的执行顺序可能与旧版不同（原来按区块 ticker 顺序，现在按注册顺序）。
- 已知问题 #6（每秒 `setChanged()`）本轮刻意保留，P5 再删。
- 领域事件 `TickEvent` 改名 `ProgramTickEvent`，避免与 Forge 的 `net.minecraftforge.event.TickEvent` 重名。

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
- **`InstructionLogisticsControllerBlockEntity.setLabels`**：返回值 `void` → `boolean`，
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
- `InstructionLogisticsControllerBlockEntity.setLabels` 返回类型变更（Java 侧，唯一调用方已同步）。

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

给接手的人（或几个月后的自己）看：这个模组现在是什么结构、改代码要守哪些约定、还有哪些坑没填。

## 1. 项目概览

| 项 | 值 |
|---|---|
| Mod ID | `instruction_ae` |
| 名称 | Instruction Applied Energistics（指令能源学） |
| 版本 | `0.1.0+1.20.1forge` |
| MC / Forge | 1.20.1 / 47.4.22 |
| 映射 | Parchment `2023.09.03-1.20.1` |
| Java | 17 |
| 关键依赖 | AE2 ≥ 15.4、GraalJS、GuideME、Glodium |

核心玩法：把 AE2 接入的**控制器方块**通电并接频道后，插入**记忆卡**（存 JS 程序 + 标签），
脚本每秒执行一次，通过 `API.*` 操作方块仓储、读取 ME 库存、搬运物品/流体/FE。

仓库目前**没有任何提交**（`git log` 为空），所有文件都是未跟踪状态。

## 2. 分层结构

```
Block / BlockEntity
  └ tick（每 20 tick，按坐标错峰）
      └ ProgramExecutor.execute(ProgramContextImpl)
          └ JavaScriptLanguage：Graal Context + HostAccess + 预算 + 看门狗
              └ API { world, IO, ME, resource, transcfg }
                  ├ WorldAPI   → ScriptBlock[]
                  ├ ResourceAPI→ ResourceStack（item / fluid / energy）
                  ├ MEAPI      → 只读计数
                  ├ TransConfigAPI → TransferConfig
                  └ IOAPI      → TransferOptions → Planner → Executor
```

一次转移的完整链路：

```
StoragePort（ScriptBlock / ScriptMEStorage）
  └ openPort(...)  ──PortCache──>  ResourcePort（handler 已绑定）
      └ TransferPlanner：把所有 simulate 做完 → TransferPlan(List<Move>)
          └ TransferExecutor：逐个 Move 搬运 / 回滚 → TransferResult
```

### 包职责

| 包 | 职责 |
|---|---|
| `block` / `blockentity` | 控制器方块、AE2 网格节点、升级、标签、程序缓存 |
| `item` | 记忆卡：标签 NBT、程序文本、右键行为 |
| `menu` / `screen` | AE2 菜单与三个界面（控制器、编程页、记忆卡页） |
| `network` | 6 个封包：程序文本、标签增删改、高亮、导航 |
| `program/services/program` | 语言注册表、`ProgramContext`、执行预算、异常 |
| `program/services/transfer` | **传输核心**：配置、计划、执行、端口、缓存 |
| `program/services/resource` | 资源键（`ResourceKey`）、解析器与注册表 |
| `program/services/script_class` | 暴露给脚本的句柄：`ScriptBlock`、`ScriptMEStorage` |
| `program/services/storage` | `StoragePort`（脚本持有的"位置"，不含 handler） |
| `program/langs/JavaScript` | Graal 集成（`JavaScriptLanguage`）与 API 门面 |
| `client` | 方块高亮、导航粒子与描边、渲染类型 |
| `datagen` | 方块状态、物品模型、战利品表、配方、标签 |

### 运行期约定

- **脚本只在服务端线程执行**，客户端 `tick` 直接返回。
- 执行频率：每 20 tick 一次，相位 = `floorMod(pos.hashCode, 20)`，避免所有控制器同一 tick 扎堆。
- **执行门禁**：`mainGridNode.isActive()` —— 没电或没频道就不跑。
- 预算：`maxMillis = 10 + 速度卡数`，`maxOperations = 200 + 10 × 速度卡数`，日志上限 1000 行。
- 功耗：`20 × 0.5^能量卡数` AE/t，`REQUIRE_CHANNEL`，电缆类型 `GLASS`。
- 程序文本存在记忆卡 NBT 的 `text` / `lang`，插卡或区块加载时编译成 `ProgramExecutor` 缓存。
- 标签存在记忆卡的 `labels`（`标签名 → long[]`）与 `labelNow`；控制器有一份自己的 `labels` 副本。

## 3. 开发规范

### 代码风格

- **注释与 Javadoc 一律英文**，不要中英混排（原来的全角标点也一并规范成 ASCII）。
- **不要用 `insert0` / `extract0` 这种数字后缀命名**。同类逻辑用 `rawInsert` / `rawExtract`。
- 纯转发的方法（`insert` → `rawInsert(stack, opts, false)`）保留，模式清晰、方便加日志。
- 新增方法优先返回"能说明失败原因"的值（`boolean` / 枚举），不要用 `void` + 静默失败。

### 分层规则

- `transfer` 包**不依赖** `script_class`、`langs`。方向是：`langs → transfer → resource/program`。
- `script_class` 只放"脚本句柄"（`ScriptBlock`、`ScriptMEStorage`），不放业务逻辑。
- `TransferConfig` 是脚本侧可变 builder，**进业务前必须快照成 `TransferOptions`**。
- 资源类型通过 `ResourceType` + 注册表扩展，不要在 `switch` 里硬编码类型。

### 脚本安全

- `HostAccess` 必须是 `EXPLICIT + allowArrayAccess + allowListAccess`。
  **不要改成 `ALL`**——那会让脚本能调 `getClass()` 之类，等于没有沙箱。
- 所有暴露给脚本的方法，入口都要 `ctx.budget().checkTime()`；会产生搬运的还要 `consumeOperation()`。
- 不要在主线程上做无界循环或阻塞等待；看门狗只负责"发中断请求"，不负责强制终止。
- 返回数组的方法可以直接返回 Java 数组（数组访问已放开），但如果哪天又出现 `undefined`，
  优先怀疑 `HostAccess` 配置，而不是把自己写的数组换成 `List`。

### 新增资源类型

1. `ResourceType.register("xxx")`。
2. 实现 `ResourceKey` 与 `ResourceParser`，在 `InstructionAE.commonSetup` 里注册解析器。
3. 实现 `ResourcePort`（或用工厂），在 `ResourceTransferRegistries.register(type, factory)` 注册。
4. 在 `ResourceAPI` 加一个构造入口（参考 `item` / `fluid` / `energy`）。
5. 补语言文件、配方与文档。

### 新增脚本 API

1. 在 `API` 上加字段（`@HostAccess.Export public final XxxAPI xxx`）。
2. 方法加 `@HostAccess.Export`，并在入口检查预算。
3. 返回数组没问题；返回对象要确保用到的成员都标了 `@HostAccess.Export`。
4. 加语言文件（如果需要给玩家看）并在 `ae2guide` 里补页面。

### 新增配置项

1. `TransferConfig` 加字段 + getter + setter（fluent，返回 `this`）。
2. `TransferOptions` 加 record 分量，`of()` 同步读取。
3. `TransferConfigs.fromMap` 的 `switch` 加分支，并更新 `KNOWN_KEYS` 字符串。
4. 快照点在 `IOAPI` 入口，不要在 planner/executor 里读 `TransferConfig`。

## 4. 已知问题（按优先级）

| # | 位置 | 问题 |
|---|---|---|
| 1 | `JavaScriptLanguage` | 看门狗三条：`close(true)` 在单线程调度器里可能永久阻塞；`maxMillis <= 0`（unlimited）会被算成 1ms 直接打断；中断点与预算同值、没有宽限，可能误杀 |
| 2 | `ProgramTextPacket` | 缺少 `packet.lang == null` 判断，未知语言 id 会导致 NPE |
| 3 | `WorldAPI.getBlocksByLabel` | "标签不存在""标签是空的""方块未加载"三种情况都返回空数组，脚本无法区分，排查成本极高 |
| 4 | `MEAPI` | ME 不能当端口用：`ScriptMEStorage` 实现了 `StoragePort` 却没暴露给脚本，ME 物流无法编写 |
| 5 | `InstructionMemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品；`ClearLabelPacket` 无条件清空 `labelNow`，与服务端不一致 |
| 6 | `InstructionLogisticsControllerBlockEntity` | `tick` 每次执行都 `setChanged()`，每秒把区块标脏一次 |
| 7 | `JavaScriptLanguage` | 没有 `API.log`，脚本无法输出，只能靠"搬动效果"和异常日志判断结果 |
| 8 | `ProgramEventLoop` | 空壳；执行是同步的，脚本跑多久就占多久主线程 |
| 9 | `build.gradle` | `guideme` / `glodium` / `super-factory-manager` 实际未使用，却仍是强制依赖；`ae2guide` 资源未注册；界面 json 里 `switch_sfml` 是死配置 |
| 10 | `src/test` | 空的。`TransferPlanner` / `TransferExecutor` / `TransferConfigs` 都可以用假 port 覆盖 |

## 5. 构建与验证

```bash
./gradlew build        # 产出 build/libs/instruction_ae-*.jar
./gradlew runClient    # 开发客户端（build.gradle 里有 ARM64 LWJGL 原生库处理）
```

- 需要 JDK 17；依赖从 CurseForge Maven 拉取，首次构建需要网络。
- 目前**没有自动化测试**，改动后请至少跑一次 `runClient` 并验证：
  1. 控制器通电接频道后脚本每秒执行；
  2. 记忆卡提交标签有统计提示，空白卡不会清空；
  3. `getBlocksByLabel` 能取到 `ScriptBlock`；
  4. 一次 `transfer` 的物品确实到达目标。

## 6. 关键文件索引

| 想看什么 | 去哪 |
|---|---|
| 脚本怎么被触发 | `blockentity/InstructionLogisticsControllerBlockEntity#tick` |
| 脚本环境与沙箱 | `langs/JavaScript/JavaScriptLanguage` |
| 脚本能调什么 | `langs/JavaScript/API` 与其字段类 |
| 搬运算法 | `transfer/TransferPlanner`、`transfer/TransferExecutor` |
| 配置解析 | `transfer/TransferConfigs`、`transfer/TransferOptions` |
| 端点实现 | `transfer/port/*` |
| 标签怎么存 | `item/InstructionMemoryCard`、`blockentity/...BlockEntity#setLabels` |
| 界面注册 | `client/setup/ClientSetup`、`assets/ae2/screens/*.json` |
