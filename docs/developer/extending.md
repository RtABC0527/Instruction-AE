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

---

# 扩展指南（中文）

四类常见改动，照顺序做就不会漏。

---

## 1. 新增一个事件 topic

### 1.1 定义事件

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

### 1.2 登记到 sealed 接口

在 `program/event/ProgramEvent.java` 的 `permits` 登记。

### 1.3 找发布点

在**产生这件事的地方**发布，事件本身不带业务判断。

`runtimeOf` 会核对 BE 实例，返回 null 说明这台控制器不在注册表里（客户端、或已卸载），直接跳过。

### 1.4 订阅是自动的

**不需要**改 `subscribedTopics()`。脚本写 `API.on("xxx", fn)` 注册后，运行时会在下一次
dispatch 结束时把 topic 加进订阅；没注册的控制器根本收不到这个事件。

唯一的例外是 `tick`：它常驻订阅，因为它是打开会话的心跳。

### 1.5 决定它是否触发脚本

`ProgramRuntime.dispatch` 对所有 topic 一视同仁：检查网格和程序、按需打开会话、重置本次
派发预算，再调用 `session.dispatch`。不需要加任何按 topic 的分支。

调度器只对 `tick` 应用控制器的相位；其他事件在产生的地方直接 `EventBus.publish`，
由调度器下一次遍历时 drain。不要把它拖到这台控制器的 tick 相位再派发——那会让偶发事件
因为错误的理由被延迟。

### 1.6 想清楚合并策略

高频事件（红石、方块破坏、ME 变化）必须先定三件事，否则 256 容量的队列会丢事件：

- **合并键**：同一 tick 内相同的 `(topic, key)` 只保留一条；
- **每 tick 上限**：例如每 runtime 每 tick 最多 8 条；
- **节流窗口**。

优先"模组合成"而不是透传底层回调：采样 + 去抖 + 阈值。

### 1.7 验证

日志里应只在状态变化时出现，而不是每个 tick 一条。

---

## 2. 新增资源类型

1. `ResourceType.register("xxx")`（`ResourceType` 里已有 `ITEM/FLUID/ENERGY` 的写法可参考）。
2. 实现 `ResourceKey` 与 `ResourceParser`，在 `InstructionAE.commonSetup` 注册解析器。
3. 实现 `ResourcePort`（或写一个工厂方法），在 `ResourceTransferRegistries.register(type, factory)` 注册。
   `insert`/`extract` 必须返回真实变化量，且不超过 `stack.amount()`；`simulate*` 必须返回
   「这次请求会变化多少」，不是 handler 的总容量。端口返回值超出请求量时，执行器会补偿并报告损失。
4. 在 `ResourceAPI` 加一个构造入口（参考 `item()` / `fluid()` / `energy()`）。
5. 补语言文件、配方与文档。

---

## 3. 新增脚本 API

1. 在对应的 `*API` 类里加方法，**必须**标 `@HostAccess.Export`。
2. 入口先 `ctx.budget().checkTime()`；会产生搬运的再加 `consumeOperation()`。
3. 返回数组没问题（`HostAccess` 已放开数组/列表下标访问）；返回对象要确保用到的成员都标了导出。
4. 参数如果来自对象，先转成明确类型再进业务，别把 `Value` 传进 `transfer` 层。

---

## 4. 新增配置项

1. `TransferConfig` 加字段 + getter + fluent setter（返回 `this`，setter 里先 `checkMutable()`）。
2. 在 `TransferConfig.copy()` 里复制新字段——`freeze()` 靠它做快照。
3. 在 `TransferConfig.CONVERTER` 上用 `.key(name, parser, setter)` 注册该键，并更新 `KNOWN_KEYS`。
4. 快照点仍在 `IOAPI` 入口，planner/executor 不读脚本手里的 builder。

---

## 5. 手动测试

1. 带 `API.on("tick", ...)` 的程序每秒执行；
2. 只有顶层代码的程序只执行一次，日志有 `registered no event handlers`；
3. 断频道立即停、恢复后继续（状态不丢）；
4. 改程序后会话重建、状态重置；
5. 跨区块、退服再进不重复执行、不泄漏 `Context`。

改到事件层时再加一条：没注册该 topic 的控制器日志/耗时不应有任何变化。
