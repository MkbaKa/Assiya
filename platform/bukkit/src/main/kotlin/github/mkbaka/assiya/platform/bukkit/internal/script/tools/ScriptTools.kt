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
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.expand
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.format
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.replaceVariables
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import java.lang.invoke.MethodHandles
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
        entity.sendMessage(
            message.replaceVariables(variables).colored()
        )
    }

    @JvmStatic
    fun queueAttackMessage(attribute: Attribute, processor: BukkitProcessor, damage: DamageMultipleComponent, value: Double) {
        processor[CallbackComponent]?.attackMessage {
            val messages = attribute[OptionsComponent] ?: return@attackMessage
            val outgoing = messages.getString("attacker")
            val incoming = messages.getString("entity")
            if (outgoing.isNullOrEmpty() && incoming.isNullOrEmpty()) return@attackMessage
            val attacker = getAttacker(processor)
            val target = processor[TargetComponent]?.entity
            val attackerName = attacker?.name
            val targetName = target?.name
            // 在回调时读取最终总伤害。两个接收人共享本次格式化结果。
            val total = damage.totalDamage
            var totalText: String? = null
            var damageText: String? = null
            fun render(template: String) = template.expand('{', '}') {
                when (it) {
                    "attacker" -> attackerName
                    "entity" -> targetName
                    "total" -> totalText ?: amount(total).also { text -> totalText = text }
                    "damage" -> damageText ?: amount(value).also { text -> damageText = text }
                    else -> null
                }
            }.colored()
            if (attacker != null && !outgoing.isNullOrEmpty()) sendAttack(attacker, render(outgoing))
            if (target != null && !incoming.isNullOrEmpty()) sendAttack(target, render(incoming))
        }
    }

    private val plain = try {
        if (org.bukkit.Bukkit.getMinecraftVersion() == "26.3") PaperText() else null
    } catch (_: ReflectiveOperationException) {
        null
    } catch (_: LinkageError) {
        null
    }

    private fun sendAttack(entity: Entity, text: String) {
        val sender = plain
        if (sender == null || entity !is Player || entity.javaClass != sender.craft ||
            !FoliaCompat.owns(entity) || !entity.isOnline || entity.isConversing || !sender.isPlain(text)) {
            entity.sendMessage(text)
            return
        }
        sender.send(entity, text)
    }

    // 与 CraftChatMessage 的无样式单行分支构造相同组件，交给原有的系统消息入口。
    private class PaperText {
        val craft = Class.forName("org.bukkit.craftbukkit.entity.CraftPlayer")
        private val component = Class.forName("net.minecraft.network.chat.Component")
        private val lookup = MethodHandles.publicLookup()
        private val handle = lookup.unreflect(craft.getMethod("getHandle"))
        private val sendSystem = lookup.unreflect(handle.type().returnType().getMethod("sendSystemMessage", component))
        private val empty = lookup.unreflect(component.getMethod("empty"))
        private val literal = lookup.unreflect(component.getMethod("literal", String::class.java))
        private val append = lookup.unreflect(empty.type().returnType().getMethod("append", component))

        fun isPlain(text: String): Boolean {
            if (text.isEmpty() || '§' in text || '\n' in text || '\r' in text) return false
            // 域名、链接和异常格式宁可交还 Bukkit。小数点仅在后接数字时放行。
            var dot = text.indexOf('.')
            while (dot >= 0 && dot + 1 < text.length) {
                if (text[dot + 1] !in '0'..'9') return false
                dot = text.indexOf('.', dot + 1)
            }
            return true
        }

        fun send(player: Player, text: String) {
            sendSystem.invoke(handle.invoke(player), append.invoke(empty.invoke(), literal.invoke(text)))
        }
    }

    private fun amount(value: Double): String {
        val integer = value.toLong()
        if (value == integer.toDouble() && kotlin.math.abs(value) < 1e15) return "$integer.00"
        return value.format(2)
    }

    @JvmStatic
    @JvmOverloads
    fun sendCombatMessage(
        attribute: Attribute,
        processor: BukkitProcessor,
        variables: Map<String, Any> = emptyMap()
    ) {
        val messages = attribute[OptionsComponent] ?: return

        val attackerMessage = messages.getString("attacker")
        val entityMessage = messages.getString("entity")
        if (attackerMessage.isNullOrEmpty() && entityMessage.isNullOrEmpty()) return

        val attacker = getAttacker(processor)
        val entity = processor[TargetComponent]?.entity

        val vars = hashMapOf<String, String>()
        if (attacker != null) {
            vars["attacker"] = attacker.name
        }
        if (entity != null) {
            vars["entity"] = entity.name
        }

        for ((key, value) in variables) vars[key] = value.toString()

        if (attacker != null && !attackerMessage.isNullOrEmpty()) {
            sendMessage(attacker, attackerMessage, vars)
        }
        if (entity != null && !entityMessage.isNullOrEmpty()) {
            sendMessage(entity, entityMessage, vars)
        }
    }

}
