---
navigation:
  parent: instruction_ae/instruction_ae-index.md
  title: JavaScript Programming
  icon: instruction_ae:memory
  position: 4
---

# JavaScript Programming

A controller runs one JavaScript program. The program is evaluated once when the session opens;
after that it responds to events.

## Execution model

The top level runs only once, when the controller opens the session. Use it to set up state and
register event handlers:

```js
let count = 0;              // runs once and then persists

API.on("tick", () => {
  count++;
});
```

Do not put repeating work at the top level. A program that registers no handlers runs its top-level
code once and then waits for events.

The session is rebuilt, and script variables are lost, when:

- the program is edited and saved,
- the watchdog interrupts a runaway script,
- the containing chunk is reloaded.

Losing power or the controller's channel only pauses execution; variables are kept.

## Events

```js
API.on("tick", fn)                     // every tick event, about once per second
API.on("tick", { interval: 5 }, fn)    // every 5th tick event, about every 5 seconds
API.once("tick", fn)                   // runs once and unregisters itself
API.off(handle)                        // unregister a handler returned by on/once
```

- The only option is `interval`; an unknown key throws an error. It counts **events**, not game
  ticks. For `tick`, interval `5` is roughly five seconds. Omitting `interval` or setting it to
  `0` fires on every event.
- Handler signature is `(event) => void`; the return value is ignored.
- `event` contains `{ type, gameTime, sequence }`.
- `tick` is the only topic available in this version.
- A handler that throws is logged to the server log; the session remains usable. The watchdog
  interrupts scripts that do not return in time and invalidates the session.

The top-level code can register any number of handlers. `API.on` must be available when the
program runs, so register permanent handlers at the top level.

## Finding blocks

```js
API.world.hasLabel("src");                          // true if the controller stores the label
API.world.getBlocksByLabel("src");                  // loaded ScriptBlock[]
API.world.getBlockByXYZ(10, 64, -3);                // ScriptBlock or null if not loaded
API.world.isLoaded(10, 64, -3);                     // boolean
API.world.getDimension();                           // "minecraft:overworld"
API.world.getTime();                                // 0..23999
API.world.getDays();                                // full day count
API.world.isRaining();                              // boolean
```

`getBlocksByLabel` only returns blocks whose chunks are loaded. `hasLabel` reports whether the
controller stores the label at all, even if its blocks are not loaded. If `hasLabel` is true but
`getBlocksByLabel` returns an empty array, the blocks are unloaded or the label is empty.

A `ScriptBlock` provides `getX()`, `getY()`, `getZ()`, `getBlockID()`, `getBlockEntityType()`,
`getTags()` and `describe()`. A block can be the source or target of a transfer.

Labels must first be copied from a <ItemLink id="instruction_ae:memory_card" /> to the controller.
Changing the card does not update the controller until you copy the labels again.

## Describing resources

```js
API.resource.item("minecraft:iron_ingot", 64);    // items
API.resource.fluid("minecraft:water", 1000);      // fluid, in mB
API.resource.energy(500);                         // FE
API.resource.resource("minecraft:iron_ingot", 64); // full resource id
```

The amount must be greater than zero. A transfer also accepts a plain object:

```js
API.IO.transfer(src, dst, { id: "minecraft:iron_ingot", amount: 64 });
API.IO.transfer(src, dst, { type: "fluid", id: "minecraft:water", amount: 1000 });
API.IO.transfer(src, dst, { type: "energy", amount: 500 });
```

In the object form, `id` is a full resource id. If `type` is given, `id` may be a path such as
`iron_ingot`. If `type` is omitted, the prefix `item:` or `fluid:` selects the type; otherwise the
resource is treated as an item. `count` is an alias for `amount`.

## Moving resources

```js
API.IO.transfer(src, dst, stack);
API.IO.transfer(src, dst, stack, { batchMax: 8 });
API.IO.transfer([srcA, srcB], dst, stack);
API.IO.transfer(src, [dstA, dstB], stack);
```

- More than one source or target may be passed as a JavaScript array.
- When both sides have multiple endpoints, `strategy` decides how the requested amount is split.
- Transfer stops at the first move that fails. Resources already extracted but not inserted are
  returned to the source; any amount that cannot be returned is reported as lost.

