# Player Documentation

Instruction Applied Energistics plugs **JavaScript** into AE2: power the controller, give it a
channel, insert a program, and it moves things according to your rules.

| Document | Contents |
|---|---|
| [getting-started.md](getting-started.md) | From placing the block to running your first program |
| [scripting.md](scripting.md) | Script API: events, blocks, transfer, ME |

## Items/Blocks

| Item | Purpose |
|---|---|
| **Instruction Logistics Controller** (block) | The executor. Needs power and a channel, holds the memory |
| **Instruction Memory** | Program carrier. The program lives here; pull it out and the program stops |
| **Instruction Memory Card** | Label carrier. Used to name blocks (`src`, `dst`, ...) |

The program only ever lives on the **memory**; labels only ever live on the **card**.
