# 事件驱动架构设计（v2）

> 状态：**P0 已实现**（`program/event`、`program/runtime`），P1 及以后仍是设计
> 日期：2026-12-05
> 范围：控制器执行链路、脚本运行时、传输执行器

---

## 0. 一句话

把「每 20 tick 全量重跑一次脚本」改为「**事件入队 → 单点调度 → 脚本用 `API.on` 注册的处理器响应 → 传输变成可切片的作业**」，
同时保留旧程序不加修改也能跑。

---

## 1. 角色分工（本设计的第一原则）

| 角色 | 物品 / 方块 | 职责 | 存储 |
|---|---|---|---|
| **程序载体** | `instruction_memory`（指令内存） | 只存程序：`text` + `lang` | 物品 NBT |
| **标签载体** | `instruction_memory_card`（指令内存卡） | 只存标签：`labels` + `labelNow` | 物品 NBT |
| **执行者** | `instruction_logistics_controller`（控制器） | 编译、调度、执行、报错 | 内存中的运行态（**不落盘**） |

由此推出四条硬规则，后续所有设计都不得违反：

1. **控制器 NBT 永不含程序文本**。程序只有一份，在内存物品上；控制器只缓存编译结果。
2. **内存卡永远不进控制器槽位**，也不参与编译。它只通过右键把标签交给控制器。
3. **拔掉内存 = 程序卸载**（停执行、关 Context），而不是继续跑缓存。拔掉内存卡只影响标签，不影响正在运行的程序。
4. **运行态（处理器、Context、作业）不写存档**。存档只存"哪个物品里有什么"，不存"脚本跑到哪了"。

> 现状核对：这三者的分工**代码里已经成立**（槽位 `isItemValid` 只收 `INSTRUCTION_MEMORY`；`getProgramText/setProgramText` 只对 memory 生效；卡只有 `labels`/`labelNow`）。
> 唯一别扭的是程序读写工具方法挂在 `InstructionMemoryCard` 上（命名误导）。设计里建议把它们挪到 `item/InstructionMemoryProgram`，纯整理，行为不变。

---

## 2. 现状为什么必须改

| 事实（代码位置） | 后果 |
|---|---|
| `InstructionLogisticsControllerBlockEntity#tick` 每 20 tick 调一次 `execute` | 延迟量化成 0–1000ms，无事发生时也在空转 |
| `JavaScriptLanguage#execute` 每次 `createContext()` → `eval(整个源码)` → `close(true)` | 脚本**没有跨周期状态**，无法缓存、无法等待、无法记住"上次的值" |
| `TransferExecutor#execute` 在调用线程里跑完整 plan，预算 10ms 封顶 | 大批量搬运要么被截断，要么把 tick 卡满 |
| `ProgramEventLoop` 是 7 行空壳 | 没有事件模型，也没有地方承载它 |
| `ProgramContextImpl#isCancelled` 直接读 `remainingMillis()<=0` | "取消"只是预算耗尽，不是协作式停止 |

---

## 3. 总体结构

```
                      ┌──────────────────────────── Event Sources ────────────────────────────┐
                      │ grid state │ memory slot │ labels submit │ redstone │ block break/place │
                      │ ME storage │ time/weather │ player menu │ job done │ script custom      │
                      └───────────────────────────────┬────────────────────────────────────────┘
                                                      │ publish (server thread)
                                        ┌─────────────▼─────────────┐
                                        │        EventBus           │  topic 路由 + 订阅过滤
                                        └─────────────┬─────────────┘
                                                      │ 只投给声明了对应 topic 的 runtime
                                   ┌──────────────────▼───────────────────┐
                                   │     per-runtime EventQueue (bounded) │  合并 / 丢弃 / 计数
                                   └──────────────────┬───────────────────┘
                                                      │ drain
                                   ┌──────────────────▼───────────────────┐
                                   │  ProgramScheduler (single tick hook) │  轮转 + 每 tick 总预算
                                   └──────────────────┬───────────────────┘
                                                      │ dispatch
                        ┌─────────────────────────────▼──────────────────────────────┐
                        │  ProgramRuntime (per controller)                           │
                        │   ├ ScriptHost：常驻 Context + HandlerRegistry             │
                        │   ├ ProgramBudget：per-event / per-runtime / global        │
                        │   └ JobTable：TransferJob[] （切片推进）                    │
                        └─────────────────────────────┬──────────────────────────────┘
                                                      │ step
                                   ┌──────────────────▼───────────────────┐
                                   │ TransferExecutor.step(plan, cursor)  │  ← 由 execute 改造而来
                                   └──────────────────────────────────────┘
```

