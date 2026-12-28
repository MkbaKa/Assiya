package github.mkbaka.assiya.platform.bukkit.internal.equipment

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

internal object EquipmentWindows {

    private val waiting = ConcurrentHashMap<UUID, EquipmentWindow>()
    private val reading = ConcurrentHashMap<UUID, Job>()

    fun cancel(ownerId: UUID) {
        waiting.remove(ownerId)?.task?.cancel()
        reading[ownerId]?.cancel()
    }

    fun schedule(window: EquipmentWindow, delay: Long): Boolean {
        val id = window.session.ownerUUID
        val previous = waiting[id]
        if (previous != null && previous.session === window.session && previous.owner === window.owner &&
            previous.task.isActive
        ) {
            if (delay > 0) {
                previous.merge(window)
                return false
            }
            // 入服首次重读已独立等待, 不再等普通窗口的截止时间.
            window.inheritSlots(previous)
        }
        waiting.put(id, window)?.task?.cancel()
        return true
    }

    suspend fun beginRead(window: EquipmentWindow) {
        val id = window.session.ownerUUID
        // 下一窗口独立计时. 到期后只等上一轮完成入队, 避免慢解析晚于新装备提交.
        reading[id]?.join()
        currentCoroutineContext().ensureActive()
        reading[id] = window.task
        if (!waiting.remove(id, window)) throw CancellationException("Equipment refresh was cancelled")
    }

    fun finish(window: EquipmentWindow) {
        val id = window.session.ownerUUID
        waiting.remove(id, window)
        reading.remove(id, window.task)
    }
}

internal class EquipmentWindow(
    val session: AssiyaSession,
    val task: Job,
    slots: Array<out BukkitEquipmentSlot>,
    result: CompletableFuture<AttributeEngineSnapshot>
) {
    val owner = session.owner
    private val changes = EnumSet.noneOf(BukkitEquipmentSlot::class.java)

    @Volatile
    var result = result
        private set

    init {
        for (slot in slots) changes.add(slot)
    }

    // 只有等待中的窗口可以追加. 本次读取开始后, 新请求只修改下一窗口的集合.
    fun merge(other: EquipmentWindow) {
        changes.addAll(other.changes)
        val previous = result
        result = other.result
        previous.cancel(false)
        if (!task.isActive) result.cancel(false)
    }

    fun inheritSlots(previous: EquipmentWindow) {
        changes.addAll(previous.changes)
    }

    fun slotsToRead(): EnumSet<BukkitEquipmentSlot> {
        session.dirtyEquipmentSlots.addAll(changes)
        return session.dirtyEquipmentSlots.clone()
    }
}