### Transfer configuration

| Key | Type | Meaning |
| --- | --- | --- |
| `batchMax` | number | Maximum amount in one move; default is unlimited |
| `insertSide` | string | Target face: `up`, `down`, `north`, `south`, `east`, `west` |
| `extractSide` | string | Source face |
| `insertSlots` | number array | Target slots to use, when the endpoint supports slot filters |
| `extractSlots` | number array | Source slots to use |
| `strategy` | string | `AVERAGE`, `PRIORITY` or `RANDOM` |

`AVERAGE` spreads the request evenly. `PRIORITY` fills the first endpoints as much as possible.
`RANDOM` shuffles endpoint order. Key names are case-insensitive and underscores are ignored.
Passing `null` or omitting the configuration uses defaults. An unknown key throws an error listing
the valid keys.

Fluid and energy endpoints cannot target individual tanks or slots, so their slot lists are
ignored.

### Transfer result

```js
const result = API.IO.transfer(src, dst, stack);
if (!result.isOK()) {
  API.log(result.getReasonCode() + ": " + result.getReason());
}
```

| Method | Meaning |
| --- | --- |
| `isSuccess()`, `isPartial()`, `isFailed()`, `isCancelled()` | Coarse outcome |
| `isOK()` | True for success or partial success |
| `getTransferred()` | Amount actually moved |
| `getLost()` | Amount extracted but not inserted and not returned to the source |
| `getFailedAt()` | Index of the failed move, or `-1` |
| `getReason()` | Human-readable reason |
| `getReasonCode()` | Structured reason such as `SRC_EMPTY`, `DST_REJECTED`, `ROLLBACK`, `BUDGET`, `PORT_CONTRACT` or `UNKNOWN` |
| `getStack()`, `getConfig()` | The resource and configuration of this request |

## ME storage

```js
API.ME.isConnected();                 // whether the controller is on an ME network
API.ME.getCount("minecraft:iron_ingot");
API.ME.has("minecraft:iron_ingot");

const me = API.ME.get();              // StoragePort, or null when not connected
API.IO.transfer(src, me, API.resource.item("minecraft:iron_ingot", 64));
API.IO.transfer(me, dst, API.resource.fluid("minecraft:water", 1000));
```

The returned ME storage can be used as either endpoint of a transfer. AE storage supports items
and fluids. Energy has no AE key, so it cannot be moved through the ME network.

`API.ME.get()` returns `null` when the controller is not connected to an ME network.

## Limits

| Limit | Default / maximum |
| --- | --- |
| Processing time per event | 10 ms + 1 ms per Speed Card (up to 5 cards) |
| Operations per event | 200 + 10 per Speed Card |
| Shared script time per server tick | 40 ms across all controllers |
| Events handled per controller per tick | 8 |
| Event power cost | 400 AE, halved per Energy Card (up to 3 cards) |
| Internal energy cache | 10,000 AE, doubled per Energy Card |
| Log lines per event | 1,000 |
| Event queue per controller | 256 events; oldest dropped when full |

When the processing-time or operation budget runs out, the current dispatch stops and the session
is kept. An event whose energy cost cannot be paid stays in the queue and is retried on a later
tick. See [Instruction Logistics Controller](logistics_controller.md) for the full power and
upgrade tables.

## Logging

`API.log(message)` writes to the server log and counts against the log-line budget. It is not
shown in the controller's interface in this version.

## Common problems

| Symptom | Likely cause |
| --- | --- |
| Program runs once and then does nothing | No `API.on` handler was registered |
| Program does nothing after saving | No channel or power, no valid program, or a syntax error in the server log |
| `unknown config key: ...` | A transfer configuration key is misspelled |
| `Amount must > 0` | A resource was created with a non-positive amount |
| Handlers stop and variables reset | The session was rebuilt after editing, a watchdog interrupt, or a chunk reload |
| `getBlocksByLabel` is empty | Labels were not copied to the controller, the label is empty, or the blocks are unloaded |
| `getReasonCode()` is `PORT_CONTRACT` | A storage endpoint returned a value outside its contract; see the server log |
| `getReasonCode()` is `UNKNOWN` | Target insertion threw after extraction, so the target state is unknown and no rollback was attempted |
