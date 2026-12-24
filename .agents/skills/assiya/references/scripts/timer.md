# 定时恢复: 只在脱战后生效

`attribute/rest.yml`:

```yaml
rest:
  names: ['休养']
  reader: default
  handler: attribute/rest
  triggers:
    timer:
      period: 40
  options:
    in-combat: false
```

`scripts/attribute/rest.groovy`:

```groovy
package scripts.attribute

import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.CombatStateAPI
import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.OptionsComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.TimerProcessor
import groovy.transform.CompileStatic
import org.bukkit.entity.Player

@CompileStatic
static void onTimer(Attribute attribute, TimerProcessor processor) {
    TriggerComponent trigger = processor.get(TriggerComponent.@Key)
    if (trigger == null || !(trigger.entity instanceof Player)) return
    Player owner = (Player) trigger.entity
    boolean allowCombat = attribute.get(OptionsComponent.@Key)?.getBoolean('in-combat', false) ?: false
    processor.get(CallbackComponent.@Key)?.callback {
        double amount = trigger.getValue(attribute.id, 'total', 0.0d)
        if (amount <= 0.0d) return
        processor.<Player> launch(owner) { Player player ->
            if (!player.isValid() || player.isDead()) return
            if (!allowCombat && CombatStateAPI.inCombat(player)) return
            AssiyaAPI.heal(player, amount)
        }
    }
}
```

默认定时器在后台按统一 tick 计数筛选在线玩家, 并非每人从穿戴时起计时. 40 tick 在 20 TPS 下约 2 秒. `休养: 5` 在脱战时每轮请求治疗 5 点, 对照战斗中和卸装后都应停止. 实际恢复还受生命上限和治疗加成影响. 回调不会自动切线程. 操作实体用 `launch`, Paper 切到主线程, Folia 只保证传入实体的所属区域, 不能顺便操作其他区域的目标.
