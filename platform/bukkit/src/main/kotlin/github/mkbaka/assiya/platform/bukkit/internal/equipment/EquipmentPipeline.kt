package github.mkbaka.assiya.platform.bukkit.internal.equipment

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.parser.AttributeParsedSource
import github.mkbaka.assiya.common.parser.part.AttributeSourcePart
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.condition.ConditionContextImpl
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.delayTicks
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.withAsync
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.ConditionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.ItemReaderRegistry
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.EnumMap
import java.util.UUID
import java.util.concurrent.CompletableFuture

object EquipmentPipeline {

    private val NO_CONDITIONS = BooleanArray(0)

    fun cancel(ownerId: UUID) {
        EquipmentWindows.cancel(ownerId)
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
        val requestedSlots = changedSlots.copyOf()
        var assigned: EquipmentWindow? = null

        val job = BukkitCoroutine.launch(
            entity = entity,
            start = CoroutineStart.LAZY
        ) {
            val task = currentCoroutineContext().job
            try {
                if (!canRead(entity, session)) {
                    result.complete(session.attribute.snapshot)
                    return@launch
                }

                val window = EquipmentWindow(session, task, requestedSlots, result)
                if (!EquipmentWindows.schedule(window, refreshDelay)) return@launch
                assigned = window
                if (refreshDelay > 0) delayTicks(refreshDelay)

                EquipmentWindows.beginRead(window)
                if (!canRead(entity, session)) {
                    window.result.complete(session.attribute.snapshot)
                    return@launch
                }
                readAndSubmit(entity, window).whenComplete { snapshot, cause ->
                    if (cause == null) window.result.complete(snapshot) else window.result.completeExceptionally(cause)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logEx(e, "Failed to refresh equipment for $ownerId")
                (assigned?.result ?: result).completeExceptionally(e)
            }
        }

        job.invokeOnCompletion { cause ->
            val window = assigned
            if (window != null) EquipmentWindows.finish(window)
            if (cause != null) (window?.result ?: result).completeExceptionally(cause)
        }
        job.start()
        return result
    }

    private fun canRead(entity: LivingEntity, session: AssiyaSession): Boolean {
        return session.attribute.isActiveFor(entity) && AssiyaSessionRegistry[session.ownerUUID] === session &&
            (entity !is Player || entity.isOnline)
    }

    private suspend fun readAndSubmit(
        entity: LivingEntity,
        window: EquipmentWindow
    ): CompletableFuture<AttributeEngineSnapshot> {
        val session = window.session
        val priorities = Config.global.EQUIPMENT_SOURCE_PRIORITY
        val changedSlots = window.slotsToRead()
        val equipment = entity.equipment
        val items = EnumMap<BukkitEquipmentSlot, ItemStack?>(BukkitEquipmentSlot::class.java)
        val parts = EnumMap<BukkitEquipmentSlot, List<AttributeSourcePart>>(BukkitEquipmentSlot::class.java)
        for (slot in BukkitEquipmentSlot.entries) {
            if (slot in changedSlots || session.parsedEquipment[slot]?.parts?.any { it.conditions.isNotEmpty() } == true) {
                items[slot] = slot.getSlotItem(equipment)
            }
        }
        for (slot in changedSlots) {
            currentCoroutineContext().ensureActive()
            parts[slot] = ItemReaderRegistry.read(items[slot])
        }

        // 只有独立片段进入后台解析. ItemStack 留在实体上下文中用于判断条件.
        val updates = withAsync {
            val parsed = EnumMap<BukkitEquipmentSlot, AttributeParsedSource>(BukkitEquipmentSlot::class.java)
            for ((slot, input) in parts) {
                ensureActive()
                parsed[slot] = AssiyaAPI.parseParts(input)
            }
            parsed
        }

        currentCoroutineContext().ensureActive()
        if (!canRead(entity, session)) {
            return CompletableFuture.completedFuture(session.attribute.snapshot)
        }

        session.parsedEquipment.putAll(updates)
        session.dirtyEquipmentSlots.removeAll(changedSlots)

        val parsedSources = session.parsedEquipment.clone()
        val conditionResults = EnumMap<BukkitEquipmentSlot, BooleanArray>(BukkitEquipmentSlot::class.java)
        for ((slot, parsed) in parsedSources) {
            currentCoroutineContext().ensureActive()
            if (parsed.parts.none { it.conditions.isNotEmpty() }) continue
            val context = ConditionContextImpl(equipmentSlot = slot, itemStack = items[slot], sourceId = slot.sourceId)
            conditionResults[slot] = parsed.evaluateConditions {
                ConditionRegistry.eval(entity, it, context)
            }
        }

        return withAsync {
            val results = ArrayList<AttributeSourcePatch>(BukkitEquipmentSlot.entries.size)
            for (slot in BukkitEquipmentSlot.entries) {
                val parsed = parsedSources.getValue(slot)
                ensureActive()

                // 空槽也要提交, 清除该槽位原有的属性贡献.
                results += AttributeSourcePatch(
                    sourceId = slot.sourceId,
                    priority = priorities.getValue(slot),
                    lifeCycle = AttributeSourceLifecycle.Stable,
                    attributes = parsed.resolve(conditionResults[slot] ?: NO_CONDITIONS)
                )
            }
            ensureActive()
            if (!session.attribute.isActiveFor(entity) || AssiyaSessionRegistry[session.ownerUUID] !== session) {
                return@withAsync CompletableFuture.completedFuture(session.attribute.snapshot)
            }

            AssiyaAPI.addAttribute(session, triggerEvent = true, *results.toTypedArray())
        }
    }
}
