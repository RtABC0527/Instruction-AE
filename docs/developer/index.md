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

---

# 开发者文档（中文）

面向改这个模组的人。玩家文档在 [`../user/`](../user/index.md)。

| 文档 | 内容 |
|---|---|
| [architecture.md](architecture.md) | 总体结构、从放方块到执行脚本的完整链路、每个类的职责 |
| [extending.md](extending.md) | 新增事件 topic / 资源类型 / 脚本 API / 配置项的步骤 |
| [known-issues.md](known-issues.md) | 已知问题，按影响排序 |

## 底层逻辑

1. **执行是事件驱动的，程序只跑一次。** 程序在会话打开时执行一次，之后只有 `API.on` 注册的处理器响应事件。没有"每 tick 重跑整段"的路径。
2. **一个控制器 = 一个 `ProgramSession`。** 会话在程序文本改变、被看门狗打断、区块重新加载时重建。
3. **只在服务端线程跑。** 调度、脚本、传输全部单线程，没有锁；从别的线程碰 Graal 会直接崩。
