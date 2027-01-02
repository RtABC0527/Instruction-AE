---
navigation:
  parent: instruction_ae/instruction_ae-index.md
  title: Instruction Memory Card
  icon: instruction_ae:memory_card
  position: 3

item_ids:
  - instruction_ae:memory_card
---

# Instruction Memory Card

<ItemImage id="instruction_ae:memory_card" />

<RecipesFor id="instruction_ae:memory_card" />

An Instruction Memory Card is the label carrier. It stores named lists of block positions. Scripts
never read the card directly; you copy its labels to a controller first.

## Label manager

Use the card while not targeting a block to open the label manager. The manager uses the hand that
opened it, so a card in the off-hand works the same way as a card in the main hand.

The label manager lets you:

- Type a name into the search field. **Add** (or Enter while the field is focused) creates that
  label and selects it.
- Click a label name to select it.
- **Remove** deletes a label.
- **Navigate** starts guidance particles toward the label's blocks. Reopen the manager and click
  **Cancel navigation** to stop.
- Use **Prev Page** and **Next Page** when there are more labels than fit on one screen.

The field is also a search filter for existing labels.

## Assigning blocks

After selecting a label, right-click a block with the card to add it to the selected label.
Right-click the same block again to remove it. A message confirms each toggle.

Right-clicking a **controller** with the card copies all usable labels from the card to that
controller. The copy replaces the controller's existing label table, and a message reports how many
labels and blocks were applied. A label with no blocks is ignored when copying.

Labels are not synchronized automatically: after editing the card, copy the labels to the
controller again.

## Limits

| Limit | Value |
| --- | --- |
| Label name length | 32 characters |
| Labels per card | 64 |
| Blocks per label | 4,096 |
| Total block positions per card | 16,384 |

Trying to exceed a limit shows a warning and leaves the card unchanged.

## Navigation and highlights

Navigation uses the labels on the card and works with either hand. It draws guidance particles
toward the target blocks, and blocks from the held card's labels can also be highlighted in the
world. Both are client-side aids; they do not change the controller's label table or move any
resources.

## Resetting a card

A memory card can be combined with itself in a shapeless crafting recipe to produce a fresh card
with no labels.

## See also

- [Getting Started](getting_started.md)
- [Instruction Logistics Controller](logistics_controller.md)
- [JavaScript Programming](javascript_programming.md)
