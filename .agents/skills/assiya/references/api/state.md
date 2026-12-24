# 冷却, 计数与战斗状态

以下 API 均位于 `github.mkbaka.assiya.platform.bukkit.api`. 示例每秒最多接受一次命中, 每次成功命中保留独立的 5 秒层数. hitId 由调用者为每次命中生成, 重用它会覆盖同名层.

```kotlin
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.CooldownAPI
import github.mkbaka.assiya.platform.bukkit.api.CounterAPI
import github.mkbaka.assiya.platform.bukkit.api.counter.CounterResetType
import org.bukkit.entity.Player
import kotlin.time.Duration.Companion.seconds

fun countHit(player: Player, hitId: String): Double? {
    val session = AssiyaAPI.getSessionOrCreate(player)
    if (!CooldownAPI.tryAcquire(session, "example:hit", 1.seconds)) return null
    val combo = CounterAPI.getOrCreate(session, "example:combo", CounterResetType.DEATH)
    combo.addChildValue(hitId, 1.0, 5.seconds)
    return combo.getChildValue()
}
```

- 冷却使用单调时钟, 时长可用 Kotlin Duration 或毫秒 Long. `tryAcquire` 成功才写入. `getRemainingMillis`, `getRemaining`, `isExpired` 查询. `set` 覆盖, `edit` 变换剩余时长, `add` 和 `sub` 增减, 剩余非正移除. `remove(session, id)` 只删本项, `clear(session)` 清全部.
- CounterAPI 另有 get, contains, remove 和 clear. 创建时 DEFAULT 死亡不重置, DEATH 死亡重置, 已存在的类型不随再次获取改变. `getValue()` 只读主值, `getValue(child = true)` 含子值, `getChildValue()` 只求子值和. 过期在访问时清理, 子值到期不会减掉用 add 写入的主值. `getChildOrNull(name)` 查单层, `removeChild(name)` 删除, `takeChildValue(amount)` 按加入顺序扣正子值, 返回未扣足的余量.
- 主值用 setValue, editValue, add, sub, resetValue. 文本用 getContent, setContent, resetContent. `setNextAutoReset(duration, repeat = false)` 安排一次重置, 默认 repeat 为 true. `cancelAutoReset()` 取消计时. `reset()` 清主值, 文本与子值, 保留重置设置.
- 仅玩家有 combatState. `CombatStateAPI.join(player, target, 8 * 20L)` 持续 160 tick. 省略时读 `settings.combat-duration` (默认 10 秒, 即 200 tick). 首次进入或换目标派发 CombatJoinEvent.Pre (可取消) 和 Post, 同目标只重计时. `inCombat(player)` 查询, `leave(player)` 取消计时并清状态, 离开时派发 CombatLeaveEvent.
