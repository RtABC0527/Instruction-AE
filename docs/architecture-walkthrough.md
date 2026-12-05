# 架构梳理：每个类做什么

> 对应代码：`b7444d1`（P0 完成，事件模型只有 tick）
> 目的：从「玩家插入内存」到「方块被搬动」，中间每一步由谁负责

---

## 1. 三条主线

| 主线 | 起点 | 终点 |
|---|---|---|
| **程序怎么进来** | 玩家把指令内存放进控制器槽位 | 程序通过语法校验，revision +1 |
| **程序怎么跑** | 服务端 tick | `Executors` → 脚本 → `API.*` 调用 |
| **东西怎么搬** | 脚本调 `API.IO.transfer` | 源方块少一组、目标方块多一组 |

三条线唯一交汇的地方是 `ProgramContextImpl`：脚本拿到的所有能力都由它提供。

---

## 2. 入口与注册

| 类 | 职责 |
|---|---|
| `InstructionAE` | mod 主类。构造时注册物品/方块/方块实体/菜单/网络；`commonSetup` 里注册语言（JavaScript）、三种资源解析器、三种传输端点工厂 |
| `init/ModItems` | 两个物品：`instruction_memory`（**程序载体**，纯 `Item`）、`instruction_memory_card`（**标签载体**） |
| `init/ModBlocks` / `ModBlockEntities` / `ModMenus` / `ModUpgrades` / `ModCreativeModeTabs` | 注册表样板 |

---

## 3. 方块与方块实体

### `block/InstructionLogisticsControllerBlock`

控制器方块的**外观与交互**，不含业务：

- `newBlockEntity` → 造 BE
- `getTicker` → **返回 null**（P0 后执行权交给调度器；这里返回 ticker 会出现两个时间源）
- `use` → 打开菜单
- `setPlacedBy` → 记录 owner
- `playerWillDestroy` → 破坏时把内存与升级卡掉出来

### `blockentity/InstructionLogisticsControllerBlockEntity`

控制器的**全部持久状态**：

| 字段 | 含义 |
|---|---|
| `itemHandler` | 1 格，只收 `instruction_memory` |
| `upgradeInventory` | 8 格升级卡，变化时重算预算与功耗 |
| `labels` | `标签名 → long[]`，控制器自己的一份副本 |
| `programText` / `programLang` | 从内存物品读来的缓存（**不存盘**，程序真相在物品上） |
| `programValid` / `programRevision` | 是否能解析；每次重编译 revision +1，运行时靠它判断会话是否过期 |
| `budget` | 本次执行的限额 |
| `mainGridNode` | AE2 网格节点，`isGridActive()` 的门禁来源 |

关键方法：`onContentsChanged`（重新编译）、`load/saveAdditional`、`setLabels`（过滤空标签、返回 boolean）、`isGridActive()`。

### `item/InstructionMemoryCard`

**标签**的编辑与提交，与程序完全无关：

- `use` → 客户端打开标签界面
- `onItemUseFirst` → 右键控制器 = 提交标签；右键普通方块 = 在当前标签里增删该坐标
- `applyLabels` → 统计后提示「写入 N 个标签、M 个方块」
- 同文件里的 `getProgramText/setProgramText` 只对 `instruction_memory` 生效（命名遗留，建议迁走）

---

## 4. 执行层（P0 新增，本次改动的核心）

```
ServerTickEvent(END)
  └ ProgramScheduler
      └ ProgramRuntimeRegistry.all(level)
          └ ProgramRuntime  ← 每台控制器一个
              └ EventBus.publish(ProgramTickEvent)
                  └ EventQueue（有界）
                      └ ProgramRuntime.drain → dispatch → 跑脚本
```

| 类 | 职责 |
|---|---|
| `program/event/ProgramEvent` | sealed 接口：任何"发生在某台控制器身上的事"。字段 `topic / gameTime / sequence` |
| `program/event/ProgramTickEvent` | 目前**唯一**的事件实现，topic = `"tick"`；只表示"轮到你了"，不表示"必须跑" |
| `program/event/ProgramEventSink` | 能接收事件的消费者：提供 `subscribedTopics()` 与 `queue()`。抽出来是为了让总线能脱离 Minecraft 测试 |
| `program/event/EventQueue` | 每 runtime 一个，容量 256 的环形队列；满了丢最旧并计数，不抛异常；`hasTopic` 供合并判断 |
| `program/event/EventBus` | 按 topic 投递；未订阅直接丢；pending tick 去重。只入队，**从不执行脚本** |
| `program/runtime/TickSchedule` | 纯数学：`phaseOf(hash)` 与 `isDue(gameTime, phase)`，与原 tick 公式逐字一致 |
| `program/runtime/ProgramRuntime` | 一台控制器的运行态：相位、队列、序号、`isRunnable()` 门禁、`dispatch()`、`drain()` |
| `program/runtime/ProgramRuntimeRegistry` | `维度 + 坐标 → runtime`；`onLoad` 注册、`setRemoved/onChunkUnloaded` 注销、关卡卸载清理、`runtimeOf(be)` 反查 |
| `program/runtime/ProgramScheduler` | 唯一 tick 钩子；遍历注册表、按相位发 tick、drain、统计耗时（超 20ms 每 200 tick 一条 warn）；关服/关卡卸载清理 |

