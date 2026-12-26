# Known Issues

Ordered by impact. Check this list before touching related code.

| # | Location | Problem |
|---|---|---|
| 1 | `API.log` | Output only goes to the server log; players cannot see it in-game (code has a TODO). It does count against the log-line budget |
| 2 | `WorldAPI.getBlocksByLabel` | "label missing", "label is empty" and "blocks not loaded" all return an empty array; scripts cannot tell them apart |
| 3 | `MEAPI` | ME cannot be a transfer endpoint: `ScriptMEStorage` implements `StoragePort` but is not exposed to scripts |
| 4 | `MemoryCardScreen` | Search uses `contains`, paging uses `startsWith`, page counts disagree; only the main hand is considered |
| 5 | Event sources | Only `tick` exists; `grid:state` / `memory:changed` / `labels:applied` are not wired yet |
| 6 | `JavaScriptSession` | Handler exceptions are only logged; players see nothing. A watchdog interrupt silently loses state |
| 7 | `src/main/resources/.../ae2guide` | The guide resources exist but are never registered |
| 8 | `ProgramRuntime` | Assumes it is only called from the server thread and asserts nothing; another thread touching it kills Graal |
| 9 | `EventQueue` | When full it always drops the oldest event; one-shot/non-tick events can be lost (tick is coalesced before queueing) |

There are **no automated tests**; after any change run the checklist in
[extending.md](extending.md) section 5.
