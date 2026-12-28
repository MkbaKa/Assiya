package scripts.attribute.fight

import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.internal.script.tools.ScriptTools
import groovy.transform.CompileStatic
import github.mkbaka.assiya.platform.bukkit.internal.script.impl.groovy.GroovyEngineAdapter.DirectDamage

@CompileStatic
@DirectDamage
static void onAttack(Attribute attribute, BukkitProcessor processor) {
    TriggerComponent attacker = processor.get(TriggerComponent.@Key)
    if (attacker == null) return

    DamageMultipleComponent damage = processor.get(DamageMultipleComponent.@Key)

    double value = attacker.getValue(attribute.id, 'total')
    damage.addDamage(attribute.id, value)

    ScriptTools.queueAttackMessage(attribute, processor, damage, value)
}
