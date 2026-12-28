package github.mkbaka.assiya.platform.bukkit.internal.equipment

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.parser.AttributeParsedSource
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.compat.FoliaCompat
import github.mkbaka.assiya.platform.bukkit.api.condition.ConditionContextImpl
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.delayTicks
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.feature.LoreItemReader
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.ConditionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.ItemReaderRegistry
import github.mkbaka.assiya.platform.bukkit.internal.util.isAir
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import kotlinx.coroutines.*
import kotlinx.coroutines.future.asCompletableFuture
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

object EquipmentPipeline {

    private class Window(
        val session: AssiyaSession,
        val ticket: AttributeEngineAction.Ticket,
        val task: Job,
        val delay: Long,
        var result: CompletableFuture<AttributeEngineSnapshot>
    ) {
        @Volatile var submitted = false
    }

    private val pending = ConcurrentHashMap<UUID, Window>()

    fun cancel(ownerId: UUID) {
        pending.remove(ownerId)?.let {
            it.ticket.invalidate()
            it.task.cancel()
        }
    }

    fun refresh(
        entity: LivingEntity,
        vararg changedSlots: BukkitEquipmentSlot = BukkitEquipmentSlot.entries.toTypedArray()
    ): CompletableFuture<AttributeEngineSnapshot> {
        return refresh(entity, Config.global.EQUIPMENT_REFRESH_DELAY_TICKS, *changedSlots)
    }

