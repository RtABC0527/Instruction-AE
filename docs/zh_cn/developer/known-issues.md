# 已知问题

按影响排序，改代码前先看一眼有没有踩到。

| # | 位置 | 问题 |
|---|---|---|
| 1 | `API.log` | 输出只写服务器日志，玩家在游戏里看不到（代码里有 TODO）。会正常计入日志行数预算 |
| 2 | `WorldAPI.getBlocksByLabel` | 「标签不存在」「标签是空的」「方块未加载」三种情况都返回空数组，脚本无法区分 |
| 3 | `MemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品 |
| 4 | 事件源 | 只有 `tick` 一个 topic；`grid:state` / `memory:changed` / `labels:applied` 都还没接 |
| 5 | `JavaScriptSession` | 处理器异常只写日志，玩家看不到；被看门狗打断后状态静默丢失 |
| 6 | `src/main/resources/.../ae2guide` | 引导资源存在，但从未注册 |
| 7 | `ProgramRuntime` | 假定只在服务端线程被调用，没有任何断言；被别的线程碰到会直接崩 Graal |
| 8 | `EventQueue` | 满了总是丢最旧事件；一次性/非 tick 事件可能丢失（tick 在入队前已合并） |

没有列在这里但值得记住的：**没有自动化测试**，改动后按 [extending.md](extending.md) 第 5 节手测。