---

## 4. 事件模型

### 4.1 事件分类

| 事件 | 源 | 频率 | 合并 | 默认订阅 |
|---|---|---|---|---|
| `tick` | 调度器 | 1/tick | 同 tick 只保留 1 条 | 否（需 `API.on("tick", n, fn)`） |
| `interval` | 调度器 | 脚本自定义 | 按 interval 归并 | 否 |
| `grid:state` | `IManagedGridNode` 监听器（现 `onNodeChange` 为空） | 状态变化 | 同级合并 | 是（执行门禁） |
| `memory:inserted` / `memory:removed` | 槽位 `onContentsChanged` | 玩家操作 | 不合并 | 是 |
| `program:saved` | `ProgramTextPacket` | 玩家保存 | 不合并 | 是 |
| `labels:applied` | 内存卡右键 `setLabels` | 玩家操作 | 合并为一次 | 是 |
| `block:broken` / `block:placed` | Forge `BlockEvent.*`（按距离过滤） | 高频 | 每 tick 汇总 1 条 | 否 |
| `neighbor:changed` | `Block#neighborChanged` | 红石时钟下极高 | 每 tick 每方向 1 条 | 否 |
| `time:day` / `time:night` / `weather` | 调度器 | 低频 | — | 否 |
| `me:changed` | AE2 存储监听（接口名待核对） | 极高 | 按 `ResourceKey` 合并，窗口 5 tick | 否 |
| `job:done` / `job:progress` | 作业表 | 每作业 1–N 条 | 不合并 | 自动 |
| `budget:exceeded` / `script:error` | 运行时自身 | 异常时 | 同类合并 + 冷却 | 是（GUI/日志） |
| `custom:<name>` | 脚本 `API.emit(...)` | 脚本决定 | 不合并 | 否（§13-Q1） |

**关键**：未订阅的 topic 不入队。`me:changed` 的订阅必须带过滤器，否则一个万种资源的网络会打爆队列。

### 4.2 事件对象

```java
public sealed interface ProgramEvent permits ProgramTickEvent, GridStateEvent, StorageEvent, ... {
    String topic();
    long gameTime();
    long sequence();   // 每 runtime 单调递增，仅用于本地排序/去重
    long runtimeId();
}
```

- **不保证全局确定性**：`sequence` 只是每个 runtime 内部的计数器，不跨控制器比较、不参与任何存档或回放逻辑。
- 事件不可变（record），载荷只放最小信息（`StorageEvent` 带 `ResourceKey` + 变化量，不带快照）。
- 脚本侧看到普通 JS 对象 `{ type, gameTime, data }`，由预编译工厂函数构造，避免每个事件 `eval` 解析。

### 4.3 队列语义

| 规则 | 约定 |
|---|---|
| 容量 | 每 runtime 256，环形缓冲 |
| 溢出 | 丢最旧 + `dropped++` + 合并成一条 `overflow` 事件（不抛异常、不停脚本） |
| 顺序 | 严格 FIFO；`job:done` 一定排在触发它的那次 dispatch 之后 |
| 合并 | 只对声明了 `coalesceKey` 的类型生效；`tick` 每 tick 至多 1 条 |
| 节流 | 每 runtime 每 tick 最多投递 8 条非周期事件，超出顺延 |
| 暂停 | 存档/卸载进行中暂停 drain，队列照常入队 |

