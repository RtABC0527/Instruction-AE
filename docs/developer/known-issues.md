# Known Issues

Ordered by impact. Check this list before touching related code.

| # | Location | Problem |
|---|---|---|
| 1 | `API.log` | Output only goes to the server log; players cannot see it in-game (code has a TODO). It does count against the log-line budget |
| 2 | `WorldAPI.getBlocksByLabel` | "label missing", "label is empty" and "blocks not loaded" all return an empty array; scripts cannot tell them apart |
| 3 | `MEAPI` | ME cannot be a transfer endpoint: `ScriptMEStorage` implements `StoragePort` but is not exposed to scripts |
| 4 | `ProgramTextPacket` | Missing `packet.lang == null` check; an unknown language id causes an NPE |
| 5 | `MemoryCardScreen` | Search uses `contains`, paging uses `startsWith`, page counts disagree; only the main hand is considered; `ClearLabelPacket` clears `labelNow` unconditionally, unlike the server |
| 6 | Event sources | Only `tick` exists; `grid:state` / `memory:changed` / `labels:applied` are not wired yet |
| 7 | `JavaScriptSession` | Handler exceptions are only logged; players see nothing. A watchdog interrupt silently loses state |
| 8 | `src/main/resources/.../ae2guide` | The guide resources exist but are never registered |
| 9 | `ProgramRuntime` | Assumes it is only called from the server thread and asserts nothing; another thread touching it kills Graal |
| 10 | `ProgramScheduler` | No cross-controller per-tick budget or fairness: per-runtime budgets can add up, and `drain()` handles the whole queue at once |

There are **no automated tests**; after any change run the checklist in
[extending.md](extending.md) section 5.

---

# 已知问题（中文）

按影响排序，改代码前先看一眼有没有踩到。

| # | 位置 | 问题 |
|---|---|---|
| 1 | `API.log` | 输出只写服务器日志，玩家在游戏里看不到（代码里有 TODO）。会正常计入日志行数预算 |
| 2 | `WorldAPI.getBlocksByLabel` | 「标签不存在」「标签是空的」「方块未加载」三种情况都返回空数组，脚本无法区分 |
| 3 | `MEAPI` | ME 不能当端口用：`ScriptMEStorage` 实现了 `StoragePort` 却没暴露给脚本 |
| 4 | `ProgramTextPacket` | 缺少 `packet.lang == null` 判断，未知语言 id 会 NPE |
| 5 | `MemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品；`ClearLabelPacket` 无条件清空 `labelNow`，与服务端不一致 |
| 6 | 事件源 | 只有 `tick` 一个 topic；`grid:state` / `memory:changed` / `labels:applied` 都还没接 |
| 7 | `JavaScriptSession` | 处理器异常只写日志，玩家看不到；被看门狗打断后状态静默丢失 |
| 8 | `src/main/resources/.../ae2guide` | 引导资源存在，但从未注册 |
| 9 | `ProgramRuntime` | 假定只在服务端线程被调用，没有任何断言；被别的线程碰到会直接崩 Graal |
| 10 | `ProgramScheduler` | 没有跨控制器的单 tick 总预算和公平调度：各 runtime 预算会叠加，且 `drain()` 一次处理完整队列 |

没有列在这里但值得记住的：**没有自动化测试**，改动后按 [extending.md](extending.md) 第 5 节手测。
