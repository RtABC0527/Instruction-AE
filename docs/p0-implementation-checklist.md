# P0 执行清单：总线 + 调度器（语义 1:1）

> 前置：设计稿见 [event-driven-architecture.md](event-driven-architecture.md)
> 状态：**已实现**，变更明细见 CHANGELOG 顶部条目。
> P0 的唯一目标：**把「谁触发执行」从 BE 轮询换成总线 + 调度器，且行为与今天完全一致**。
> P0 不新增任何脚本能力。

---

## 前置条件（没做这三件，后面别开工）

| # | 事项 | 说明 |
|---|---|---|
| 0.1 | **首次提交** | 仓库 `git log` 为空、80 个文件全部未跟踪。先 `git add -A && git commit`，否则"可回退"是空话 |
| 0.2 | **确认构建环境** | 本机 `java` 不存在、`~/.gradle` 无依赖缓存、无 AE2 jar。P0 的编译/运行验证要在桌面端做，或先装 JDK 17 并首次联网拉依赖（体积大，手机上不现实） |
| 0.3 | **基线采样** | 用一台控制器 + 固定程序跑 5 分钟，记录：执行次数、`TransferResult.moved` 总量、tick 耗时。P0 完成后逐项对比 |

---

## 任务

### T1 — 事件对象

**新建** `program/event/ProgramEvent.java`

```java
public sealed interface ProgramEvent permits ProgramTickEvent {
    String topic();
    long gameTime();
    long sequence();
}
```

**新建** `program/event/ProgramTickEvent.java`：`record ProgramTickEvent(long gameTime, long sequence) implements ProgramEvent`

- `topic()` 返回 `"tick"`。
- 不加 `data`、不加 `runtimeId`（P0 用不到，等 P2 再长）。

**验收**：编译通过；无 Minecraft 依赖（可被纯 Java 单测引用）。

---

### T2 — 事件总线

**新建** `program/event/EventBus.java`

```java
public final class EventBus {
    public static EventBus get();                 // 全局单例
    public void subscribe(ProgramRuntime rt, Set<String> topics);
    public void unsubscribe(ProgramRuntime rt);
    public void publish(ProgramRuntime target, ProgramEvent e);  // 入队，同一 tick 内 tick 去重
    public void clear();                          // 关服调用
}
```

- 只做投递，不做执行；不做线程切换（P0 所有源都在服务端线程）。
- 订阅表 `Map<ProgramRuntime, Set<String>>`，未订阅的 topic 直接丢。
- `publish` 里对 `tick` 做"同 tick 去重"：队列里已有未消费的 `tick` 就不再加。
- 线程安全策略：**只在服务端线程访问**，不加锁；`clear()` 只在关服时调。

**验收**：单测覆盖"未订阅不投递""tick 去重""unsubscribe 后不再入队"。

---

### T3 — 有界队列

**新建** `program/event/EventQueue.java`

```java
public final class EventQueue {
    public EventQueue(int capacity);   // P0 固定 256
    public boolean offer(ProgramEvent e);  // 满则丢弃最旧，返回 false 表示发生过丢弃
    public ProgramEvent poll();
    public boolean isEmpty();
    public int size();
    public long droppedCount();
}
```

- 环形缓冲，`ArrayDeque` + 手动丢弃即可，别写花哨的 ring buffer。
- 溢出：`poll()` 掉最旧 + `dropped++`，**不抛异常**。

**验收**：单测"容量 256 时插入 300 条，size=256、dropped=44、最旧的 44 条被丢"。

---

### T4 — 运行时

**新建** `program/runtime/ProgramRuntime.java`

```java
public final class ProgramRuntime {
    ProgramRuntime(InstructionLogisticsControllerBlockEntity be);

    boolean isDue(long gameTime);        // (gameTime + phase) % 20 == 0
    boolean isRunnable();                // grid active && cachedProgramExecutor != null
    void dispatch(ProgramEvent e);       // 调 executor，catch ProgramException 后 log.info
    ProgramQueue queue();
    InstructionLogisticsControllerBlockEntity blockEntity();
}
```

- `phase` 在构造时算一次：`Math.floorMod(be.getBlockPos().hashCode(), 20)`（**与今天逐字相同**）。
- `dispatch` 内容 = 今天 `tick` 方法体的最后三行：`execute(new ProgramContextImpl<>(...))` → `catch ProgramException` → `be.setChanged()`。
- `context` 的构造参数保持：`be.labels`、`be.getOwnerPlayer()`、`be.getBudget()`。
- **保留 `be.setChanged()`**（这是已知问题 #6，但 P0 要 1:1，留到 P5 再删）。