### 4.4 线程

- **入队必须在服务端线程**；其他线程的源先 `server.execute(...)` 跳回主线程。
- 脚本执行、作业推进、预算计数全部单线程，无锁。
- 这是硬约束：破坏它，GraalJS Context 会直接崩。

---

## 5. 调度器

用**一个** `ServerTickEvent.Post` 钩子替代所有 BE 的 tick 判断。

```
每 tick：
  1. 收集本 tick 新事件，按 runtime 分桶
  2. deficit round-robin 遍历活跃 runtime
  3. 每个 runtime 一个时间片 + 一个操作配额
  4. 时间片用完就停，剩余事件留到下一 tick（不丢）
  5. 全局 20ms 用完后剩下的 runtime 顺延
```

- **公平性**：上 tick 没跑完的下 tick 优先，避免大脚本饿死小脚本。
- **空闲零成本**：没有事件的 runtime 不进循环，不创建 Context。
- 原来的 `floorMod(pos.hashCode, 20)` 错峰降级为"同 tick 内的轮转起点"，不再是正确性依赖。

---

## 6. 脚本契约 v2

### 6.1 生命周期

```
compile(源码)      语法检查，失败 → lastError，不创建 Context
   └ setup()       执行一次（整段源码），用 API.on 登记处理器，可创建状态
       └ dispatch(event) × N   调用匹配的处理器
           └ teardown()        内存拔出 / 区块卸载 / 程序重存时执行（可选定义）
```

### 6.2 注册 API

```js
API.on("tick", 20, fn)                      // 每 20 tick（默认单位 tick）
API.on("tick", "1s", fn)                    // 支持 "20t" / "1s" / "500ms"
API.on("me:changed", { id: "minecraft:iron_ingot" }, fn)
API.on("memory:inserted", fn)
API.once("job:done", fn)
API.off(handle)
API.emit("custom:foo", payload)             // 见 §13-Q1
```

- 处理器 `(event) => void`，返回值忽略；异步靠事件，不引入 Promise。
- 同一 topic 多个处理器按注册顺序调用。
- 处理器内部再 `eval`、再注册、阻塞等待一律拒绝。

### 6.3 事件对象

| 字段 | 说明 |
|---|---|
| `type` | topic 字符串 |
| `gameTime` | 服务端游戏时间 |
| `data` | 该类型的只读载荷 |
| `cause` | 可选，触发它的 job id / 事件序号 |

### 6.4 双模式：靠 `API.on` 判定，不写 NBT

| 模式 | 判定 | 执行方式 | 状态 |
|---|---|---|---|
| `STATEFUL` | setup 期间调用过 `API.on/once` | 常驻 Context，setup 一次，之后只 dispatch | 跨事件保留 |
| `LEGACY` | 一次 setup 跑完，没有任何注册 | 每次事件新建 Context + eval + close（= 今天的语义） | 每次清空 |

**判定流程（惰性、只用一次跑）**：

```
第一个事件到达 →
  在"临时 Context"里执行整段源码
    ├─ 期间 API.on 被调用 → 保留这个 Context，注册表生效 → STATEFUL，继续 dispatch 当前事件
    └─ 没有任何注册     → 这次执行本身就是 LEGACY 的首次执行（副作用已发生）
                         丢弃临时 Context → 之后每个事件都新建 Context
```

- 好处：**不需要在 NBT 里加 `programMode` 字段**，模式永远是当前程序文本的函数；改程序即自动重新判定。
- 代价：LEGACY 的首次执行发生在第一个事件上（而不是插入瞬间），与今天"插入后的下一个 tick 执行"一致。
- **判定必须保守**：只要没看到 `API.on/once` 就是 LEGACY。绝不能靠"看起来像新写法"去猜。

### 6.5 示例

