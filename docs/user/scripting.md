# Scripting API

## 1. Execution model

Two rules describe everything:

1. **The top level runs once**, when the session opens. Use it for setup and handler registration.
2. **After that only handlers run** — functions registered with `API.on` are called when a matching
   event arrives.

```js
let count = 0;                  // runs once, then persists

API.on("tick", () => {          // called for each tick event
  count++;                      // keeps growing, not reset per tick
});
```

The session is rebuilt (and variables are reset) when the **program is edited**, when the
**watchdog interrupts** it, or when the **chunk reloads**. Losing power or channel only pauses it.

## 2. Events

```js
API.on("tick", fn)          // every tick event (about once per second)
API.on("tick", 5, fn)       // every 5th tick event (about every 5 seconds)
API.once("tick", fn)        // fires once, then unregisters itself
API.off(handle)             // unregister manually; handle is what on/once returned
```

- The second argument counts **events**, not game ticks. `tick` arrives about once per second,
  so `5` means roughly 5 seconds.
- Handler signature is `(event) => void`; return values are ignored.
- The event object is `{ type, gameTime, sequence }`.

Only the `tick` topic exists today.

## 3. Finding blocks

```js
const blocks = API.world.getBlocksByLabel("src");   // ScriptBlock[]
const first  = blocks[0];
const there  = API.world.getBlockByXYZ(10, 64, -3); // ScriptBlock or null
API.world.isLoaded(10, 64, -3);                     // boolean
API.world.getDimension();                           // "minecraft:overworld"
API.world.getTime();                                // 0..23999
API.world.getDays();
API.world.isRaining();
```

`ScriptBlock` provides `getX()` / `getY()` / `getZ()` / `getBlockID()` / `getBlockEntityType()` /
`getTags()` / `describe()`. It can be the source or the target of a transfer.

> `getBlocksByLabel` returns an empty array in three different situations: the label does not
> exist, the label has no blocks, or the blocks are not loaded. Scripts cannot distinguish them.
> First check that the label was actually submitted (right clicking the controller reports the count).

## 4. Describing resources

```js
API.resource.item("minecraft:iron_ingot", 64)   // items
API.resource.fluid("minecraft:water", 1000)     // fluid, in mB
API.resource.energy(500)                        // FE
API.resource.resource("minecraft:iron_ingot", 64)   // infers the type
```

Or pass the resource as an object to `transfer` directly:

```js
API.IO.transfer(src, dst, { id: "minecraft:iron_ingot", amount: 64 });
API.IO.transfer(src, dst, { type: "fluid", id: "minecraft:water", amount: 1000 });
API.IO.transfer(src, dst, { type: "energy", amount: 500 });
```

- `id` is the full resource id (`minecraft:iron_ingot`); when you give `type`, it can be
  either that id or just the path (`iron_ingot`).
- Without `type` the id is looked up as an item unless it starts with `item:`, `fluid:` ...
- `count` is accepted as an alias for `amount`.

The amount must be greater than zero, otherwise it throws.

## 5. Transferring

```js
API.IO.transfer(src, dst, stack)                    // default config
API.IO.transfer(src, dst, stack, { batchMax: 8 })   // with config
API.IO.transfer([srcA, srcB], dst, stack)           // multiple sources
API.IO.transfer(src, [dstA, dstB], stack)           // multiple targets
```

### Configuration keys

| Key | Type | Meaning |
|---|---|---|
| `batchMax` | number | maximum amount per batch, unlimited by default |
| `insertSide` | string | target face: `up` / `down` / `north` / `south` / `east` / `west` |
| `extractSide` | string | source face |
| `insertSlots` | number array | target slot indexes to use |
| `extractSlots` | number array | source slot indexes to use |
| `strategy` | string | `AVERAGE` / `PRIORITY` / `RANDOM`, how to split across sources/targets |

- Keys are **case-insensitive** and ignore underscores (`batch_max` == `batchMax`).
- `null` or omitted means all defaults.
- **Unknown keys throw** and list the legal keys — a typo is never silently ignored.

### `TransferResult`

| Member | Meaning |
|---|---|
| `isSuccess()` / `isPartial()` / `isFailed()` / `isCancelled()` | the four states |
| `isOK()` | success or partial |
| `getTransferred()` | amount actually moved |
| `getLost()` | amount genuinely lost when an extract could not be put back |
| `getFailedAt()` | index of the failing move, `-1` when none |
| `getReason()` / `getReasonCode()` | human readable / structured reason |
| `getStack()` / `getConfig()` | the request and its config |

Transfer is fail-fast. Inside a single move it is "extract then insert"; if the insert fails it tries
to put the amount back into the source, and whatever cannot be put back is counted in `getLost()`.

## 6. Logging

