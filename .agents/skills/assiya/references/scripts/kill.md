# 击杀时治疗击杀者

`attribute/victory.yml`:

```yaml
victory:
  names: ['凯旋']
  reader: default
  handler: attribute/victory
  triggers: kill
```

`scripts/attribute/victory.groovy`:

```groovy
package scripts.attribute

import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import groovy.transform.CompileStatic
import org.bukkit.entity.Player

@CompileStatic
static void onKill(Attribute attribute, BukkitProcessor processor) {
    TriggerComponent killer = processor.get(TriggerComponent.@Key)
    if (killer == null || !(killer.entity instanceof Player)) return
    double amount = killer.getValue(attribute.id, 'total', 0.0d)
    if (amount <= 0.0d) return
    processor.get(CallbackComponent.@Key)?.callback {
        processor.<Player> launch((Player) killer.entity) { Player player ->
            if (player.isValid() && !player.isDead()) AssiyaAPI.heal(player, amount)
        }
    }
}
```

默认监听 `EntityDeathEvent`, 找不到击杀者或其会话时跳过. 持有 `凯旋: 3` 的受伤玩家只在击杀时请求恢复 3 点, 普通命中不恢复. 复活死者是另一种行为, 涉及死亡事件取消与 MythicMobs 兼容, 见 [组件](../components.md).
