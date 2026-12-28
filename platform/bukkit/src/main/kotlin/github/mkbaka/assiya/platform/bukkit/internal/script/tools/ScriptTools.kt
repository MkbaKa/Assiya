package github.mkbaka.assiya.platform.bukkit.internal.script.tools

import github.mkbaka.assiya.platform.bukkit.api.attribute.Attribute
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.OptionsComponent
import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.api.config.ConfigNode
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.ProjectileComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TargetComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.internal.config.loader.FileLoader
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.colored
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.format
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.replaceVariables
import org.bukkit.entity.Entity
import java.util.concurrent.ThreadLocalRandom
import java.util.function.BiConsumer

object ScriptTools {

    @JvmStatic
    fun loadConfig(path: String, defaults: Map<String, *>): ConfigNode = FileLoader.loadConfig(path, defaults)

    @JvmStatic
    fun loadConfigs(
        path: String,
        defaultFile: String,
        defaults: Map<String, *>,
        processor: BiConsumer<String, ConfigNode>
    ) {
        FileLoader.load(path, defaultFile, defaults, processor)
    }

    @JvmStatic
    fun random(): Double = ThreadLocalRandom.current().nextDouble()

    @JvmStatic
    fun random(min: Double, max: Double): Double = ThreadLocalRandom.current().nextDouble(min, max)

    @JvmStatic
    fun chance(target: Double): Boolean = random() <= (target / 100)

    @JvmStatic
    fun getAttacker(processor: BukkitProcessor): Entity? {
        return processor[ProjectileComponent]?.shooter?.entity
            ?: processor[TriggerComponent]?.entity
    }

    @JvmStatic
    fun sendMessage(entity: Entity, message: String, variables: Map<String, String>) {
        val text = message.replaceVariables(variables).colored()
        if (FoliaCompat.isFolia() && !FoliaCompat.owns(entity)) {
            onMessageRecipient(entity) { it.sendMessage(text) }
        } else {
            entity.sendMessage(text)
        }
    }

    @JvmStatic
    fun queueAttackMessage(
        attribute: Attribute,
        processor: BukkitProcessor,
        damage: DamageMultipleComponent,
        value: Double
    ) {
        processor[CallbackComponent]?.callback {
            // value 是登记时的单项贡献. total 只在本轮回调首次用到时求和, 两方共用格式化结果.
            var damageText: String? = null
            var totalText: String? = null
            sendCombatMessage(attribute, processor) { key ->
                when (key) {
                    "damage" -> damageText ?: value.format(2).also { damageText = it }
                    "total" -> totalText ?: damage.totalDamage.format(2).also { totalText = it }
                    else -> null
                }
            }
        }
    }

    @JvmStatic
    @JvmOverloads
    fun sendCombatMessage(
        attribute: Attribute,
        processor: BukkitProcessor,
        variables: Map<String, Any> = emptyMap()
    ) {
        sendCombatMessage(attribute, processor) { variables[it]?.toString() }
    }

    private inline fun sendCombatMessage(
        attribute: Attribute,
        processor: BukkitProcessor,
        resolve: (String) -> String?
    ) {
        val messages = attribute[OptionsComponent] ?: return

        val attackerMessage = messages.getString("attacker")
        val entityMessage = messages.getString("entity")
        if (attackerMessage.isNullOrEmpty() && entityMessage.isNullOrEmpty()) return

        val attacker = getAttacker(processor)
        val entity = processor[TargetComponent]?.entity

        val remote = FoliaCompat.isFolia() && (
            attacker != null && !FoliaCompat.owns(attacker) || entity != null && !FoliaCompat.owns(entity)
        )

        if (attacker != null && !attackerMessage.isNullOrEmpty()) {
            sendCombatLine(attackerMessage, attacker, attacker, entity, remote, resolve)
        }
        if (entity != null && !entityMessage.isNullOrEmpty()) {
            sendCombatLine(entityMessage, entity, attacker, entity, remote, resolve)
        }
    }

    private inline fun sendCombatLine(
        template: String,
        recipient: Entity,
        attacker: Entity?,
        entity: Entity?,
        remote: Boolean,
        resolve: (String) -> String?
    ) {
        if (remote) {
            RemoteCombatMessage.prepare(template, resolve).send(recipient, attacker, entity)
            return
        }
        val text = template.replaceVariables { key ->
            resolve(key) ?: when (key) {
                "attacker" -> attacker?.name
                "entity" -> entity?.name
                else -> null
            }
        }
        recipient.sendMessage(text.colored())
    }

}
