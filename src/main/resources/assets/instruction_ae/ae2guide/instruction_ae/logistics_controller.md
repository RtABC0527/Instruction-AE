---
navigation:
  parent: instruction_ae/instruction_ae-index.md
  title: Instruction Logistics Controller
  icon: instruction_ae:logistics_controller
  position: 1

item_ids:
  - instruction_ae:logistics_controller
---

# Instruction Logistics Controller

<Column alignItems="center" fullWidth={true}>
  <BlockImage id="instruction_ae:logistics_controller" scale="1.2" />
</Column>

<RecipeFor id="instruction_ae:logistics_controller" />

The Instruction Logistics Controller executes one JavaScript program and moves resources according
to that program. It stores the label table, the execution state and the machine's internal energy
cache; the program itself lives on the <ItemLink id="instruction_ae:memory" /> in its memory slot.

## Requirements

- A channel and AE energy from the connected ME network.
- A syntactically valid program on an Instruction Memory in the memory slot.
- Labels copied from an <ItemLink id="instruction_ae:memory_card" /> for any blocks the program
  should find.

If the controller has no channel, no energy, no memory or no valid program, nothing runs. Power or
channel loss only pauses execution; the session and its variables are kept.

## Interface

Right-click the block to open its management page. The page contains:

- One **Instruction Memory** slot. The controller only accepts memory items there.
- The usual upgrade slots.
- A button to switch to the JavaScript programming page. The button refuses to open the editor when
  the memory slot is empty.

The programming page edits the program stored on the memory item. Saving the program causes the
controller to validate it and rebuild its script session on the next tick.

## Labels

The controller stores a table that maps label names to block positions. Copy labels to it by
right-clicking the controller while holding a memory card. The copied data replaces the current
label table; a message reports how many labels and blocks were applied, and empty labels are
ignored.

Scripts use this table through `API.world.getBlocksByLabel` and `API.world.hasLabel`. The controller
does not watch the card for changes: edit the card, then copy the labels again.

The label table is part of the controller block entity. Breaking the block does not drop it as an
item; keep the memory card if you need to restore the labels.

## Upgrades

| Upgrade | Maximum | Effect per card |
| --- | --- | --- |
| Speed Card | 5 | Adds 1 ms and 10 operations to the per-event processing budget |
| Energy Card | 3 | Halves the energy cost per handled event and doubles the internal energy cache |

The processing time is `10 + speed cards` milliseconds and the operation budget is
`200 + 10 * speed cards`. Speed cards do not change the one-second tick period.

## Energy

The controller has an internal AE energy cache. Its base capacity is 10,000 AE. Each event for a
topic that has at least one handler costs 400 AE by default:

| Energy Cards | Cost per handled event | Internal cache |
| --- | --- | --- |
| 0 | 400 AE | 10,000 AE |
| 1 | 200 AE | 20,000 AE |
| 2 | 100 AE | 40,000 AE |
| 3 | 50 AE | 80,000 AE |

The cost formula is `400 * 0.5 ^ energy cards` and the cache capacity is
`10,000 * 2 ^ energy cards`. The controller first uses its internal cache and then draws the
remainder from the ME network. If neither can pay the full cost, the event is put back in the queue
and retried on a later tick.

Events for topics without a handler do not consume energy. A program with no handlers runs its
top-level code once and then waits; its tick heartbeats are not charged as handled events.

## Script limits

| Limit | Value |
| --- | --- |
| Processing time per event | 10 ms + 1 ms per Speed Card |
| Operations per event | 200 + 10 per Speed Card |
| Shared script time per server tick | 40 ms across all controllers |
| Events handled per controller per tick | 8 |
| Log lines per event | 1,000 |
| Event queue per controller | 256 events; the oldest event is dropped when full |

When the time or operation budget runs out, the current dispatch stops and the session is kept. A
script that blocks in a tight loop is interrupted by the watchdog and its session is rebuilt on the
next tick. Handlers that throw are logged; the session remains usable.

## Breaking and reloading

Breaking the controller drops its memory item and installed upgrades. The program text stays on the
memory item, but the controller's labels and running session are lost.

When the chunk is unloaded and loaded again, the controller creates a new session and evaluates the
program again. Script variables are reset at that point, just as they are when the program is
edited.

## See also

- [Getting Started](getting_started.md)
- [Instruction Memory](memory.md)
- [Instruction Memory Card](memory_card.md)
- [JavaScript Programming](javascript_programming.md)
