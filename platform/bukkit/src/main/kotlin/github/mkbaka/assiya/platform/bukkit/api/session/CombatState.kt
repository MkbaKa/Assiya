package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.platform.bukkit.api.EntityTaskAPI
import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.api.event.CombatJoinEvent
import github.mkbaka.assiya.platform.bukkit.api.event.CombatLeaveEvent
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.util.EventUtils.call
import github.mkbaka.assiya.platform.bukkit.internal.util.entityOrNull
import org.bukkit.entity.Entity
import java.util.*

class CombatState(private val session: AssiyaSession) {

    @Volatile private var targetUUID: UUID? = null
    private var timerTick = 0
    private var timerDuration = 0L

    @Volatile
    var inCombat: Boolean = false
        private set

    val target: Entity?
        get() = targetUUID?.entityOrNull?.takeIf { !FoliaCompat.isFolia() || FoliaCompat.isOwnedByCurrentRegion(it) }

    @JvmOverloads
    fun join(target: Entity? = null, durationTicks: Long = Config.global.COMBAT_DURATION) {
        val local = target?.takeIf { !FoliaCompat.isFolia() || FoliaCompat.isOwnedByCurrentRegion(it) }
        joinOwned(target?.uniqueId, local, durationTicks)
    }

    internal fun joinRemote(id: UUID?, durationTicks: Long) = joinOwned(id, null, durationTicks)

    private fun joinOwned(id: UUID?, target: Entity?, durationTicks: Long) {
        val owner = session.owner ?: return

        // 如果没换目标就不用重复触发事件
        val starting = !inCombat
        val changed = starting || id != targetUUID
        if (changed) {
            if (CombatJoinEvent.Pre(session, target).call()) return

            targetUUID = id
            inCombat = true
        }

        // 同一实体刻、同一持续时间具有相同的到期点。切换目标仍派发事件。
        val tick = if (FoliaCompat.owns(owner)) owner.ticksLived else null
        if (starting || tick == null || tick != timerTick || durationTicks != timerDuration || durationTicks <= 0) {
            EntityTaskAPI.runTaskKt(owner, TASK_ID) {
                key = TASK_ID
                delay = durationTicks
                params = hashMapOf("state" to this@CombatState)
            }
            timerTick = tick ?: -1
            timerDuration = durationTicks
        }

        if (changed) {
            CombatJoinEvent.Post(session, target).call()
        }
    }

    fun leave() {
        clear()
        EntityTaskAPI.cancelTask(session.ownerUUID, TASK_ID)
    }

    private fun clear() {
        if (!inCombat) return

        val previousTarget = target
        targetUUID = null
        inCombat = false

        CombatLeaveEvent(session, previousTarget).call()
    }

    companion object {

        private const val TASK_ID = "assiya:combat-state"

        init {
            EntityTaskAPI.registerTask(
                TASK_ID,
                task = { _, params -> (params["state"] as CombatState).clear() },
                onTerminate = { _, params -> (params["state"] as CombatState).clear() }
            )
        }

    }

}
