# Scripting API

## 1. Execution model

Two rules describe everything:

1. **The top level runs once**, when the session opens. Use it for setup and handler registration.
2. **After that only handlers run** — functions registered with `API.on` are called when a matching
   event arrives.

```js
let count = 0;                  // runs once, then persists

API.on("tick", () => {          // called for each tick event
  count++;                      // keeps growing, not reset per tick
});
```

The session is rebuilt (and variables are reset) when the **program is edited**, when the
**watchdog interrupts** it, or when the **chunk reloads**. Losing power or channel only pauses it.

## 2. Events

```js
API.on("tick", fn)                     // every tick event (about once per second)
API.on("tick", { interval: 5 }, fn)    // every 5th tick event (about every 5 seconds)
API.once("tick", fn)                   // fires once, then unregisters itself
API.off(handle)                        // unregister manually; handle is what on/once returned
```

- The only option is `interval`; an unknown key throws an error. It counts **events**, not game
  ticks. Omitting it or setting `0` fires on every event. `tick` arrives about once per second,
  so `5` means roughly 5 seconds.
- Handler signature is `(event) => void`; return values are ignored.
- The event object is `{ type, gameTime, sequence }`.

Only the `tick` topic exists today.

## 3. Finding blocks

```js
const blocks = API.world.getBlocksByLabel("src");   // ScriptBlock[]
const first  = blocks[0];
API.world.hasLabel("src");                          // boolean
const there  = API.world.getBlockByXYZ(10, 64, -3); // ScriptBlock or null
API.world.isLoaded(10, 64, -3);                     // boolean
API.world.getDimension();                           // "minecraft:overworld"
API.world.getTime();                                // 0..23999
API.world.getDays();
API.world.isRaining();
```

`ScriptBlock` provides `getX()` / `getY()` / `getZ()` / `getBlockID()` / `getBlockEntityType()` /
`getTags()` / `describe()`. It can be the source or the target of a transfer.

> `getBlocksByLabel` only returns loaded blocks. Use `hasLabel` to check whether the controller
> stores the label at all; when `hasLabel` is true but the array is empty, the label's blocks are
> all unloaded (or the label itself is empty).
> You can also check that the label was actually submitted (right clicking the controller reports the count).

## 4. Describing resources

```js
API.resource.item("minecraft:iron_ingot", 64)   // items
API.resource.fluid("minecraft:water", 1000)     // fluid, in mB
API.resource.energy(500)                        // FE
API.resource.resource("minecraft:iron_ingot", 64)   // infers the type
```

Or pass the resource as an object to `transfer` directly:

```js
API.IO.transfer(src, dst, { id: "minecraft:iron_ingot", amount: 64 });
API.IO.transfer(src, dst, { type: "fluid", id: "minecraft:water", amount: 1000 });
API.IO.transfer(src, dst, { type: "energy", amount: 500 });
```

- `id` is the full resource id (`minecraft:iron_ingot`); when you give `type`, it can be
  either that id or just the path (`iron_ingot`).
- Without `type` the id is looked up as an item unless it starts with `item:`, `fluid:` ...
- `count` is accepted as an alias for `amount`.

The amount must be greater than zero, otherwise it throws.

## 5. Transferring

```js
API.IO.transfer(src, dst, stack)                    // default config
API.IO.transfer(src, dst, stack, { batchMax: 8 })   // with config
API.IO.transfer([srcA, srcB], dst, stack)           // multiple sources
API.IO.transfer(src, [dstA, dstB], stack)           // multiple targets
```

### Configuration keys

| Key | Type | Meaning |
|---|---|---|
| `batchMax` | number | maximum amount per batch, unlimited by default |
| `insertSide` | string | target face: `up` / `down` / `north` / `south` / `east` / `west` |
| `extractSide` | string | source face |
| `insertSlots` | number array | target slot indexes to use |
| `extractSlots` | number array | source slot indexes to use |
| `strategy` | string | `AVERAGE` / `PRIORITY` / `RANDOM`, how to split across sources/targets |

- Keys are **case-insensitive** and ignore underscores (`batch_max` == `batchMax`).
- `null` or omitted means all defaults.
- **Unknown keys throw** and list the legal keys — a typo is never silently ignored.

### `TransferResult`

| Member | Meaning |
|---|---|
| `isSuccess()` / `isPartial()` / `isFailed()` / `isCancelled()` | the four states |
| `isOK()` | success or partial |
| `getTransferred()` | amount actually moved |
| `getLost()` | amount genuinely lost when an extract could not be put back |
| `getFailedAt()` | index of the failing move, `-1` when none |
| `getReason()` / `getReasonCode()` | human readable / structured reason |
| `getStack()` / `getConfig()` | the request and its config |

Transfer is fail-fast. Inside a single move it is "extract then insert"; if the insert fails it tries
to put the amount back into the source, and whatever cannot be put back is counted in `getLost()`.

## 6. Logging

```js
API.log("moving 64 iron");
```

Writes to the server log (not shown to players yet) and counts against the log-line budget.

## 7. ME stock and transfer

```js
API.ME.isConnected();                 // is the controller on an ME network
API.ME.getCount("minecraft:iron_ingot");
API.ME.has("minecraft:iron_ingot");

const me = API.ME.get();              // StoragePort, or null when disconnected
API.IO.transfer(src, me, API.resource.item("minecraft:iron_ingot", 64));
API.IO.transfer(me, dst, API.resource.fluid("minecraft:water", 1000));
```

`API.ME.get()` returns the ME network as a `StoragePort` usable as a source or target of
`API.IO.transfer`. It is `null` when the controller has no ME connection. AE storage supports
items and fluids; energy has no AE key and cannot be transferred through it.

## 8. Budget and limits

| Limit | Default |
|---|---|
| Time per dispatch | `10 + speed cards` ms |
| Operations per dispatch | `200 + 10 × speed cards` |
| Scheduler script budget per server tick | 40 ms shared by all controllers |
| Events per controller per tick | 8 |
| Energy per event on a handled topic | `400 AE × 0.5^energy cards` |
| Internal energy cache | `10000 AE × 2^energy cards` |
| Log lines | 1000 |
| Event queue | 256 per controller, oldest dropped when full |

- Over budget: aborts **this dispatch**, session and variables survive.
- Infinite loop: the watchdog interrupts at `budget + 200ms`, the **session is discarded** and rebuilt
  next tick (variables reset).
- Handler exception: logged, session survives, the next event continues.
- Once the shared per-tick budget is used, remaining events stay queued for the next tick; the
  starting controller rotates every pass. A single dispatch is still bounded by its own watchdog.
- If an event cannot pay its energy cost, it stays queued and is retried next tick.

## 9. Common errors

| Symptom | Cause |
|---|---|
| Program runs once and stops | No `API.on` registered, or handlers registered after setup |
| `unknown config key: xxx` | typo in the config; the message lists legal keys |
| `must be one of up/down/...` | wrong `insertSide` / `extractSide` |
| `Amount must >0` | zero or negative amount passed to `API.resource.*` |
| Handlers stop and variables reset | session rebuilt: program edited, or watchdog fired |
| `getBlocksByLabel` always empty | label not submitted, no blocks in it, or blocks unloaded |
| `port contract violated` / `getReasonCode() == "PORT_CONTRACT"` | a storage port reported a move outside the requested range; check the server log |
| `getReasonCode() == "UNKNOWN"` | a target insert threw after extraction; its inventory state is unknown, so no blind rollback was attempted |
