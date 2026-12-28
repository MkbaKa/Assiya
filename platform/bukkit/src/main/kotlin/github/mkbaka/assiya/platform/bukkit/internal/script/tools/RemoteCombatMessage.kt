package github.mkbaka.assiya.platform.bukkit.internal.script.tools

import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.colored
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.replaceVariables
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.scanVariables
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import java.util.UUID

// 命中回调内按原模板的出现顺序固定额外变量. 交给实体线程的只有文本和名称需求,
// 不跨区读取 processor, 也不把变量值里恰好出现的花括号再当作模板解析.
internal class RemoteCombatMessage(
    private val template: String,
    private val values: List<String?>,
    private val needsAttacker: Boolean,
    private val needsEntity: Boolean
) {

    fun send(recipient: Entity, attacker: Entity?, entity: Entity?) {
        val toAttacker = recipient === attacker
        val other = if (toAttacker) entity else attacker
        val needsOther = if (toAttacker) needsEntity else needsAttacker
        if (other != null && needsOther) {
            onMessageRecipient(other) { deliver(recipient, toAttacker, it.name) }
        } else {
            deliver(recipient, toAttacker, null)
        }
    }

    private fun deliver(recipient: Entity, toAttacker: Boolean, otherName: String?) {
        onMessageRecipient(recipient) {
            val text = if (toAttacker) {
                render(if (needsAttacker) it.name else null, otherName)
            } else {
                render(otherName, if (needsEntity) it.name else null)
            }
            it.sendMessage(text.colored())
        }
    }

    internal fun render(attacker: String?, entity: String?): String {
        var index = 0
        return template.replaceVariables { key ->
            values[index++] ?: when (key) {
                "attacker" -> attacker
                "entity" -> entity
                else -> null
            }
        }
    }

    companion object {

        inline fun prepare(template: String, resolve: (String) -> String?): RemoteCombatMessage {
            val values = arrayListOf<String?>()
            var needsAttacker = false
            var needsEntity = false
            template.scanVariables('{', '}') { _, _, key ->
                val value = resolve(key)
                values += value
                if (value == null) {
                    when (key) {
                        "attacker" -> needsAttacker = true
                        "entity" -> needsEntity = true
                    }
                }
            }
            return RemoteCombatMessage(template, values, needsAttacker, needsEntity)
        }
    }
}

internal fun onMessageRecipient(entity: Entity, action: (Entity) -> Unit) {
    if (FoliaCompat.owns(entity)) {
        if (canReceiveMessage(entity)) action(entity)
    } else {
        BukkitCoroutine.launch(entity) {
            if (canReceiveMessage(entity)) action(entity)
        }
    }
}

// 只在实体所属线程调用. 同一 UUID 重新上线后不能把旧消息交给新 Player.
internal fun canReceiveMessage(entity: Entity, currentPlayer: (UUID) -> Player? = Bukkit::getPlayer): Boolean {
    return entity !is Player || entity.isOnline && currentPlayer(entity.uniqueId) === entity
}
