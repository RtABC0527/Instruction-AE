# 脚本 API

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
API.on("tick", fn)                     // 每个 tick 事件（约每秒一次）
API.on("tick", { interval: 5 }, fn)    // 每 5 个 tick 事件（约每 5 秒）
API.once("tick", fn)                   // 触发一次后自动注销
API.off(handle)                        // 手动注销，handle 是 on/once 的返回值
```

- 配置对象目前只有 `interval` 一个选项，未知键会抛错。它是**事件个数**，不是游戏刻；省略或填
  `0` 表示每个事件都触发。`tick` 事件约每秒一个，所以 `5` ≈ 5 秒。
- 处理器签名 `(event) => void`，返回值被忽略。
- `event` 对象：`{ type, gameTime, sequence }`。

目前只有 `tick` 一个 topic。

## 3. 找方块

```js
const blocks = API.world.getBlocksByLabel("src");   // ScriptBlock[]
const first  = blocks[0];
API.world.hasLabel("src");                          // boolean
const there  = API.world.getBlockByXYZ(10, 64, -3); // ScriptBlock 或 null
API.world.isLoaded(10, 64, -3);                     // boolean
API.world.getDimension();                           // "minecraft:overworld"
API.world.getTime();                                // 0..23999
API.world.getDays();
API.world.isRaining();
```

`ScriptBlock` 提供：`getX()` / `getY()` / `getZ()` / `getBlockID()` / `getBlockEntityType()` / `getTags()` / `describe()`。

它既能当搬运的源，也能当目标。

> 注意：`getBlocksByLabel` 只返回已加载的方块。先用 `hasLabel` 判断控制器是否保存了这个标签；
> `hasLabel` 为真但数组为空，说明标签里的方块都没加载（或标签本身为空）。
> 排查时也可以确认标签真的提交过（右键控制器会提示写入数量）。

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

## 7. ME 库存与搬运

```js
API.ME.isConnected();                 // 控制器是否接在 ME 网络上
API.ME.getCount("minecraft:iron_ingot");
API.ME.has("minecraft:iron_ingot");

const me = API.ME.get();              // StoragePort；未连接时为 null
API.IO.transfer(src, me, API.resource.item("minecraft:iron_ingot", 64));
API.IO.transfer(me, dst, API.resource.fluid("minecraft:water", 1000));
```

`API.ME.get()` 把 ME 网络作为 `StoragePort` 返回，可直接当 `API.IO.transfer` 的源或目标；
控制器没有 ME 连接时返回 `null`。AE 存储支持物品和流体；能量没有对应的 AE key，
不能通过 ME 搬运。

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
- 事件付不起能源费用时留在队列里，下一个 tick 重试。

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
| `getReasonCode() == "UNKNOWN"` | 目标插入在提取后抛异常，目标库存状态未知，因此没有盲目回滚 |
