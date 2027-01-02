---
navigation:
  parent: instruction_ae/instruction_ae-index.md
  title: Getting Started
  position: 0
---

# Getting Started

This page walks from the first crafted item to a running program. Recipes for the controller and
memory items are on their own pages.

## What you need

- <ItemLink id="instruction_ae:logistics_controller" /> — the executing block.
- <ItemLink id="instruction_ae:memory" /> — the program carrier.
- <ItemLink id="instruction_ae:memory_card" /> — the label carrier.
- An ME network that supplies a channel and energy to the controller.

## 1. Place the controller

Place the **Instruction Logistics Controller** so that it connects to your ME network. It must
have a channel and AE energy. Without either, the program is paused and emits no events.

Right-click the controller to open its interface. The single memory slot is where the
Instruction Memory goes.

## 2. Label your blocks

Labels are how a script finds blocks. They are stored on the memory card and copied to the
controller.

1. Hold the **Instruction Memory Card** and use it while not targeting a block to open the label
   manager. The manager uses the hand you opened it with, so the off-hand works too.
2. Type a name such as `src` into the search field and press **Add** (or press Enter). The label
   becomes the selected label.
3. Right-click a block with the card to add it to the selected label. Right-click the same block
   again to remove it.
4. Right-click the **controller** with the card to copy all usable labels to it. A message reports
   how many labels and blocks were copied. This replaces the controller's current labels.

A block added to the card is not visible to scripts until the labels are copied to the controller.
The label manager can also start navigation particles toward a label's blocks.

## 3. Put in a program

1. Place an **Instruction Memory** into the controller's memory slot.
2. Open the controller interface and click **Switch to JavaScript programming page**. If the slot
   is empty, the interface reports that the memory is missing.
3. Enter your JavaScript code and click **Save & Quit**. The program is stored on the memory item,
   and the controller validates it before it can run.

Only one language is available at the moment: JavaScript. The memory stores both the program text
and the language id.

## 4. Your first program

This program moves 64 iron ingots from the first block labeled `src` to the first block labeled
`dst` about once per second:

```js
API.on("tick", () => {
  if (!API.world.hasLabel("src") || !API.world.hasLabel("dst")) return;

  const src = API.world.getBlocksByLabel("src")[0];
  const dst = API.world.getBlocksByLabel("dst")[0];
  if (!src || !dst) return;

  API.IO.transfer(src, dst, API.resource.item("minecraft:iron_ingot", 64));
});
```

## 5. What to expect

| Situation | Result |
| --- | --- |
| Program is saved | The session is rebuilt and the top-level code runs once at the next tick (at most about one second) |
| Program is running | `API.on("tick", ...)` handlers run on roughly one tick event per second |
| Power or channel is lost | Execution pauses; script variables are kept |
| Memory is removed | The program is unloaded and its session is closed |
| Program is edited and saved | The session is rebuilt and script variables reset |
| The controller's chunk reloads | The session is rebuilt and script variables reset |
| A script exceeds its watchdog | The session is invalidated and rebuilt on the next tick; script variables reset |

The program is **not** rerun from the top every second. A program that registers no handlers runs
its top-level code once and then waits for events.

Syntax and runtime errors are written to the server log. If a program appears to do nothing, check
the log for the program at that controller position.

## Next steps

- [JavaScript Programming](javascript_programming.md) — events, resources, transfers, ME and limits.
- [Instruction Logistics Controller](logistics_controller.md) — upgrades, energy and budgets.
- [Instruction Memory Card](memory_card.md) — label limits and navigation.