`ProgramRuntime.dispatch` 现在**按 topic 分派**：只有 `tick` 会执行脚本，其它 topic 留到 P1 才有处理者——否则一个通知事件会把脚本多跑一遍。

---

## 5. 语言层

| 类 | 职责 |
|---|---|
| `program/services/program/ProgramLanguage` | 语言接口：`getID/getFileSuffix/validate(源码)` + `openSession(...)` |
| `program/services/program/ProgramLangRegistries` | `id → language`，目前只注册了 JavaScript |
| `program/langs/JavaScript/JavaScriptLanguage` | 真正的执行器：Graal 引擎、`HostAccess.EXPLICIT + 数组/列表访问`、每次执行 `budget.reset()`、看门狗线程在 `3×maxMillis` 时请求中断、把 `PolyglotException` 翻译成 `ProgramException` |
| `program/services/program/ProgramSession` | 有状态程序：`isStateful/dispatch/isUsable/close`，语言与运行时之间唯一的契约 |

注意：程序只在会话打开时执行一次；之后每个事件派发只调对应处理器，顶层代码不会再跑。

---

## 6. 上下文与预算

| 类 | 职责 |
|---|---|
| `execute/ProgramContext` | 脚本能看到的"世界视图"：`level/pos/gridNode/getMEStorage/getBlockByLabel/log/isCancelled/owner/budget` |
| `execute/ProgramContextImpl` | 上述接口的实现；`getBlockByLabel` 把 `labels` 里的 `long[]` 还原成 `BlockPos`；`isCancelled` 目前就是"预算耗尽" |
| `execute/ProgramExecutionBudget` | 时间(ms)/操作数/日志行/单次批次数四类上限；`consumeOperation()` 是脚本 API 的主要扣费点 |
| `execute/ProgramEventLoop` | 空壳，还没用上 |
| `exceptions/ProgramException` | 所有脚本错误的统一出口 |
| `exceptions/ProgramBudgetException` / `ProgramStopException` | 预算超限 / 脚本主动 `API.stop()` |

---

## 7. 脚本 API 门面

`API` 是脚本里 `API.xxx` 的那个对象，一次执行创建一个：

| 类 | 暴露给脚本的能力 |
|---|---|
| `API` | 字段 `world / IO / ME / resource / transcfg`，方法 `stop()` |
| `WorldAPI` | `getBlocksByLabel`、`getBlockByXYZ`、`isLoaded`、`getDimension`、`getTime/getDays`、`isRaining` |
| `IOAPI` | 四个 `transfer(...)` 重载；内部固定流程「解析配置 → 开端点 → 计划 → 执行」 |
| `MEAPI` | 只读：`isConnected / getCount / has` |
| `ResourceAPI` | `item(...) / fluid(...) / energy(...)` 造 `ResourceStack` |
| `TransConfigAPI` | `cfg()` 造一个可链式设置的 `TransferConfig` |

---

## 8. 脚本句柄

| 类 | 职责 |
|---|---|
| `storage/StoragePort` | 脚本持有的"位置"：只有 `describe()` 和 `openPort(...)`，**不持有 handler** |
| `script_class/ScriptBlock` | 一个方块的只读快照（xyz、blockID、BE 类型、标签）+ 实现 `StoragePort`，所以能当源也能当目标 |
| `script_class/ScriptMEStorage` | ME 网络视图 + `StoragePort`：`getCount/has/list` |

---

## 9. 资源层

| 类 | 职责 |
|---|---|
| `resource/resource/ResourceType` | 类型注册表：`item / fluid / energy`，可扩展 |
| `resource/resource/ResourceKey` | 资源身份（id、显示名、所属类型） |
| `resource/item|fluid|energy/*Key` | 三种具体实现 |
| `resource/.../*Parser` + `ResourceParserRegistries` | `AEKey ↔ ResourceKey` 互转 |
| `resource/resource/ResourceStack` | `key + amount`，不可变；`withAmount/split/isSameResource` |

---

## 10. 传输层

一次 transfer 的固定流程：

```
IOAPI.transfer
  ├ precheck（预算 + stack 非空）
  ├ TransferConfigs.from(cfg)      → TransferConfig（可变 builder）
  ├ TransferOptions.of(config)     → 不可变快照
  ├ StoragePort.openPort(...)      → ResourcePort（PortCache 复用）
  ├ TransferPlanner.plan(...)      → TransferPlan（全是 simulate 出来的 Move）
  └ TransferExecutor.execute(...)  → TransferResult
```

