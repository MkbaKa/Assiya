package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

object CombatStateAPI {

    @JvmStatic
    @JvmOverloads
    fun join(player: Player, target: Entity? = null, durationTicks: Long = Config.global.COMBAT_DURATION) {
        if (!FoliaCompat.owns(player)) {
            val session = AssiyaAPI.getSession(player) ?: return
            val targetId = target?.uniqueId
            BukkitCoroutine.launch(player) {
                if (session.owner === player && AssiyaSessionRegistry[session.ownerUUID] === session) {
                    session.combatState?.joinRemote(targetId, durationTicks)
                }
            }
            return
        }
        AssiyaAPI.getSessionOrCreate(player, withAttribute = false)
            .combatState?.join(target, durationTicks)
    }

    @JvmStatic
    fun leave(player: Player) {
        AssiyaAPI.getSession(player)
            ?.combatState?.leave()
    }

    @JvmStatic
    fun inCombat(player: Player) = AssiyaAPI.getSession(player)?.combatState?.inCombat ?: false

}
