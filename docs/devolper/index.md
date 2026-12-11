# 开发者文档

面向改这个模组的人。玩家文档在 [`../user/`](../user/index.md)。

| 文档 | 内容 |
|---|---|
| [architecture.md](architecture.md) | 总体结构、从放方块到执行脚本的完整链路、每个类的职责 |
| [extending.md](extending.md) | 新增事件 topic / 资源类型 / 脚本 API / 配置项的步骤 |
| [known-issues.md](known-issues.md) | 已知问题，按影响排序 |

## 先看这三件事

1. **执行是事件驱动的，程序只跑一次。** 程序在会话打开时执行一次，之后只有 `API.on` 注册的处理器响应事件。没有"每 tick 重跑整段"的路径。
2. **一个控制器 = 一个 `ProgramSession`。** 会话在程序文本改变、被看门狗打断、区块重新加载时重建。
3. **只在服务端线程跑。** 调度、脚本、传输全部单线程，没有锁；从别的线程碰 Graal 会直接崩。

## 构建

```bash
./gradlew build      # build/libs/instruction_ae-*.jar
./gradlew runClient  # 开发客户端
./gradlew runData    # 改过注册 id / 模型 / 配方后必须重跑，输出在 src/generated/resources
```

需要 JDK 17，首次构建要联网拉 Forge/AE2/GraalJS。

`src/generated/resources` 是提交进仓库的 datagen 产物，会被打进 jar。
**改了 item / block 的注册 id 之后不重跑 `runData`**，方块会没有 blockstate、物品会没有模型、配方也还指着旧 id。

## 验证

仓库目前没有自动化测试。改动后按 [extending.md](extending.md) 第 5 节的手工清单验证。
