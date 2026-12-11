# 已知问题

按影响排序，改代码前先看一眼有没有踩到。

| # | 位置 | 问题 |
|---|---|---|
| 1 | `API` | **没有 `API.log`**。事件模型下脚本无法输出任何东西，只能靠搬运效果和服务器日志里的异常判断，调试成本最高 |
| 2 | `WorldAPI.getBlocksByLabel` | 「标签不存在」「标签是空的」「方块未加载」三种情况都返回空数组，脚本无法区分 |
| 3 | `MEAPI` | ME 不能当端口用：`ScriptMEStorage` 实现了 `StoragePort` 却没暴露给脚本，ME 物流写不了 |
| 4 | `ProgramTextPacket` | 缺少 `packet.lang == null` 判断，未知语言 id 会 NPE |
| 5 | `MemoryCardScreen` | 搜索用 `contains`、翻页用 `startsWith`，页数对不上；只认主手物品；`ClearLabelPacket` 无条件清空 `labelNow`，与服务端不一致 |
| 6 | 事件源 | 只有 `tick` 一个 topic；`grid:state` / `memory:changed` / `labels:applied` 都还没接 |
| 7 | `JavaScriptSession` | 处理器异常只写日志，玩家看不到；被看门狗打断后状态静默丢失 |
| 8 | `LogisticsControllerBlockEntity` | 每次执行都 `setChanged()`，每秒把区块标脏一次 |
| 9 | `ProgramEventLoop` | 空壳类，事件模型落地后已无用途，可以删 |
| 10 | `build.gradle` | `guideme` / `glodium` / `super-factory-manager` 实际未使用却仍是强制依赖；`ae2guide` 资源未注册 |
| 11 | `ProgramRuntime` | 假定只在服务端线程被调用，没有任何断言；被别的线程碰到会直接崩 Graal |
| 12 | `src/generated/resources` | 由 datagen 生成并提交进仓库，改 id 后必须重跑 `./gradlew runData`，否则方块状态、模型、配方全是旧 id |

没有列在这里但值得记住的：**没有自动化测试**，改动后只能按 [extending.md](extending.md) 第 5 节手测。