```js
let iron = 0;

API.on("tick", "1s", () => {
  const src = API.world.getBlocksByLabel("src")[0];
  const dst = API.world.getBlocksByLabel("dst")[0];
  if (!src || !dst) return;
  const r = API.IO.transfer(src, dst, API.resource.item("minecraft:iron_ingot", 64));
  if (r.isSuccess) iron += r.getTransferred();
});

API.on("me:changed", { id: "minecraft:iron_ingot" }, e => {
  if (e.data.count > 1000) API.emit("custom:full", { count: e.data.count });
});
```

### 6.6 失败处理

- 处理器抛异常 → 记 `lastError`（topic + 行号），**继续**处理下一个事件。
- 同一 runtime 连续 3 次失败 → 停用并提示，等玩家重存程序或重插内存。
- 处理器超时 → 中断并重建 Context（状态丢失，发 `context:rebuilt`），见 §8。

---

## 7. 传输作业化

### 7.1 为什么切片

今天 `TransferExecutor.execute` 一次跑完 plan；事件驱动下一个 `tick` 事件搬 500 组会直接爆掉时间片。
改成可恢复执行器：

```java
public static Step step(TransferPlan plan, int cursor, long moved, long lost,
                        ResourceStack want, TransferOptions opts,
                        ProgramExecutionBudget budget, TransferConfig cfg);

public record Step(Status status, int cursor, long moved, long lost, TransferResult result) {}
// status: DONE / MORE / FAILED
```

- `MORE` = 本时间片用完但 plan 没跑完，游标留给下一次。
- 单步语义完全不变：`extract` 必配 `insert`，插不进去就塞回源，塞不回计入 `lost`。

### 7.2 作业

| 字段 | 说明 |
|---|---|
| `id` | 运行时内自增 |
| `plan` / `cursor` / `moved` / `lost` | 进度 |
| `options` / `want` / `cfg` | 快照，后续改 cfg 不影响 |
| `state` | `RUNNING` / `PAUSED` / `DONE` / `FAILED` / `CANCELLED` |

- `JobTable` 每 runtime 上限 **8**，超额时直接返回失败并说明原因。
- 每 tick 每作业最多推进 `min(remainingOps, batchPerStep)` 个 Move。
- 完成 → 发 `job:done`，载荷是 `TransferResult` 的镜像（`status/moved/lost/failedAt/reason`）。

### 7.3 脚本 API

```js
API.IO.transfer(...)        // 旧语义：同步跑完（小批量），返回 TransferResult
API.IO.transferAsync(...)   // 返回 JobHandle
job.id / job.isDone() / job.cancel() / job.result()
```

- `transfer` 一次跑不完时**仍按旧行为返回 CANCELLED/PARTIAL**，不偷偷转作業——否则旧脚本的 `r.isSuccess` 会永远 false，属于静默破坏。
- 需要切片必须显式 `transferAsync`。

### 7.4 取消（**不回滚**，已定）

| 场景 | 行为 |
|---|---|
| `job.cancel()` | 停止推进，`CANCELLED`，已搬的**保持已搬**，报告实际 `moved` |
| 区块卸载 / 方块移除 | 取消全部作业，不落盘，不发事件 |
| 网格失效 | `PAUSED`，恢复供电继续 |
| 任何失败 | 停止，不反向搬运。`lost` 仅统计"单步内插不回去的量" |

理由：回滚要再走一遍可能已经变化的端点，二次失败会让 `lost` 变得不可解释。宁可报告"搬了一半"。

---

## 8. 预算与看门狗 v2

### 8.1 三层预算（沿用建议上限，可调）

| 层 | 默认 | 作用 |
|---|---|---|
| per-event | 10ms + 速度卡 | 单个处理器能跑多久 |
| per-runtime per-tick | **4ms** | 一个控制器一 tick 最多占多少 |
| per-tick global | **20ms** | 整个模组一 tick 最多占多少 |

其他上限：队列 **256**、作业 **8**、常驻 Context **32**（LRU 驱逐最久未用者，状态丢失发事件）、
每 runtime 每 tick 非周期事件 **8** 条、`me:changed` 合并窗口 **5 tick**。

