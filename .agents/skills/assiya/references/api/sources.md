# 读写一个来源

示例把调用方传来的属性文本加给玩家 30 秒. 调用方应提供目标服 reader 能识别的行. 同一功能保存相同的 sourceId 供撤销, 不同功能分开命名.

```kotlin
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import org.bukkit.entity.Player
import kotlin.time.Duration.Companion.seconds

private const val BONUS = "example:blessing"

fun grant(player: Player, lines: List<String>) = AssiyaAPI.addAttribute(
    session = AssiyaAPI.getSessionOrCreate(player),
    sourceId = BONUS,
    attributes = lines,
    priority = 100,
    lifeCycle = AttributeSourceLifecycle.Temporary(30.seconds),
    triggerEvent = true
).thenApply { snapshot -> BONUS in snapshot.sources }

fun revoke(player: Player) = AssiyaAPI.takeAttribute(player, BONUS)
```

写入和移除返回 `CompletableFuture<AttributeEngineSnapshot>`. 上例把结果映射为本轮快照是否含该来源, 异常仍会传给调用方. 在完成回调读结果, 不要在实体线程阻塞等待或提交后立即读旧快照. 回调不保证在实体线程, 读写 Bukkit 实体前切回实体所属线程.

Java 中改用不自动到期的来源, 在已导入上述 Assiya 类型的方法内调用:

```java
AssiyaAPI.addAttribute(AssiyaAPI.getSessionOrCreate(player), "example:blessing",
    lines, 100, AttributeSourceLifecycle.Stable.INSTANCE, true);
```

`Stable` 是默认生命周期, 不代表跨会话持久化. `triggerEvent` 默认 false, 想派发属性更新事件要显式传 true. `priority` 是来源优先级, 与 handler 执行顺序分开.

| 目的 | AssiyaAPI 调用与结果 |
| --- | --- |
| 查注册或当前数据 | `getAttribute(idOrName)` 按 id 或读取名查, 未找到返回 null. `getSnapshot(entity)` 读最近快照, 无会话返回空快照. `snapshot.read(attributeId, captureId)` 读原始捕获值, 不计算 placeholder |
| 只解析或求值 | `parse(lines)` 保留条件供复用, `evaluate(entity, parsed, context)` 按实体求值. `parse(entity, lines)` 一步取得 `Map<String, AttributeValue<*>>`, 不提交来源 |
| 提交不同输入 | `addAttribute(session, sourceId, input, priority, ...)` 可传文本行, ItemStack, 已求值的 Map 或 parsed. 物品和 parsed 重载可带条件 context. 不要把一个实体已求值的 Map 当作另一实体的待判条件 |
| 合并物品 | `addAttributeItems(session, sourceId, items, priority, ...)` 将多个物品合成一个来源 |
| 批量提交 | `addAttribute(session, *patches)` 接收 AttributeSourcePatch, 不派发更新事件. 显式开启用 `addAttribute(session, true, *patches)`. `addAttributeSnapshot(session, snapshot, lifeCycle, triggerEvent)` 提交快照中所有来源, 保留各自优先级, 统一生命周期 |
| 撤销或重读装备 | `takeAttribute(session, sourceId)` 或 `takeAttribute(entity, sourceId)`, 后者无会话返回空快照. `refreshEquipment(entity, *changedSlots)` 不传槽位则刷新全部 |

## 会话能保留多久

`AssiyaAPI.getSession(entity)` 或 `getSession(uuid)` 只查已有会话, 可能为 null. `getSessionOrCreate(entity)` 默认首次初始化属性并刷新装备, 已初始化不会再次初始化. 仅需冷却等状态可传 `withAttribute = false`, 访问 `session.attribute` 前检查 `session.hasAttribute`.

- `session.ownerUUID` 标识所属实体, `session.owner` 是当前弱绑定, 离线可为 null. 自定义数据可写 `session.metadata["example:last-use"] = System.currentTimeMillis()`, 读 `session.getMetadata<Long>("example:last-use")`.
- `session.attribute.snapshot` 只读. `session.refresh()` 或 `session.attribute.refreshDefaultAttributes()` 重算默认源 `assiya:default-attributes`, 优先级取 `default-attributes-priority`. 属性会话支持 `submit(*actions)`, `isClosed` 和 `close()`. 移除一个加成不要关闭整个会话.
- `settings.player-session-lifecycle` 默认 true. 玩家退出解绑, 清战斗状态与实体任务并取消未提交的装备刷新, 装备缓存保留到刷新或关闭. `settings.player-session-timeout` 默认 600 秒, 非正立即移除. 保留期间冷却, 计数器和属性会话仍在, 临时来源仍会到期. 及时重登会重新绑定并全量刷新装备, 旧移除任务失效. 超时后重登则新建会话. 非玩家移出世界即移除会话.
- `session.close()` 释放冷却, 计数器和属性会话. 仍绑定时也清理战斗状态和任务, 已解绑的旧会话到期不会取消新实体的任务.
