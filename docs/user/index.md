# Player Documentation

Instruction Applied Energistics plugs **JavaScript** into AE2: power the controller, give it a
channel, insert a program, and it moves things according to your rules.

| Document | Contents |
|---|---|
| [getting-started.md](getting-started.md) | From placing the block to running your first program |
| [scripting.md](scripting.md) | Script API: events, blocks, transfer, ME |

## Do not mix these three up

| Item | Purpose |
|---|---|
| **Instruction Logistics Controller** (block) | The executor. Needs power and a channel, holds the memory |
| **Instruction Memory** | Program carrier. The program lives here; pull it out and the program stops |
| **Instruction Memory Card** | Label carrier. Used to name blocks (`src`, `dst`, ...) |

The program only ever lives on the **memory**; labels only ever live on the **card**.

---

# 玩家文档（中文）

Instruction Applied Energistics（指令能源学）把 **JavaScript** 接进了 AE2：
给控制器通电、接上频道，插入一段程序，它就能按你的规则搬东西。

| 文档 | 内容 |
|---|---|
| [getting-started.md](getting-started.md) | 从放下方块到跑起第一个程序 |
| [scripting.md](scripting.md) | 脚本 API：事件、方块、搬运、ME |

## 三样东西别搞混

| 物品 | 作用 |
|---|---|
| **指令物流控制器**（方块） | 执行者。通电、接频道、插内存 |
| **指令内存** | 程序载体。程序写在这里面，拔掉就停 |
| **指令内存卡** | 标签载体。用来给方块起名字（`src`、`dst` 之类） |

程序只存在**指令内存**上，标签只存在**指令内存卡**上。
