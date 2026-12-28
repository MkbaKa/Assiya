package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.platform.bukkit.api.EntityTaskAPI
import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.api.event.CombatJoinEvent
import github.mkbaka.assiya.platform.bukkit.api.event.CombatLeaveEvent
import github.mkbaka.assiya.platform.bukkit.api.task.EntityTask
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.delayTicks
import github.mkbaka.assiya.platform.bukkit.internal.util.EventUtils.call
import github.mkbaka.assiya.platform.bukkit.internal.util.entityOrNull
import org.bukkit.Bukkit
import org.bukkit.entity.Entity
import java.util.UUID

class CombatState(private val session: AssiyaSession) {

    private var exit: ExitTask? = null
    private var joining = false

    @Volatile
    var targetUUID: UUID? = null
        private set

    @Volatile
    var inCombat: Boolean = false
        private set

    val target: Entity?
        get() = targetUUID?.entityOrNull?.takeIf { !FoliaCompat.isFolia() || FoliaCompat.isOwnedByCurrentRegion(it) }

    @JvmOverloads
    fun join(target: Entity? = null, durationTicks: Long = Config.global.COMBAT_DURATION) {
        val owner = session.owner ?: return
        if (!FoliaCompat.owns(owner) || target != null && !FoliaCompat.owns(target)) return
        joinOwned(owner, target?.uniqueId, target, durationTicks)
    }

    fun joinProjectileTarget(owner: Entity, id: UUID, durationTicks: Long) {
        if (session.owner === owner && FoliaCompat.owns(owner)) joinOwned(owner, id, null, durationTicks)
    }

    private fun joinOwned(owner: Entity, id: UUID?, target: Entity?, durationTicks: Long) {
        if (joining) return
        val previous = exit
        val changed = !inCombat || id != targetUUID
        if (changed) {
            joining = true
            try {
                if (CombatJoinEvent.Pre(session, target).call()) return
            } finally {
                joining = false
            }
            // Pre 可能同步退战, 关闭会话或传送实体.
            if (exit !== previous || session.owner !== owner || !FoliaCompat.owns(owner)) return
            if (target != null && !FoliaCompat.owns(target)) return

            targetUUID = id
            inCombat = true
        }

        val tick = currentTick()
        if (previous == null || previous.owner !== owner || previous.task?.job?.isActive != true ||
            !previous.deadline.renew(tick, durationTicks)
        ) {
            val next = ExitTask(owner, CombatDeadline(tick, durationTicks))
            exit = next
            next.task = EntityTaskAPI.runTaskKt(owner, TASK_ID) {
                key = TASK_ID
                delay = durationTicks
                params = mapOf("exit" to next)
            }
        }

        if (changed) {
            CombatJoinEvent.Post(session, target).call()
        }
    }

    fun leave() {
        val current = exit ?: return
        if (FoliaCompat.owns(current.owner)) current.finish(cancel = true)
    }

    private inner class ExitTask(val owner: Entity, val deadline: CombatDeadline) {

        var task: EntityTask? = null

        suspend fun awaitExpiry() {
            while (exit === this) {
                val remaining = deadline.remaining(currentTick())
                if (remaining == 0L) return finish()
                delayTicks(remaining)
            }
        }

        fun finish(cancel: Boolean = false) {
            if (exit !== this) return
            val previousTarget = target
            exit = null
            targetUUID = null
            inCombat = false
            // 只取消当前句柄, 退战监听器可以立即重新入战.
            if (cancel) task?.cancel()
            CombatLeaveEvent(session, previousTarget).call()
        }

    }

    companion object {

        private const val TASK_ID = "assiya:combat-state"

        // Folia 的区域 tick 不随实体迁移. Paper 在主线程首次取值时判断是否支持服务器 tick.
        private var hasServerTick: Boolean? = if (FoliaCompat.isFolia()) false else null

        private fun currentTick(): Int? {
            if (hasServerTick == false) return null
            if (hasServerTick == true) return Bukkit.getCurrentTick()

            val tick = try {
                Bukkit.getCurrentTick()
            } catch (_: NoSuchMethodError) {
                null
            }
            hasServerTick = tick != null
            return tick
        }

        init {
            EntityTaskAPI.registerTaskKt(
                TASK_ID,
                task = { _, params -> (params["exit"] as ExitTask).awaitExpiry() },
                onTerminate = { _, params -> (params["exit"] as ExitTask).finish() }
            )
        }

    }

}