    @JvmOverloads
    fun refresh(
        entity: LivingEntity,
        refreshDelay: Long,
        vararg changedSlots: BukkitEquipmentSlot = BukkitEquipmentSlot.entries.toTypedArray()
    ): CompletableFuture<AttributeEngineSnapshot> {
        val ownerId = entity.uniqueId
        val session = AssiyaSessionRegistry[ownerId]
            ?: return CompletableFuture.completedFuture(AttributeEngineSnapshot.EMPTY)
        if (!session.hasAttribute) {
            return CompletableFuture.completedFuture(AttributeEngineSnapshot.EMPTY)
        }

        val result = CompletableFuture<AttributeEngineSnapshot>()
        val slots = changedSlots.copyOf()
        var assigned: Window? = null
        val start = if (FoliaCompat.owns(entity)) CoroutineStart.UNDISPATCHED else CoroutineStart.DEFAULT
        val job = BukkitCoroutine.launch(entity, start = start) {
            val task = currentCoroutineContext().job
            try {
                if (session.owner !== entity || AssiyaSessionRegistry[ownerId] !== session) {
                    result.completeExceptionally(CancellationException("Replaced entity"))
                    return@launch
                }
                for (slot in slots) session.dirtyEquipmentSlots.add(slot)
                val old = pending[ownerId]
                // 窗口从第一份请求开始计时。合并期间只替换回执，不推迟截止时间。
                if (old != null && old.session === session && old.ticket.valid && !old.submitted &&
                    old.task.isActive && old.delay <= refreshDelay) {
                    val replaced = old.result
                    old.result = result
                    replaced.cancel(false)
                    return@launch
                }
                val window = Window(session, session.nextEquipmentTicket(), task, refreshDelay, result)
                assigned = window
                pending.put(ownerId, window)?.task?.cancel()
                // 零延迟在下一个实体调度机会合并；若先发生伤害，首击直接接管。
                if (refreshDelay > 0) delayTicks(refreshDelay) else yield()
                if (!window.submitted && pending[ownerId] === window)
                    readAndSubmit(entity, window, refreshDelay > 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logEx(e, "Failed to refresh equipment for $ownerId")
                throw e
            }
        }

        job.invokeOnCompletion { cause ->
            val window = assigned
            if (cause != null && window?.submitted != true) {
                if (window != null) pending.remove(ownerId, window)
                (window?.result ?: result).completeExceptionally(cause)
            }
        }
        return result
    }

    // 只在物品所属线程读取。已提交但尚未发布时不允许旧快照结算本次命中。
    @JvmStatic
    fun beforeCombat(entity: LivingEntity): Boolean {
        val id = entity.uniqueId
        val window = pending[id] ?: return true
        if (!FoliaCompat.owns(entity) || window.session.owner !== entity || window.submitted) return false
        readAndSubmit(entity, window, true)
        window.task.cancel()
        return pending[id] == null && !window.result.isCompletedExceptionally
    }

    private fun readAndSubmit(entity: LivingEntity, window: Window, immediate: Boolean) {
        val session = window.session
        val id = session.ownerUUID
        window.submitted = true
        try {
            if (!window.ticket.valid || session.owner !== entity || AssiyaSessionRegistry[id] !== session ||
                entity is Player && !entity.isOnline) throw CancellationException("Replaced entity")
            val actions = prepare(entity, session, window.ticket)
            if (!window.ticket.valid) throw AttributeEngineAction.Superseded()
            val reply = CompletableDeferred<AttributeEngineSnapshot>()
            actions.add(AttributeEngineAction.Refresh(true, reply).guardedBy(window.ticket))
            session.attribute.submitEquipment(actions, immediate)
            reply.asCompletableFuture().whenComplete { snapshot, cause ->
                pending.remove(id, window)
                if (cause == null) window.result.complete(snapshot) else window.result.completeExceptionally(cause)
            }
        } catch (cause: Throwable) {
            pending.remove(id, window)
            window.result.completeExceptionally(cause)
            if (cause !is CancellationException && cause !is AttributeEngineAction.Superseded)
                logEx(cause, "Failed to submit equipment for $id")
        }
    }

    private fun prepare(entity: LivingEntity, session: AssiyaSession, ticket: AttributeEngineAction.Ticket): ArrayList<AttributeEngineAction> {
        val priorities = Config.global.EQUIPMENT_SOURCE_PRIORITY
        val changedSlots = session.dirtyEquipmentSlots.clone()
        val slots = BukkitEquipmentSlot.entries
        val equipment = entity.equipment
        val items = Array(slots.size) { i ->
            val slot = slots[i]
            if (slot in changedSlots || session.parsedEquipment[slot]?.parts?.any { it.conditions.isNotEmpty() } == true)
                slot.getSlotItem(equipment) else null
        }

        // 每个变动槽位只读一次。条件和第三方读取器均在所属线程。
        val updates = EnumMap<BukkitEquipmentSlot, AttributeParsedSource>(BukkitEquipmentSlot::class.java)
        val onlyLore = ItemReaderRegistry.onlyLore()
        for (slot in changedSlots) {
            val item = items[slot.ordinal]
            if (onlyLore) {
                // 内置读取器已经生成独立的字符串列表，不必再次复制。
                val part = if (item == null || item.isAir) null else LoreItemReader.readText(item)
                updates[slot] = if (part == null) AttributeParsedSource.EMPTY else AssiyaAPI.parseParts(listOf(part))
                continue
            }
            updates[slot] = AssiyaAPI.parseParts(ItemReaderRegistry.read(item))
        }
        val actions = ArrayList<AttributeEngineAction>(slots.size + 1)
        for (slot in slots) {
            val parsed = updates[slot] ?: session.parsedEquipment.getValue(slot)
            val conditions = if (parsed.parts.none { it.conditions.isNotEmpty() }) NO_CONDITIONS else {
                val context = ConditionContextImpl(equipmentSlot = slot, itemStack = items[slot.ordinal], sourceId = slot.sourceId)
                parsed.evaluateConditions { ConditionRegistry.eval(entity, it, context) }
            }
            actions.add(AttributeEngineAction.UpdateSource(AttributeSourcePatch(
                sourceId = slot.sourceId, priority = priorities.getValue(slot),
                lifeCycle = AttributeSourceLifecycle.Stable, attributes = parsed.resolve(conditions)
            )))
        }
        if (!ticket.valid) throw AttributeEngineAction.Superseded()
        session.parsedEquipment.putAll(updates)
        session.dirtyEquipmentSlots.removeAll(changedSlots)
        return actions
    }
    private val NO_CONDITIONS = BooleanArray(0)
}
