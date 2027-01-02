---
navigation:
  parent: instruction_ae/instruction_ae-index.md
  title: Instruction Memory
  icon: instruction_ae:memory
  position: 2

item_ids:
  - instruction_ae:memory
---

# Instruction Memory

<ItemImage id="instruction_ae:memory" />

<RecipesFor id="instruction_ae:memory" />

An Instruction Memory is the program carrier. It stores the program text and the language id, and
it is the only place the controller reads the program from.

## Usage

Place an Instruction Memory into the controller's single memory slot. The controller then reads the
program from the item and validates it. Removing the memory unloads the program, stops execution and
closes the script session; the item keeps its text and can be inserted again.

The controller interface has a **Switch to JavaScript programming page** button. The editor opens a
text area and saves the program back to the memory item. If the memory slot is empty, the button
reports that the memory is missing instead of opening the editor.

The program must be shorter than 32,767 characters. The editor shows a warning and refuses to save
longer text.

## Resetting a memory

A memory can be combined with itself in a shapeless crafting recipe. The result is a fresh memory
with its program text and language cleared.

## Program vs. labels

An Instruction Memory stores only the program and language. Labels live on the
<ItemLink id="instruction_ae:memory_card" /> and are copied to the controller separately; the
memory card does not read or store programs.

The controller does not save the program in its own block entity. If you break the controller, the
memory item drops and keeps its program; the running session and label table are not part of the
item.

## See also

- [Getting Started](getting_started.md)
- [JavaScript Programming](javascript_programming.md)
- [Instruction Logistics Controller](logistics_controller.md)
