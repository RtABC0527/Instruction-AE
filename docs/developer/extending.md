# 扩展指南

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

在`program/event/ProgramEvent.java` 的 `permits` 登记。

### 1.3 找发布点

在**产生这件事的地方**发布，事件本身不带业务判断：

`runtimeOf` 会核对 BE 实例，返回 null 说明这台控制器不在注册表里（客户端、或已卸载），直接跳过。

### 1.4 订阅是自动的

**不需要**改 `subscribedTopics()`。脚本写 `API.on("xxx", fn)` 注册后，运行时会在下一次
dispatch 结束时把 topic 加进订阅；没注册的控制器根本收不到这个事件。

唯一的例外是 `tick`：它常驻订阅，因为它是打开会话的心跳。

### 1.5 决定它是否触发脚本

`ProgramRuntime.dispatch` 目前只让 `tick` 进入 `runTick`：

```java
public void dispatch(ProgramEvent event) {
    if (!ProgramTickEvent.TOPIC.equals(event.topic())) {
        return;
    }
    runTick(event);
}
```

新事件如果要**直接执行脚本**，在这里加分支；如果只是给处理器用，把 topic 放过去即可
（`session.dispatch` 只按 `HandlerRegistry` 匹配，不会跑顶层代码）。

### 1.6 想清楚合并策略

高频事件（红石、方块破坏、ME 变化）必须先定三件事，否则 256 容量的队列会丢事件：

- **合并键**：同一 tick 内相同的 `(topic, key)` 只保留一条；
- **每 tick 上限**：例如每 runtime 每 tick 最多 8 条；
- **节流窗口**

优先"模组合成"而不是透传底层回调：采样 + 去抖 + 阈值。

### 1.7 验证

日志里应只在状态变化时出现，而不是每个 tick 一条。

---

## 2. 新增资源类型

1. `ResourceType.register("xxx")`（`ResourceType` 里已有 `ITEM/FLUID/ENERGY` 的写法可参考）。
2. 实现 `ResourceKey` 与 `ResourceParser`，在 `InstructionAE.commonSetup` 注册解析器。
3. 实现 `ResourcePort`（或写一个工厂方法），在 `ResourceTransferRegistries.register(type, factory)` 注册。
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

1. `TransferConfig` 加字段 + getter + fluent setter（返回 `this`）。
2. `TransferOptions` 加 record 分量，`of()` 同步读取。
3. `TransferConfigs.fromMap` 的 `switch` 加分支，并更新 `KNOWN_KEYS`。
4. 快照点在 `IOAPI` 入口，不要在 planner/executor 里读 `TransferConfig`。

---

## 5. 手动测试