```js
API.log("moving 64 iron");
```

Writes to the server log (not shown to players yet) and counts against the log-line budget.

## 7. Reading ME stock

```js
API.ME.isConnected();                 // is the controller on an ME network
API.ME.getCount("minecraft:iron_ingot");
API.ME.has("minecraft:iron_ingot");
```

Read only. ME cannot be used as a `transfer` endpoint yet.

## 8. Budget and limits

| Limit | Default |
|---|---|
| Time per dispatch | `10 + speed cards` ms |
| Operations per dispatch | `200 + 10 × speed cards` |
| Scheduler script budget per server tick | 40 ms shared by all controllers |
| Events per controller per tick | 8 |
| Energy per event on a handled topic | `400 AE × 0.5^energy cards` |
| Internal energy cache | `10000 AE × 2^energy cards` |
| Log lines | 1000 |
| Event queue | 256 per controller, oldest dropped when full |

- Over budget: aborts **this dispatch**, session and variables survive.
- Infinite loop: the watchdog interrupts at `budget + 200ms`, the **session is discarded** and rebuilt
  next tick (variables reset).
- Handler exception: logged, session survives, the next event continues.
- Once the shared per-tick budget is used, remaining events stay queued for the next tick; the
  starting controller rotates every pass. A single dispatch is still bounded by its own watchdog.

## 9. Common errors

| Symptom | Cause |
|---|---|
| Program runs once and stops | No `API.on` registered, or handlers registered after setup |
| `unknown config key: xxx` | typo in the config; the message lists legal keys |
| `must be one of up/down/...` | wrong `insertSide` / `extractSide` |
| `Amount must >0` | zero or negative amount passed to `API.resource.*` |
| Handlers stop and variables reset | session rebuilt: program edited, or watchdog fired |
| `getBlocksByLabel` always empty | label not submitted, no blocks in it, or blocks unloaded |
| `port contract violated` / `getReasonCode() == "PORT_CONTRACT"` | a storage port reported a move outside the requested range; check the server log |

---

# 脚本 API（中文）

## 1. 执行模型

程序的行为只有两条规则：

1. **顶层代码只执行一次**（会话打开时），用来做初始化、注册处理器；
2. **之后只跑处理器**——`API.on` 注册的函数在对应事件到达时被调用。

```js
let count = 0;                  // 只执行一次，之后一直保留

API.on("tick", () => {          // 每个 tick 事件调用一次
  count++;
  // count 会一直累加，不会因为下一轮而清零
});
```

会话在**程序被修改**、**被看门狗打断**、**区块重新加载**时重建，那时变量才会清零。
断电/断频道只是暂停，变量保留。

## 2. 事件

```js
API.on("tick", fn)          // 每个 tick 事件（约每秒一次）
API.on("tick", 5, fn)       // 每 5 个 tick 事件（约每 5 秒）
API.once("tick", fn)        // 触发一次后自动注销
API.off(handle)             // 手动注销，handle 是 on/once 的返回值
```

- 第二个参数是**事件个数**，不是游戏刻。`tick` 事件约每秒一个，所以 `5` ≈ 5 秒。
- 处理器签名 `(event) => void`，返回值被忽略。
- `event` 对象：`{ type, gameTime, sequence }`。

目前只有 `tick` 一个 topic。

## 3. 找方块

```js
const blocks = API.world.getBlocksByLabel("src");   // ScriptBlock[]
const first  = blocks[0];
const there  = API.world.getBlockByXYZ(10, 64, -3); // ScriptBlock 或 null
API.world.isLoaded(10, 64, -3);                     // boolean
API.world.getDimension();                           // "minecraft:overworld"
API.world.getTime();                                // 0..23999
API.world.getDays();
API.world.isRaining();
```

`ScriptBlock` 提供：`getX()` / `getY()` / `getZ()` / `getBlockID()` / `getBlockEntityType()` / `getTags()` / `describe()`。

它既能当搬运的源，也能当目标。

> 注意：`getBlocksByLabel` 在「标签不存在」「标签没有方块」「方块不在加载范围内」三种情况下都返回空数组，
> 脚本无法区分。排查时先确认标签真的提交过（右键控制器会提示写入数量）。

## 4. 描述资源

```js
API.resource.item("minecraft:iron_ingot", 64)   // 物品
API.resource.fluid("minecraft:water", 1000)     // 流体（mB）
API.resource.energy(500)                        // FE
API.resource.resource("minecraft:iron_ingot", 64)   // 自动识别类型
```

也可以直接传对象给 `transfer`：

```js
API.IO.transfer(src, dst, { id: "minecraft:iron_ingot", amount: 64 });
API.IO.transfer(src, dst, { type: "fluid", id: "minecraft:water", amount: 1000 });
API.IO.transfer(src, dst, { type: "energy", amount: 500 });
```

