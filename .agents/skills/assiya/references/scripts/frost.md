# 一对攻防属性: 霜击和霜抗

目标: 霜击独立计伤, 霜抗只扣霜击. 让服主从 YAML 调整倍率公式和消息. 下面四个文件配套使用.

`attribute/frost.yml`:

```yaml
frost-hit:
  names: ['霜击']
  reader: default
  handler: attribute/fight/frost-hit
  priority: 130
  triggers: attack
  options:
    attacker: '对 {entity} 的霜击结算为 {frost}, 本次总伤害 {total}.'
    entity: '{attacker} 的霜击结算为 {frost}.'
frost-bonus:
  names: ['寒力']
  reader: default
frost-guard:
  names: ['霜抗']
  reader: default
  handler: attribute/fight/frost-guard
  priority: 230
  triggers: defense
```

`formula/frost.yml`:

```yaml
# 霜击伤害: <base> 为攻击方霜击, <bonus> 为攻击方寒力点数
frost-hit: '<base> * (1 + <bonus> / 100)'
```

`scripts/attribute/fight/frost-hit.groovy`:

```groovy
package scripts.attribute.fight

import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.internal.script.tools.ScriptTools
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils
import groovy.transform.CompileStatic

@CompileStatic
static void onAttack(Attribute attribute, BukkitProcessor processor) {
    TriggerComponent attacker = processor.get(TriggerComponent.@Key)
    DamageMultipleComponent damage = processor.get(DamageMultipleComponent.@Key)
    if (attacker == null || damage == null) return

    double base = attacker.getValue(attribute.id, 'total', 0.0d)
    double bonus = attacker.getValue('frost-bonus', 'total', 0.0d)
    double amount = processor.formula('frost-hit') { Map<String, Object> vars ->
        vars.put('base', base)
        vars.put('bonus', bonus)
    }
    if (amount <= 0.0d) return
    damage.addDamage(attribute.id, amount)

    processor.get(CallbackComponent.@Key)?.callback {
        double remaining = damage.getDamage(attribute.id) ?: 0.0d
        ScriptTools.sendCombatMessage(attribute, processor, [
            frost: StringUtils.format(remaining, 2),
            total: StringUtils.format(damage.totalDamage, 2)
        ])
    }
}
```

`scripts/attribute/fight/frost-guard.groovy`:

```groovy
package scripts.attribute.fight

import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TargetComponent
import groovy.transform.CompileStatic

@CompileStatic
static void onDefense(Attribute attribute, BukkitProcessor processor) {
    TargetComponent target = processor.get(TargetComponent.@Key)
    DamageMultipleComponent damage = processor.get(DamageMultipleComponent.@Key)
    if (target == null || damage == null || damage.getDamage('frost-hit') == null) return
    double guard = target.getValue(attribute.id, 'total', 0.0d)
    if (guard > 0.0d) damage.takeDamage('frost-hit', guard)
}
```

验证时让攻击方持有 `霜击: 10` 和 `寒力: 50` (不带百分号), 受击方持有 `霜抗: 4`. 排除其他倍率和取消后, 霜击一项应为 `10 * 1.5 - 4 = 11`, 去掉寒力后为 6, 霜抗升到 20 后为 0. 物理防御虽然排在 200, 却只扣 `physical-attack`. 想让增伤受物防影响, 应在 200 之前加到那一项, 同时调整专属防御和消息逻辑.
