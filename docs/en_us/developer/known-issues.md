# Known Issues

Ordered by impact. Check this list before touching related code.

| # | Location | Problem |
|---|---|---|
| 1 | `API.log` | Output only goes to the server log; players cannot see it in-game (code has a TODO). It does count against the log-line budget |
| 2 | `WorldAPI.getBlocksByLabel` | Only loaded blocks are returned; `WorldAPI.hasLabel` distinguishes a missing label, but "label is empty" and "all blocks unloaded" still both return an empty array |
| 3 | `MemoryCardScreen` | Only the main hand is considered; using the card from the off-hand still edits the main-hand card |
| 4 | Event sources | Only `tick` exists; `grid:state` / `memory:changed` / `labels:applied` are not wired yet |
| 5 | `JavaScriptSession` | Handler exceptions are only logged; players see nothing. A watchdog interrupt silently loses state |
| 6 | `src/main/resources/.../ae2guide` | The guide resources exist but are never registered |
| 7 | `ProgramRuntime` | Assumes it is only called from the server thread and asserts nothing; another thread touching it kills Graal |
| 8 | `EventQueue` | When full it always drops the oldest event; one-shot/non-tick events can be lost (tick is coalesced before queueing) |

There are **no automated tests**; after any change run the checklist in
[extending.md](extending.md) section 5.
