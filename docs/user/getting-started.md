# Getting Started

## 1. What you need

- One **Instruction Logistics Controller**
- One **Instruction Memory** (the program lives here)
- One **Instruction Memory Card** (for labelling blocks)
- An ME network with power and a free channel

Recipes are in the recipe book / JEI; all mod items are in the "Instruction Applied Energistics"
creative tab.

## 2. Place the controller

Attach it to your ME network (glass cable is enough). It needs a **channel** and **power**;
without them it executes nothing.

## 3. Label your blocks

1. Hold the **memory card** and pick the current label in its item screen (e.g. `src`).
2. Right click a block to add that position to the label; right click again to remove it.
3. Right click the **controller** with the card to hand over all labels. Chat will report
   "applied N labels (M blocks)".

Labels are the only way a script finds blocks, so label the source and target chests first.

## 4. Insert the program

1. Put the **instruction memory** into the controller slot.
2. Right click the controller, then press "Switch to JavaScript programming page".
3. Write code, press "Save & Quit".

The program page only opens when a memory is inserted; otherwise you get "Lack of instruction memory".

## 5. First program

Move 64 iron ingots from the first `src` block to the first `dst` block, once per second:

```js
API.on("tick", () => {
  const src = API.world.getBlocksByLabel("src")[0];
  const dst = API.world.getBlocksByLabel("dst")[0];
  if (!src || !dst) return;

  API.IO.transfer(src, dst, API.resource.item("minecraft:iron_ingot", 64));
});
```

> `API.log("message")` writes to the server log. It is not shown to players yet.

## 6. When does it run

| Situation | Result |
|---|---|
| After saving a program | The next tick (≤1 s) runs the top level once, then events drive it |
| Normal operation | A `tick` event about once per second |
| Power/channel lost | Paused; resumes where it left off, variables preserved |
| Memory pulled out | Program unloaded, execution stops |
| Program edited | Session rebuilt, variables reset |
| An event arrives for a topic with a handler | Energy is paid for that event; it is skipped if neither the cache nor the AE grid can cover it |
| Energy card installed | Halves the per-event cost and doubles the internal energy cache |

The controller has a separate AE energy cache (10000 AE base, doubled per energy card). Each
event for a handled topic costs 400 AE base (20 AE per game tick × 20 ticks), halved per energy
card. The cache is used first, then the AE grid covers the rest. A controller with no handler for
the event's topic does not consume power.

**Important**: the program is not re-run every second. The top level executes once; periodic work
must be inside `API.on("tick", ...)`. A program with no handlers runs once and then waits.

Next: [scripting.md](scripting.md).

---

# 上手（中文）

## 1. 准备

- 一台**指令物流控制器**
- 一枚**指令内存**（程序写在这里）
- 一枚**指令内存卡**（给方块打标签用）
- 已通电、接好频道的 ME 网络

配方在配方书 / JEI 里查（模组物品都在「指令能源学」创造标签页里）。

## 2. 放下控制器

把控制器贴在 ME 网络上（玻璃线缆即可）。它需要**频道**和**电**，没通电时不执行任何东西。

## 3. 给方块打标签

1. 手持**指令内存卡**，在物品界面里选好当前标签（比如 `src`）。
2. 右键一个方块 → 这个坐标被加进当前标签；再右键一次则移除。
3. 手持卡**右键控制器** → 卡上的全部标签复制给控制器，聊天栏会提示
   「已写入 N 个标签、M 个方块」。

标签是脚本里找方块的唯一方式，所以先给源箱子和目标箱子打好标签。

## 4. 插入程序

1. 把**指令内存**放进控制器槽位（界面里那个单独的槽）。
2. 右键控制器打开管理页，点「切换至 JavaScript 编程页面」。
3. 写代码，点「保存并退出」。

编程页只有在插了指令内存时才能打开，否则会提示「缺少指令内存」。

## 5. 第一个程序

每秒把 `src` 标签里第一个方块中的 64 个铁锭搬到 `dst`：

```js
API.on("tick", () => {
  const src = API.world.getBlocksByLabel("src")[0];
  const dst = API.world.getBlocksByLabel("dst")[0];
  if (!src || !dst) return;

  API.IO.transfer(src, dst, API.resource.item("minecraft:iron_ingot", 64));
});
```

> `API.log("message")` 会写进服务器日志（暂时不在游戏内显示）。

## 6. 什么时候会执行

| 情况 | 结果 |
|---|---|
| 程序保存后 | 下一次 tick（≤1 秒）执行顶层代码一次，然后开始响应事件 |
| 正常运行时 | `tick` 事件约每秒一次 |
| 断电 / 断频道 | 暂停；恢复后继续，脚本里的变量不会丢 |
| 拔出指令内存 | 程序卸载，停止执行 |
| 修改程序 | 会话重建，脚本里的变量清零 |
| 事件所属 topic 有处理器 | 为该事件扣电；缓存和 AE 网格都不够时跳过该事件 |
| 安装能量卡 | 每张使单次事件耗电减半、内部能源缓存翻倍 |

控制器有一份独立的 AE 能源缓存（基础 10000 AE，每张能量卡翻倍）。每个有处理器 topic 的
事件基础耗电 400 AE（20 AE/游戏刻 × 20 刻），每张能量卡减半。先扣内部缓存，不足的部分由
AE 网格补；事件所属 topic 没有处理器时不耗电。

**重要**：程序不是"每秒从头跑一遍"。顶层代码只执行一次，周期逻辑必须写在 `API.on("tick", ...)` 里。
没写任何 `API.on` 的程序只会执行一次，然后一直等事件。

下一步看 [scripting.md](scripting.md)。
