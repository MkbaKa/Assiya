package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import java.util.UUID

object CombatStateAPI {

    @JvmStatic
    @JvmOverloads
    fun join(player: Player, target: Entity? = null, durationTicks: Long = Config.global.COMBAT_DURATION) {
        if (!FoliaCompat.owns(player) || target != null && !FoliaCompat.owns(target)) return
        combatSession(player)?.combatState?.join(target, durationTicks)
    }

    /**
     * 由命中事件所在区域调用. 射手可能已经离开当前区域, 双方各自决定是否入战.
     */
    @JvmStatic
    fun joinProjectile(projectile: Projectile, victim: Entity) {
        if (!FoliaCompat.owns(projectile) || !FoliaCompat.owns(victim)) return
        val source = projectile.shooter as? Entity ?: projectile
        val duration = Config.global.COMBAT_DURATION

        if (source is Player) {
            val targetId = victim.uniqueId
            onHit(source, targetId) {
                if (FoliaCompat.owns(source)) {
                    join(source, victim, duration)
                } else {
                    scheduleShooter(source, targetId, duration)
                }
            }
        }
        if (victim is Player) {
            val sourceId = source.uniqueId
            onHit(victim, sourceId) {
                if (FoliaCompat.owns(source)) {
                    join(victim, source, duration)
                } else if (FoliaCompat.owns(victim)) {
                    combatSession(victim)?.combatState?.joinProjectileTarget(victim, sourceId, duration)
                }
            }
        }
    }

    private fun scheduleShooter(shooter: Player, targetId: UUID, duration: Long) {
        val expected = AssiyaAPI.getSession(shooter)
        if (expected != null && expected.owner !== shooter) return
        BukkitCoroutine.launch(shooter) {
            if (!shooter.isOnline || Bukkit.getPlayer(shooter.uniqueId) !== shooter) return@launch
            onHit(shooter, targetId) {
                combatSession(shooter, expected)?.combatState?.joinProjectileTarget(shooter, targetId, duration)
            }
        }
    }

    private fun combatSession(owner: Entity, expected: AssiyaSession? = null): AssiyaSession? {
        val session = expected ?: AssiyaAPI.getSessionOrCreate(owner, withAttribute = false)
        return session.currentFor(owner)
    }

    private inline fun onHit(player: Player, targetId: UUID, join: () -> Unit) {
        try {
            join()
        } catch (cause: Throwable) {
            logEx(cause, "Failed to enter combat for ${player.uniqueId} against target $targetId")
        }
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

// 延迟命中只认原实体和原登记, 重连复用会话或原登记被替换时都不能补记.
internal fun AssiyaSession.currentFor(entity: Entity): AssiyaSession? =
    takeIf { it.owner === entity && AssiyaAPI.getSession(entity) === it }
