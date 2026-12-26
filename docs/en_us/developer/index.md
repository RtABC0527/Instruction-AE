# Developer Documentation

For people changing the mod. Player documentation lives in [`../user/`](../user/index.md).

| Document | Contents |
|---|---|
| [architecture.md](architecture.md) | Overall structure, the full path from placing the block to running a script, what each class does |
| [extending.md](extending.md) | How to add an event topic / resource type / script API / config key |
| [known-issues.md](known-issues.md) | Known problems, ordered by impact |

## The underlying model

1. **Execution is event driven and the program runs once.** The top level is evaluated when the
   session opens; after that only handlers registered with `API.on` respond to events. There is no
   "re-run the whole program every tick" path.
2. **One controller = one `ProgramSession`.** The session is rebuilt when the program text changes,
   when the watchdog interrupts it, or when the chunk reloads.
3. **Server thread only.** Scheduling, scripting and transfers are single threaded with no locks.
   Touching Graal from another thread crashes immediately.
