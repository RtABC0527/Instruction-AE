---
navigation:
  title: Instruction AE Introduction
  position: 80
---

# Instruction Applied Energistics

Instruction Applied Energistics (IAE) adds a programmable controller to Applied Energistics 2.
Power it, give it a channel, insert a program and it moves resources for you according to the
JavaScript rules you write.

<Row>
  <ItemImage id="instruction_ae:logistics_controller" scale="1.2" />
  <ItemImage id="instruction_ae:memory" scale="1.2" />
  <ItemImage id="instruction_ae:memory_card" scale="1.2" />
</Row>

## The three pieces

- <ItemLink id="instruction_ae:logistics_controller" /> is the block that executes the program.
  It stores the label table and the execution state, and it needs a channel and AE energy to run.
- <ItemLink id="instruction_ae:memory" /> holds the program text and its language. The controller
  has no program without a memory item in its slot.
- <ItemLink id="instruction_ae:memory_card" /> names blocks. Scripts find blocks by label, and the
  labels are copied from the card to the controller by right-clicking the controller with the card.

## How it works

1. Write a JavaScript program on an Instruction Memory.
2. Put that memory into the controller and give the controller power and a channel.
3. Label the blocks you want the program to use, then copy those labels to the controller.
4. The program runs its top-level code once when its session opens. After that it only reacts to
   events registered with `API.on`.

```js
API.on("tick", () => {
  const src = API.world.getBlocksByLabel("src")[0];
  const dst = API.world.getBlocksByLabel("dst")[0];
  if (!src || !dst) return;

  API.IO.transfer(src, dst, API.resource.item("minecraft:iron_ingot", 64));
});
```

## Important rules

- The program is stored on the memory item, not in the controller. Removing the memory stops the
  program; the item keeps the program text.
- Labels are stored on the memory card and copied to the controller. Changing the card does not
  update a controller until you copy the labels again.
- The controller only executes on the server. Power or channel loss pauses execution and keeps
  script variables; editing the program, a watchdog interrupt or a chunk reload rebuilds the
  session and resets them.
- Repeating logic belongs inside a handler. Top-level code is not rerun every tick.

## Start here

Read [Getting Started](getting_started.md) for a step-by-step walkthrough, or open a page below.

<SubPages />
