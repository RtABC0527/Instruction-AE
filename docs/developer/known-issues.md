# Known Issues

Ordered by impact. Check this list before touching related code.

| # | Location | Problem |
|---|---|---|
| 1 | `API` | **No `API.log`.** Under the event model a script cannot print anything; debugging relies on observing transfers and on exceptions in the server log |
| 2 | `WorldAPI.getBlocksByLabel` | "label missing", "label is empty" and "blocks not loaded" all return an empty array; scripts cannot tell them apart |
| 3 | `MEAPI` | ME cannot be a transfer endpoint: `ScriptMEStorage` implements `StoragePort` but is not exposed to scripts |
| 4 | `ProgramTextPacket` | Missing `packet.lang == null` check; an unknown language id causes an NPE |
| 5 | `MemoryCardScreen` | Search uses `contains`, paging uses `startsWith`, page counts disagree; only the main hand is considered; `ClearLabelPacket` clears `labelNow` unconditionally, unlike the server |
| 6 | Event sources | Only `tick` exists; `grid:state` / `memory:changed` / `labels:applied` are not wired yet |
| 7 | `JavaScriptSession` | Handler exceptions are only logged; players see nothing. A watchdog interrupt silently loses state |
| 8 | `LogisticsControllerBlockEntity` | Calls `setChanged()` on every run, marking the chunk dirty once per second |
| 9 | `ProgramEventLoop` | Empty shell; useless since the event model landed, can be deleted |
| 10 | `build.gradle` | `guideme` / `glodium` / `super-factory-manager` are unused but still mandatory; `ae2guide` resources are not registered |
| 11 | `ProgramRuntime` | Assumes it is only called from the server thread and asserts nothing; another thread touching it kills Graal |
| 12 | `src/generated/resources` | Committed datagen output; after an id change it must be regenerated with `./gradlew runData` |

There are **no automated tests**; after any change run the checklist in
[extending.md](extending.md) section 5.

---

# 已知问题（中文）

按影响排序，改代码前先看一眼有没有踩到。

| # | 位置 | 问题 |
|---|---|---|
| 1 | `API` | **没有 `API.log`**。事件模型下脚本无法输出任何东西，只能靠搬运效果和服务器日志里的异常判断 |
| 2 | `WorldAPI.getBlocksByLabel` | 「标签不存在」「标签是空的」「方块未加载」三种情况都返回空数组，脚本无法区分 |
| 3 | `MEAPI` | ME 不能当端口用：`ScriptMEStorage` 实现了 `StoragePort` 却没暴露给脚本 |
| 4 | `ProgramTextPacket` | 缺少 `packet.lang == null` 判断，未知语言 id 会 NPE |
| 5 | `MemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品；`ClearLabelPacket` 无条件清空 `labelNow`，与服务端不一致 |
| 6 | 事件源 | 只有 `tick` 一个 topic；`grid:state` / `memory:changed` / `labels:applied` 都还没接 |
| 7 | `JavaScriptSession` | 处理器异常只写日志，玩家看不到；被看门狗打断后状态静默丢失 |
| 8 | `LogisticsControllerBlockEntity` | 每次执行都 `setChanged()`，每秒把区块标脏一次 |
| 9 | `ProgramEventLoop` | 空壳类，事件模型落地后已无用途，可以删 |
| 10 | `build.gradle` | `guideme` / `glodium` / `super-factory-manager` 实际未使用却仍是强制依赖；`ae2guide` 资源未注册 |
| 11 | `ProgramRuntime` | 假定只在服务端线程被调用，没有任何断言；被别的线程碰到会直接崩 Graal |
| 12 | `src/generated/resources` | 由 datagen 生成并提交进仓库，改 id 后必须重跑 `./gradlew runData` |

没有列在这里但值得记住的：**没有自动化测试**，改动后按 [extending.md](extending.md) 第 5 节手测。
