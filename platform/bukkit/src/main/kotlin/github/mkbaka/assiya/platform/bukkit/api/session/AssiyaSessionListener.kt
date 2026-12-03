package github.mkbaka.assiya.platform.bukkit.api.session

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.misc.Unregister
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.delayTicks
import github.mkbaka.assiya.platform.bukkit.internal.equipment.EquipmentPipeline
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.util.EventUtils
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import github.mkbaka.bukkitksp.annotation.Awake
import github.mkbaka.bukkitksp.annotation.CustomTask
import github.mkbaka.bukkitksp.annotation.LifeCycle
import github.mkbaka.bukkitksp.annotation.Listener
import kotlinx.coroutines.*
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.*
import java.util.concurrent.ConcurrentHashMap

object AssiyaSessionListener {

    private val timeoutJobs = ConcurrentHashMap<UUID, Job>()
    private val initialEquipmentJobs = ConcurrentHashMap<UUID, Job>()

    private var joinUnregister: Unregister? = null
    private var quitUnregister: Unregister? = null

    @CustomTask(taskId = "reload", priority = 3)
    fun reload() {
        unregisterListeners()
        if (!Config.global.PLAYER_SESSION_LIFECYCLE) {
            cancelInitialEquipmentRefreshes()
            return
        }

        joinUnregister = EventUtils.on<PlayerJoinEvent> {
            if (Config.global.HEALTH_SCALE) {
                player.healthScale = Config.global.HEALTH_SCALE_VALUE
            }

            synchronized(timeoutJobs) {
                timeoutJobs.remove(player.uniqueId)?.cancel()
                AssiyaSessionRegistry[player.uniqueId]?.bindOwner(player)
            }
            val session = AssiyaAPI.getSessionOrCreate(player, refreshEquipment = false)
            scheduleInitialEquipmentRefresh(player, session)
        }
        quitUnregister = EventUtils.on<PlayerQuitEvent> {
            initialEquipmentJobs.remove(player.uniqueId)?.cancel()
            EquipmentPipeline.cancel(player.uniqueId)
            val session = AssiyaSessionRegistry[player.uniqueId] ?: return@on
            synchronized(timeoutJobs) {
                if (session.owner !== player) return@on
                session.unbindOwner(player)
            }
            val timeout = Config.global.PLAYER_SESSION_TIMEOUT
            if (timeout <= 0L) {
                val removed = synchronized(timeoutJobs) {
                    session.owner == null && AssiyaSessionRegistry.remove(session)
                }
                if (removed) session.close()
            } else {
                scheduleTimeout(session, timeout)
            }
        }
    }

    private fun scheduleInitialEquipmentRefresh(player: Player, session: AssiyaSession) {
        val ownerId = player.uniqueId
        val delay = Config.global.EQUIPMENT_INITIAL_REFRESH_DELAY_TICKS
        val job = BukkitCoroutine.launch(
            entity = player,
            context = CoroutineExceptionHandler { _, cause ->
                logEx(cause, "Failed to refresh initial equipment for $ownerId")
            },
            start = CoroutineStart.LAZY
        ) {
            delayTicks(delay)
            ensureActive()
            if (!player.isOnline || AssiyaSessionRegistry[ownerId] !== session || session.owner !== player) {
                return@launch
            }
            EquipmentPipeline.refresh(player, 0L)
        }
        job.invokeOnCompletion {
            initialEquipmentJobs.remove(ownerId, job)
        }
        initialEquipmentJobs.put(ownerId, job)?.cancel()
        job.start()
    }

    private fun cancelInitialEquipmentRefreshes() {
        for (job in initialEquipmentJobs.values) {
            job.cancel()
        }
        initialEquipmentJobs.clear()
    }

    private fun scheduleTimeout(session: AssiyaSession, timeout: Long) {
        val ownerId = session.ownerUUID
        val job = BukkitCoroutine.launch(
            context = CoroutineExceptionHandler { _, cause ->
                logEx(cause, "Failed to expire session for $ownerId")
            },
            start = CoroutineStart.LAZY
        ) {
            delayTicks(timeout * 20L)
            ensureActive()
            val task = currentCoroutineContext().job
            val removed = synchronized(timeoutJobs) {
                task.isActive && timeoutJobs[ownerId] === task && session.owner == null &&
                    AssiyaSessionRegistry.remove(session)
            }
            if (removed) session.close()
        }
        job.invokeOnCompletion {
            timeoutJobs.remove(ownerId, job)
        }

        timeoutJobs.put(ownerId, job)?.cancel()
        job.start()
    }

    @Awake(lifeCycle = LifeCycle.DISABLE)
    fun close() {
        cancelInitialEquipmentRefreshes()
        for (job in timeoutJobs.values) {
            job.cancel()
        }
        timeoutJobs.clear()
        unregisterListeners()
    }

    private fun unregisterListeners() {
        joinUnregister?.unregister()
        quitUnregister?.unregister()
        joinUnregister = null
        quitUnregister = null
    }

    @Listener(priority = EventPriority.MONITOR)
    fun onRemove(event: EntityRemoveFromWorldEvent) {
        val entity = event.entity
        if (entity is Player) return

        AssiyaSessionRegistry.remove(event.entity.uniqueId)
    }

}