**BE 需要新增的访问器**（最小改动）：
`getCachedProgramExecutor()`（可空）、`getBudget()`、`isGridActive()`（`mainGridNode != null && mainGridNode.isActive()`）。

**验收**：`isDue` 用 `(gameTime, phase)` 的真值表做单测；10 个不同坐标的 phase 覆盖 0–19。

---

### T5 — 注册表

**新建** `program/runtime/ProgramRuntimeRegistry.java`

```java
public final class ProgramRuntimeRegistry {
    static void register(InstructionLogisticsControllerBlockEntity be);   // onLoad
    static void unregister(InstructionLogisticsControllerBlockEntity be); // setRemoved / onChunkUnloaded
    static List<ProgramRuntime> all(ServerLevel level);                   // 调度用
    static void clearLevel(ServerLevel level);
    static void clearAll();
}
```

- 结构：`Map<ResourceKey<Level>, Map<BlockPos, ProgramRuntime>>`，`LinkedHashMap` 保插入序。
- `register` 幂等（同 pos 已存在则复用）。
- `unregister` 幂等。
- **必须**在 `LevelEvent.Unload` 调 `clearLevel`，防止维度卸载后残留。

**验收**：单测（用假 key）覆盖"重复注册不重复""unregister 后 all() 为空""clearLevel 只清本维度"。

---

### T6 — 调度器

**新建** `program/runtime/ProgramScheduler.java`

```java
@Mod.EventBusSubscriber(modid = MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProgramScheduler {
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;   // 1.20.1 Forge 是 Phase.END
        ...
    }

    @SubscribeEvent public static void onLevelUnload(LevelEvent.Unload e) { ... }
    @SubscribeEvent public static void onServerStopping(ServerStoppingEvent e) { ... }
}
```

每个 tick：

```
for (ServerLevel level : server.getAllLevels())
  for (ProgramRuntime rt : ProgramRuntimeRegistry.all(level))
     if (!rt.isRunnable()) { rt.queue().clear(); continue; }   // 不排队、不积压
     if (rt.isDue(level.getGameTime())) bus.publish(rt, new ProgramTickEvent(...))
     while (!rt.queue().isEmpty()) rt.dispatch(rt.queue().poll())
```

**P0 只测量、不截断**：统计 `tickTotalNanos / maxNanos / dispatchCount`，写进 `ProgramSchedulerStats`，超 20ms 只打一条 warn（带冷却）。
**不要**在 P0 启用 4ms/20ms 切片——一个 6ms 的脚本会被切死，结果就不一致了。

**验收**：10 台控制器、相位分散时，每 tick 的 dispatch 次数与基线相同；空转时 `dispatchCount == 0`。

---

### T7 — BE 接线

**修改** `blockentity/InstructionLogisticsControllerBlockEntity.java`

| 改动 | 细节 |
|---|---|
| 删除 `tick(...)` 静态方法 | 整段轮询逻辑（相位 + 门禁 + execute + setChanged）搬进 `ProgramRuntime` |
| `onLoad()` 末尾 | `ProgramRuntimeRegistry.register(this)`（放在 `getMainGridNode().create(...)` 之后） |
| `setRemoved()` | `ProgramRuntimeRegistry.unregister(this)` |
| `onChunkUnloaded()` | 同上（两处都调，幂等） |
| 新增 | `getCachedProgramExecutor()`、`getBudget()`、`isGridActive()` |

**不要**改 `onUpgradesChanged`（预算重建逻辑不变）。

---

### T8 — 关掉 BlockEntityTicker

**修改** `block/InstructionLogisticsControllerBlock.java`：`getTicker(...)` 直接 `return null`。

- 保留方法和注解（`EntityBlock` 接口要求），只是不再提供 ticker。
- 这样"每 tick 谁扫控制器"只剩调度器一个答案，避免两套机制并存。

**验收**：删掉 ticker 后 P0 仍能执行（说明调度器真的在驱动）；把 `ProgramScheduler` 临时停用则完全不执行（说明没有残留路径）。

---

### T9 — 模组初始化