| 类 | 职责 |
|---|---|
| `TransferConfig` | 脚本侧配置：`batchMax / insertSide / insertSlots / extractSide / extractSlots / strategy`，fluent |
| `TransferConfigs` | 把 `null` / `TransferConfig` / JS 对象统一成配置；键名忽略大小写与下划线；未知键抛错并列合法键 |
| `TransferOptions` | 配置的不可变快照，转移开始取一次，之后改 cfg 不影响 |
| `TransferPlanner` | 只做 simulate：算出每一步"实际能搬多少"，产出 `Move` 列表 |
| `TransferPlan` + `TransferPlan.Move` | 计划与最小搬运单元（from / to / amount） |
| `TransferExecutor` | 只做搬运：`extract` 必配 `insert`，插不进去就塞回源，塞不回计入 `lost`；失败即停 |
| `TransferResult` | 结果：`status / moved / lost / failedAt / reasonCode / stack / config` |
| `ResourcePort` | 端点接口：`rawInsert / rawExtract / simulate*`，handler 在创建时绑定 |
| `port/ItemBlockPort`、`FluidBlockPort`、`EnergyBlockPort`、`MEStoragePort` | 四种端点的具体实现 |
| `ResourceTransfer` / `ResourceTransferRegistries` | 按 `ResourceType` 注册端点工厂 |
| `PortCache` | 一次脚本运行内按「坐标+类型+进出面」缓存端点 |

---

## 11. 界面 / 网络 / 客户端 / 数据生成

| 类 | 职责 |
|---|---|
| `menu/InstructionLogisticsControllerMenu` | 控制器菜单：1 个内存槽 + 8 个升级槽 |
| `screen/InstructionLogisticsControllerScreen` | 管理页；按钮进编程页/标签页 |
| `screen/ProgramScreen` | 代码编辑器，保存时发 `ProgramTextPacket` |
| `screen/InstructionMemoryCardScreen` | 标签列表：增删、翻页、定位 |
| `network/*Packet`（6 个） | 程序文本、标签增删改清、高亮、导航 |
| `client/highlight/*`、`client/navigation/*` | 手持内存卡时高亮已标方块、粒子导航 |
| `client/setup/*` | 渲染类型与客户端事件注册 |
| `datagen/*` | 方块状态、模型、掉落、配方、标签的生成器 |

---

## 12. 一次 tick 的完整时序

```
1. ServerTickEvent(END) → ProgramScheduler.onServerTick
2. 对每个 ServerLevel → ProgramRuntimeRegistry.all(level)
3. 对每个 runtime：
   a. BE 已移除 → unregister，跳过
   b. isDue(gameTime) && isRunnable()（网格活跃 && 程序可解析）
        → EventBus.publish(runtime, ProgramTickEvent)
   c. runtime.drain() → 弹出事件 → dispatch
4. dispatch(tick) → runProgram()
   → ProgramSession.dispatch(context, event)  （首个 tick 会先 openSession，即执行一次顶层代码）
5. JavaScriptLanguage.execute
   → budget.reset()
   → 新建 Graal Context，注入 API，eval 源码
6. 脚本执行 API 调用（可能触发若干次 transfer）
7. 结束：关 Context；异常 → ProgramException → runtime 记日志
8. be.setChanged()
```

关键点：第 3 步的相位判断在**调度器**里，不在 BE 里；BE 已经完全没有 tick 逻辑。

---

## 13. 一次 transfer 的完整时序

```
API.IO.transfer(src, dst, stack{key,amount}, cfg)
  ├ precheck：checkTime + consumeOperation + stack 非空
  ├ TransferConfigs.from(cfg) → TransferOptions.of(cfg)
  ├ src.openPort / dst.openPort → ResourcePort（经 PortCache）
  ├ TransferPlanner.plan：
  │    对每个源/目标组合做 simulateExtract / simulateInsert
  │    取 min(可提取, 可插入, 剩余量) → Move
  ├ TransferExecutor.execute：
  │    逐个 Move：extract → insert
  │    插不进去 → 尽量塞回源 → 算 lost → 停止
  └ 返回 TransferResult(status, moved, lost, failedAt, reasonCode)
```

---

## 14. 四条不能破的约束

1. **只在服务端线程**：调度、脚本、传输全是单线程，没有锁。
2. **`HostAccess` 不能改成 `ALL`**：现在是 `EXPLICIT + allowArrayAccess + allowListAccess`，放开 `ALL` 等于没有沙箱。
3. **`transfer` 包不依赖 `script_class` / `langs`**：方向是 `langs → transfer → resource/program`。
4. **程序只在指令内存上**：控制器 NBT 不含程序；拔内存 = 程序卸载。

---

## 15. 当前进度与缺口

| 阶段 | 状态 |
|---|---|
| P0 总线 + 调度器 | 已完成，游戏内验证通过 |
| P1 其它事件源 | **未做**（你说先只保留 tick） |
| P2 `API.on` + 常驻 Context | 已完成；反复执行路径已删除 |
| P3 传输作业化 | 未做 |
| P4 ME 监听 | 未做 |

现阶段只有一种执行模型：程序在会话打开时跑一次，之后只响应事件。还没有注册任何事件源的
其它 topic（`grid:state` 等），所以脚本目前只能订阅 `tick`。
