package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

object CombatStateAPI {

    @JvmStatic
    @JvmOverloads
    fun join(player: Player, target: Entity? = null, durationTicks: Long = Config.global.COMBAT_DURATION) {
        if (!FoliaCompat.owns(player) || target != null && !FoliaCompat.owns(target)) return
        val session = AssiyaAPI.getSessionOrCreate(player, withAttribute = false)
        if (session.owner === player) session.combatState?.join(target, durationTicks)
    }

    @JvmStatic
    fun leave(player: Player) {
        if (!FoliaCompat.owns(player)) return
        val session = AssiyaAPI.getSession(player) ?: return
        if (session.owner === player) session.combatState?.leave()
    }

    @JvmStatic
    fun inCombat(player: Player) = AssiyaAPI.getSession(player)?.combatState?.inCombat ?: false

}