- `id` 是完整资源 id（`minecraft:iron_ingot`）；给了 `type` 时可以写完整 id，也可以只写路径（`iron_ingot`）。
- 没给 `type` 时按物品查；`item:` / `fluid:` 开头则按前缀识别类型。
- `count` 可作为 `amount` 的别名。

数量必须大于 0，否则直接抛错。

## 5. 搬运

```js
API.IO.transfer(src, dst, stack)                    // 默认配置
API.IO.transfer(src, dst, stack, { batchMax: 8 })   // 带配置
API.IO.transfer([srcA, srcB], dst, stack)           // 多源
API.IO.transfer(src, [dstA, dstB], stack)           // 多目标
```

### 配置项

| 键 | 类型 | 说明 |
|---|---|---|
| `batchMax` | 数字 | 单批最大数量，默认不限制 |
| `insertSide` | 字符串 | 目标接入面：`up` / `down` / `north` / `south` / `east` / `west` |
| `extractSide` | 字符串 | 源抽出面 |
| `insertSlots` | 数字数组 | 目标只允许的槽位下标 |
| `extractSlots` | 数字数组 | 源只允许的槽位下标 |
| `strategy` | 字符串 | `AVERAGE` / `PRIORITY` / `RANDOM`，决定在多个源/目标间怎么分配 |

- 键名**大小写不敏感**，下划线会被忽略（`batch_max` 等价于 `batchMax`）。
- 传 `null` 或省略 = 全部默认值。
- **未知键会抛异常**并列出合法键——拼错不会被静默忽略。

### 返回值 `TransferResult`

| 成员 | 说明 |
|---|---|
| `isSuccess()` / `isPartial()` / `isFailed()` / `isCancelled()` | 四种状态 |
| `isOK()` | 成功或部分成功 |
| `getTransferred()` | 实际搬动的数量 |
| `getLost()` | 卡在"抽出来又放不回去"的过程中真正丢失的数量 |
| `getFailedAt()` | 出错发生在第几个搬运单元（-1 表示没出错） |
| `getReason()` / `getReasonCode()` | 人类可读原因 / 结构化原因码 |
| `getStack()` / `getConfig()` | 本次请求的资源与配置 |

搬运失败即停。单个搬运单元内部是「先抽再插」，插不进去会尽量塞回源；塞不回去的量记在 `getLost()`。

## 6. 日志

```js
API.log("moving 64 iron");
```

写进服务器日志（暂时不在游戏内显示），同时计入日志行数预算。

## 7. 读 ME 库存

```js
API.ME.isConnected();                 // 控制器是否接在 ME 网络上
API.ME.getCount("minecraft:iron_ingot");
API.ME.has("minecraft:iron_ingot");
```

只读。目前 ME 还不能直接当 `transfer` 的源或目标。

## 8. 预算与限制

| 限制 | 默认值 |
|---|---|
| 单次处理时间 | `10 + 速度卡数` 毫秒 |
| 单次处理操作数 | `200 + 10 × 速度卡数` |
| 调度器每 tick 脚本预算 | 40 毫秒（所有控制器共享） |
| 每台控制器每 tick 处理事件 | 8 条 |
| 有处理器 topic 上每个事件的耗电 | `400 AE × 0.5^能量卡数` |
| 内部能源缓存 | `10000 AE × 2^能量卡数` |
| 日志行数 | 1000 |
| 事件队列 | 每台控制器 256 条，满了丢最旧 |

- 超预算：中断**本次**处理，会话和变量保留。
- 死循环：看门狗在 `预算 + 200ms` 时打断，**会话作废**，下个 tick 重建（变量清零）。
- 处理器抛异常：只记日志，会话保留，下一个事件继续。
- 共享的每 tick 预算用完后，未处理事件留在队列里等下一个 tick；每轮轮转起始控制器。
  单次派发仍受自己的看门狗限制。

## 9. 常见错误

| 现象 | 原因 |
|---|---|
| 程序只跑一次就不动了 | 没注册任何 `API.on`，或者处理器在 setup 之后才注册 |
| `unknown config key: xxx` | 配置键拼错，异常信息里有合法键列表 |
| `must be one of up/down/...` | `insertSide` / `extractSide` 写错 |
| `Amount must >0` | `API.resource.*` 数量传了 0 或负数 |
| 处理器突然全部失效、变量清零 | 会话被重建：改过程序、或触发了看门狗 |
| `getBlocksByLabel` 总是空数组 | 标签没提交、标签里没有方块、或方块没加载 |
| `port contract violated` / `getReasonCode() == "PORT_CONTRACT"` | 存储端口报告的搬运量超出请求范围；查看服务器日志 |
