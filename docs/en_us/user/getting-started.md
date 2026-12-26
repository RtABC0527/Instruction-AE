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
| An event arrives for a topic with a handler | Energy is paid for that event; if neither the cache nor the AE grid can cover it, the event stays queued and is retried next tick |
| Energy card installed | Halves the per-event cost and doubles the internal energy cache |

The controller has a separate AE energy cache (10000 AE base, doubled per energy card). Each
event for a handled topic costs 400 AE base (20 AE per game tick × 20 ticks), halved per energy
card. The cache is used first, then the AE grid covers the rest. A controller with no handler for
the event's topic does not consume power.

**Important**: the program is not re-run every second. The top level executes once; periodic work
must be inside `API.on("tick", ...)`. A program with no handlers runs once and then waits.

Next: [scripting.md](scripting.md).