超限：抛 `ProgramQuotaException` → 终止当前处理器，不杀 runtime，`quotaHits++`。
连续超限 → 自动拉长该 runtime 的 interval（2×、4×…）并提示玩家。

### 8.2 看门狗修正（顺带修掉三条已知问题）

| 问题 | 修正 |
|---|---|
| `close(true)` 可能永久阻塞 | 只在 teardown 调用，改 `close()`；失败就丢引用交给 GC |
| `maxMillis <= 0` 被当成 1ms | `unlimited` 在 `ProgramBudget` 里显式建模，不再复用 0 |
| 中断点与预算同值、无宽限 | 中断时间 = `maxMillis + 200ms`；中断失败只记日志 |

中断后：销毁 Context → 重建 → **不自动重跑**（状态已丢，重跑可能重复搬运）→ 发 `context:rebuilt`。

---

## 9. 生命周期

| 时机 | 动作 | 状态 |
|---|---|---|
| 插入指令内存 | 编译 → 惰性 setup（首个事件） | 新运行态 |
| 拔出指令内存 | 取消作业 → teardown → 关 Context | 全部丢弃，**不再执行** |
| 程序重新保存 | teardown 旧的 → 重编译 → 重新惰性 setup | 全部重置 |
| 内存卡右键提交标签 | 只发 `labels:applied`，**不重编译** | — |
| 区块加载 | 反序列化，不编译（首个事件前惰性） | 作业表为空 |
| 区块卸载 / `setRemoved` | 取消作业 → teardown → 关 Context | 运行态丢失（不落盘） |
| 网格失活 | 暂停周期事件投递，保留 `grid:state` | 队列保留 |
| 网格恢复 | 恢复投递，补发 `grid:state` | — |
| 玩家打开界面 | 可选发 `ui:open`，让出部分时间片 | — |

**存档内容**：控制器只存 `inventory`（含内存）、`upgradeInventory`、`labels`、`owner`。程序在内存物品里，运行态一律不存。

---

## 10. 包与类清单

### 新增

| 包 / 类 | 职责 |
|---|---|
| `program/runtime/ProgramRuntime` | 单控制器运行态：Context、处理器表、预算、作业表 |
| `program/runtime/ProgramRuntimeRegistry` | runtime ↔ BlockPos，生命周期挂接 |
| `program/runtime/ProgramScheduler` | 唯一 tick 钩子、轮转、全局预算 |
| `program/event/ProgramEvent` | sealed 事件族 |
| `program/event/EventBus` | topic 路由 + 订阅过滤 |
| `program/event/EventQueue` | 有界环形队列 + 合并 + 溢出计数 |
| `program/event/EventCoalescer` | 合并规则表 |
| `program/script/ScriptHost` | 常驻 Context 与 LEGACY/STATEFUL 判定 |
| `program/script/HandlerRegistry` | `API.on/off` 落地 |
| `program/job/TransferJob` / `JobTable` / `JobHandle` | 切片作业 |

### 修改

| 类 | 改动 |
|---|---|
| `...ControllerBlockEntity#tick` | 删轮询，改为注册/注销 runtime（保留 `tick` 签名以兼容 provider） |
| `JavaScriptLanguage` | 拆出 `compileToSource`；Context 创建移到 `ScriptHost`；预算/看门狗按 §8 重写 |
| `TransferExecutor` | 新增 `step(...)`，`execute(...)` 用 `step` 循环实现（对外行为不变） |
| `ProgramContextImpl` | `isCancelled` 读运行时状态而非预算；`log` 接 trace 环形缓冲 |
| `InstructionAE` | 注册 `ServerTickEvent`、EventBus 生命周期（`ServerStopping` 清理） |
| `ProgramScreen` | 显示事件计数 / 最后错误 / trace（纯前端） |
| `InstructionMemoryCard` | 只留标签逻辑；程序读写工具方法迁到 `item/InstructionMemoryProgram`（纯整理） |

分层不变：`transfer` 仍不依赖 `script_class` / `langs`；`event` / `runtime` 只依赖 `program.execute` 与 `transfer`。