**修改** `InstructionAE.java`：不需要手动注册——`@Mod.EventBusSubscriber(Bus.FORGE)` 会自动挂上。
确认没有第二处 `MinecraftForge.EVENT_BUS.register` 造成重复订阅。

---

### T10 — 等价性护栏（最容易漏）

| 项 | 要求 |
|---|---|
| 相位公式 | 逐字保留 `(gameTime + phase) % 20 == 0`，不要改成 `% 20 == phase`（负数坐标下不等价） |
| 门禁 | `mainGridNode != null && mainGridNode.isActive()`，**不要**换成 `getGridNode(null).isActive()`（两者在节点未创建时行为不同） |
| 预算 | 复用 BE 上那一个 `budget` 实例；`reset()` 仍由 `JavaScriptLanguage` 在 execute 开头调用 |
| 异常 | 只 catch `ProgramException`，`log.info(e.getMessage())`，不上抛 |
| `setChanged()` | 每次 dispatch 后照旧调 |
| 执行顺序 | 控制器之间顺序可能变化（原来按区块 ticker 顺序，现在按注册顺序）。单控制器行为不变，日志顺序变化可接受 |
| 客户端 | BE `tick` 原本有 `level.isClientSide()` 早退；现在由"只有 ServerLevel 进注册表"保证 |

---

### T11 — 测试

**新增** `src/test/java/.../event/EventQueueTest.java`、`EventBusTest.java`、`runtime/SchedulerDueTest.java`

- 三个测试都不依赖 Minecraft 类（`EventQueue`/`EventBus`/`isDue` 都是纯逻辑），可脱离 Forge 跑。
- 需要加测试依赖：
  ```groovy
  testImplementation 'org.junit.jupiter:junit-jupiter:5.10.2'
  test { useJUnitPlatform() }
  ```
- `ProgramRuntime` 依赖 BE，不单测；`isDue` 抽成静态纯函数 `ProgramScheduler.isDue(long gameTime, int phase)` 后再测。
- 不要为了测试去 mock `BlockEntity`——成本高、收益低。

---

### T12 — 手工验收（对齐 CHANGELOG §5）

1. 控制器通电接频道，插入指令内存 → 程序每秒执行（用 `TransferResult` 搬运量确认）。
2. 断频道 → 立即停止；恢复 → 立即继续。
3. 拔出指令内存 → 停止；插回 → 恢复。
4. 10 台控制器同时运行 → 每 tick 总耗时 ≤ 基线 + 0.5ms。
5. 走出区块再回来 → 程序继续，registry 无重复（日志计数）。
6. 换维度 / 退服再进 → 无残留、不重复执行。

---

## P0 明确不做

- 不加 `API.on` / `API.emit`，不加常驻 Context（P2）
- 不改 `TransferExecutor`，不做作业（P3）
- 不改任何预算数值，不启用时间片截断
- 不接 ME / 红石 / 方块 / 时间事件（P1）
- 不改 GUI、不加 trace 面板（P5）
- 不删 `setChanged()`
- 不整理 `InstructionMemoryCard` 里的程序工具方法（纯整理，单独提交）

---

## 风险

| 风险 | 后果 | 对策 |
|---|---|---|
| registry 泄漏（卸载不移除） | 越跑越卡，最终操作已卸载 BE | `setRemoved` + `onChunkUnloaded` 双保险 + 每 tick 丢弃 `be.isRemoved()` 的条目 |
| 区块加载时 `onLoad` 重复调用 | 重复 runtime 导致双倍执行 | `register` 按 pos 幂等 |
| 1.20.1 的 tick 事件 API 与高版本不同 | 编译不过 | 用 `TickEvent.ServerTickEvent` + `Phase.END`；不要用 `ServerTickEvent.Post` |
| 顺序变化掩盖了真实问题 | 排查困难 | 保留 `setChanged()` 与相位公式，先排除变量 |
| 没有基线数据 | "1:1" 无法证明 | 0.3 必须先做，记录执行次数与 moved 总量 |

---

## 回退

1. `getTicker` 恢复返回 `InstructionLogisticsControllerBlockEntity::tick`（T8 反向）
2. 恢复 `tick` 方法体（T7 反向）
3. 删除 `program/event`、`program/runtime` 两个包
4. 若已提交基线，`git revert` 整个 P0 提交即可

预计改动量：**新增 8 个文件（约 350–450 行）+ 修改 3 个文件（约 40 行）+ 3 个测试**。
