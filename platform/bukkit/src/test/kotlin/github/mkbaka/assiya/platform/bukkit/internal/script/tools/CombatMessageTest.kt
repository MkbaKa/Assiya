package github.mkbaka.assiya.platform.bukkit.internal.script.tools

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.attribute.AttributeComponent
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.OptionsComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CancellableComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.ProjectileComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TargetDefaultComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.DamageProcessor
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CombatMessageTest {

    private val sent = arrayListOf<String>()
    private val amounts = CountingDamageMap()
    private val damage = DamageMultipleComponent(amounts)
    private val processor = projectile()
    private val callbacks = processor.getComponent(CallbackComponent)

    @Test
    fun physicalAttackUsesOneTotalFromCallbackTimeForBothRecipients() {
        val messages = attribute("{entity} {total} {total}", "{attacker} {total}")
        damage.setDamage("attack", 5.0)
        ScriptTools.queueAttackMessage(messages, processor, damage, Double.NaN)
        damage.addDamage("extra", 3.25)
        assertTrue(sent.isEmpty())
        assertEquals(0, amounts.sums)
        callbacks.invoke(processor)
        assertEquals(listOf("shooter: target 8.25 8.25", "target: shooter 8.25"), sent)
        assertEquals(1, amounts.sums)
    }

    @Test
    fun realAttackRetainsRegisteredContributionAndDoesNotSumDamage() {
        val messages = attribute("{damage}", "{damage} {damage}")
        ScriptTools.queueAttackMessage(messages, processor, damage, 1.005)
        damage.setDamage("attack", 500.0)
        callbacks.invoke(processor)
        assertEquals(listOf("shooter: 1.01", "target: 1.01 1.01"), sent)
        assertEquals(0, amounts.sums)
    }

    @Test
    fun disabledOrCancelledMessagesDoNotTouchEitherAmount() {
        ScriptTools.queueAttackMessage(attribute("", ""), processor, damage, Double.NaN)
        callbacks.invoke(processor)
        processor.getComponent(CancellableComponent).isCancelled = true
        ScriptTools.queueAttackMessage(attribute("{total}", "{damage}"), processor, damage, Double.NaN)
        callbacks.invoke(processor)
        assertTrue(sent.isEmpty())
        assertEquals(0, amounts.sums)
    }

    @Test
    fun mapOverridesNamesWithoutChangingTheProjectileRecipient() {
        val messages = attribute("{attacker} {entity} {custom} {unknown}", "")
        val extra = mapOf("attacker" to "other", "entity" to "{attacker}", "custom" to 12)
        ScriptTools.sendCombatMessage(messages, processor, extra)
        assertEquals(listOf("shooter: other {attacker} 12 {unknown}"), sent)
    }

    @Test
    fun remoteRenderingUsesCapturedValuesAndOnlyFillsOriginalNameTokens() {
        val keys = arrayListOf<String>()
        val variables = mutableMapOf("total" to "8.25", "entity" to "{attacker}")
        val message = RemoteCombatMessage.prepare("{attacker} {entity} {total} {other} {open") { key ->
            keys += key
            variables[key]
        }
        variables.clear()
        assertEquals("shooter {attacker} 8.25 {other} {open", message.render("shooter", "target"))
        assertEquals(listOf("attacker", "entity", "total", "other"), keys)
    }

    @Test
    fun delayedMessagesRequireTheOriginalOnlinePlayerInstance() {
        val id = UUID.randomUUID()
        fun player(online: Boolean): Player {
            val type = Player::class.java
            return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
                when (method.name) {
                    "getUniqueId" -> id
                    "isOnline" -> online
                    else -> error("Unexpected player call: $method")
                }
            } as Player
        }
        val original = player(true)
        val replacement = player(true)
        assertTrue(canReceiveMessage(original) { original })
        assertFalse(canReceiveMessage(original) { replacement })
        assertFalse(canReceiveMessage(player(false)) { error("Offline player lookup") })
    }

    private fun attribute(attacker: String, target: String) = object : Attribute {
        override val id = "attack"
        override val components: Map<AttributeComponent.Key<*>, AttributeComponent> = mapOf(
            OptionsComponent to OptionsComponent("attacker" to attacker, "entity" to target)
        )
    }

    private fun projectile(): DamageProcessor {
        val snapshot = AttributeEngineSnapshot.EMPTY
        val components = BukkitProcessor.defaults()
        val shooter = TriggerComponent(entity("shooter"), snapshot)
        val arrow = TriggerComponent(entity("arrow"), snapshot)
        components += arrow
        components += ProjectileComponent(shooter, arrow, 1.0f)
        components += TargetDefaultComponent(entity("target"), snapshot)
        components += damage
        return DamageProcessor(components.build())
    }

    private fun entity(name: String): LivingEntity {
        val type = LivingEntity::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            when (method.name) {
                "getName" -> name
                "sendMessage" -> sent.add("$name: ${args!![0]}")
                else -> error("Unexpected entity call: $method")
            }
        } as LivingEntity
    }

    private class CountingDamageMap(
        private val entriesById: MutableMap<String, DamageComponent> = linkedMapOf()
    ) : MutableMap<String, DamageComponent> by entriesById {
        var sums = 0

        override val values: MutableCollection<DamageComponent>
            get() {
                sums++
                return entriesById.values
            }
    }
}