---

## 11. 分阶段迁移

| 阶段 | 内容 | 验收 | 可回退 |
|---|---|---|---|
| **P0** | EventBus + Scheduler，把现有 20-tick 调用包成 `tick` 事件，**行为与今天完全一致** | 旧程序无变化；tick 耗时不变 | 删钩子即回退 |
| **P1** | 接事件源：`grid:state`、`memory:*`、`labels:applied`、`neighbor:changed`、`time:*` | 断频道立即停；插内存立即生效；插卡不影响执行 | 保留旧 tick 路径 |
| **P2** | 常驻 Context + `API.on` + 惰性双模式判定 | 状态跨 tick 保留；LEGACY 结果与 P0 一致 | 强制 LEGACY 开关 |
| **P3** | `TransferExecutor.step` + 作业表 + `job:done` | 单 tick 搬 500 组不超时；`moved/lost` 与旧实现一致 | 保留同步 `execute` |
| **P4** | ME 存储监听（白名单 + 限流） | 网络变化只触发订阅者 | 关闭订阅 |
| **P5** | trace / 计数 / GUI、文档、删除旧 tick 路径 | CHANGELOG §5 四步人工验证通过 | — |

**P0 是关键**：先证明"总线 + 调度器"能 1:1 复现今天语义，再往上叠功能。不要在 P0 里顺手改传输。

### 测试策略（`src/test` 目前为空）

- `EventBus` / `EventQueue` / `Coalescer`：纯 Java，无 Minecraft 依赖，直接单测。
- `ProgramScheduler`：注入假 `gameTime` 与桩 `ProgramLanguage`，验证轮转与预算。
- `TransferExecutor.step`：假 `ResourcePort`，验证切片后 `moved/lost/failedAt` 与一次性执行一致。
- 兼容回归：固定一组 LEGACY 程序，P0 前后对比 `TransferResult` 与副作用序列。

---

## 12. 兼容矩阵

| 旧写法 | 新模型下的行为 |
|---|---|
| 顶层直接 `API.IO.transfer(...)` | LEGACY，每次 `tick` 事件重跑，语义不变 |
| `API.stop()` | 仍抛 `ProgramStopException`，终止本次 dispatch |
| 依赖"每次重跑清空变量" | LEGACY 保留该语义；判定保守，不会误进 STATEFUL |
| `getBlocksByLabel(...)[0]` | 数组访问已放开，两种模式都可用 |
| 长时间 `while` | 预算/看门狗照旧打断；LEGACY 每次重建，等价 |
| 程序放在指令内存里跨控制器移动 | 不变：物品在哪，程序就在哪 |

---

## 13. 风险与待定

| 风险 | 影响 | 对策 |
|---|---|---|
| 事件风暴（ME / 红石 / 方块） | tick 卡死 | 未订阅不入队 + key 合并 + 全局预算兜底 |
| 常驻 Context 内存 | 32 个约 10–16MB | 上限 + LRU 驱逐 + 指标 |
| GraalJS 非线程安全 | 崩溃 | 硬约束：只在服务端线程 dispatch |
| 切片后语义漂移 | 与旧版结果不一致 | `step` 复用同一段 Move 逻辑 + 对比测试 |
| 中断重建丢状态 | 行为跳变 | 发 `context:rebuilt`，不自动重跑 |
| 模式误判 | 旧程序状态被意外保留 | 只有看到 `API.on/once` 才进 STATEFUL |

仍待定：

1. **脚本间事件**（`API.emit` + 跨控制器订阅）要不要做？编排能力强，但要权限、环路检测、风暴保护。默认关闭。
2. **`me:changed` 粒度**：全网格变化 / 白名单资源 / 仅"跨过阈值"时发。需要先核对 AE2 15.4 的监听接口名。
3. **Context 上限 32 与 LRU 驱逐**是否可接受（被驱逐的脚本状态会丢），或改为"拒绝加载并提示"。
