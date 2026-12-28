# 战斗状态操作

`CombatStateAPI` 维护玩家是否处于战斗状态，以及战斗中记录的目标。战斗状态会在指定时长后自动解除，再次进入会重新计时，因此可用于战斗脱战判断、禁止脱战回血等场景。

战斗状态只存在于玩家实体上：`AssiyaSession.combatState` 对非玩家实体为 `null`。

## 方法一览

| 方法 | 说明 |
| --- | --- |
| `join(player, target = null, durationTicks = 默认战斗时长)` | 进入战斗，可指定目标和持续时长 |
| `joinProjectile(projectile, victim)` | 由命中事件所在区域调用，按射手和受击者的身份分别处理玩家入战 |
| `leave(player)` | 立即结束战斗状态 |
| `inCombat(player)` | 是否处于战斗状态 |

`join` 的 `durationTicks` 默认取配置 `settings.combat-duration`（单位为秒，默认 `10`），换算为 `200` tick。重复调用会重新计时，从而延长战斗状态。

## 行为说明

- 使用 `session.combatState?.targetUUID` 读取当前目标的 UUID。该属性对外只读，脱战后清空。没有指定目标时也可能为 `null`，判断是否在战斗中请用 `inCombat(player)`。
- `target` 只在目标实体存在且当前区域可以访问时返回实体。即使 `targetUUID` 有值，`target` 也可能为 `null`。
- 首次入战或目标改变时会触发入战事件。再次以相同目标入战时只重新计时。
- 计时到期后会清除状态并触发离开战斗事件。
- `leave` 会同时取消计时任务并清除状态。

在 Paper 上请从主线程调用 `join` 和 `leave`。在 Folia 上请从玩家所属区域调用。直接调用 `join` 并指定目标时，目标也必须在当前区域，否则跳过入战和续期。

`joinProjectile` 要求投射物和受击者都属于命中区域。射手跨区时，受击玩家在本区处理，射手的入战操作交给射手所属区域，执行前会核对原玩家与会话。双方各自判断入战与续期，取消一方的 `CombatJoinEvent.Pre` 不会取消另一方。跨区入战事件的目标实体可能为 `null`，可在入战后读取 `targetUUID`。

## 触发器

战斗状态的变化会派发对应事件：

| 事件 | 时机 |
| --- | --- |
| `CombatJoinEvent.Pre` | 进入战斗前，可取消 |
| `CombatJoinEvent.Post` | 进入战斗后 |
| `CombatLeaveEvent` | 离开战斗时 |

## 示例

::: code-group
```kotlin [Kotlin] :line-numbers
import github.mkbaka.assiya.platform.bukkit.api.CombatStateAPI
import org.bukkit.entity.Player

fun tagCombat(player: Player, target: org.bukkit.entity.Entity) {
    // 进入战斗, 并在 8 秒后自动脱战
    CombatStateAPI.join(player, target, 8 * 20L)
}

fun stopCombat(player: Player) {
    CombatStateAPI.leave(player)
}

fun isInCombat(player: Player): Boolean = CombatStateAPI.inCombat(player)
```
```java [Java] :line-numbers
import github.mkbaka.assiya.platform.bukkit.api.CombatStateAPI;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public void tagCombat(Player player, Entity target) {
    // 进入战斗, 并在 8 秒后自动脱战
    CombatStateAPI.join(player, target, 8 * 20L);
}

public void stopCombat(Player player) {
    CombatStateAPI.leave(player);
}

public boolean isInCombat(Player player) {
    return CombatStateAPI.inCombat(player);
}
```
:::
