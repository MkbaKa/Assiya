package github.mkbaka.assiya.platform.bukkit.internal.equipment

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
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
import kotlinx.coroutines.*
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap

object EquipmentPipeline {

    private val pending = ConcurrentHashMap<UUID, Job>()

    fun cancel(ownerId: UUID) {
        pending.remove(ownerId)?.cancel()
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
        val requestedSlots = changedSlots.toSet()

        val job = BukkitCoroutine.launch(
            entity = entity,
            start = CoroutineStart.LAZY
        ) {
            val task = currentCoroutineContext().job
            try {
                // 追加受影响的槽位
                session.dirtyEquipmentSlots.addAll(requestedSlots)
                pending.put(ownerId, task)?.cancel()
                if (refreshDelay > 0) delayTicks(refreshDelay)

                if (AssiyaSessionRegistry[ownerId] !== session || entity is Player && !entity.isOnline) {
                    result.complete(session.attribute.snapshot)
                    return@launch
                }

                readAndSubmit(entity, session).whenComplete { snapshot, cause ->
                    if (cause == null) result.complete(snapshot) else result.completeExceptionally(cause)
                }
            } catch (e: CancellationException) {
                result.completeExceptionally(e)
                throw e
            } catch (e: Throwable) {
                logEx(e, "Failed to refresh equipment for $ownerId")
                result.completeExceptionally(e)
            } finally {
                pending.remove(ownerId, task)
            }
        }

        job.invokeOnCompletion { cause ->
            if (cause != null) {
                result.completeExceptionally(cause)
            }
            pending.remove(ownerId, job)
        }
        job.start()
        return result
    }

    private suspend fun readAndSubmit(
        entity: LivingEntity,
        session: AssiyaSession
    ): CompletableFuture<AttributeEngineSnapshot> {
        val priorities = Config.global.EQUIPMENT_SOURCE_PRIORITY
        val changedSlots = session.dirtyEquipmentSlots.toHashSet()
        val equipment = entity.equipment
        val items = BukkitEquipmentSlot.entries.associateWith { slot ->
            slot.getSlotItem(equipment)
        }

        // 重新解析变动槽位里的新物品
        val updates = withAsync {
            changedSlots.associateWith { slot ->
                val parts = ItemReaderRegistry.read(items.getValue(slot))
                AssiyaAPI.parseParts(parts)
            }
        }

        currentCoroutineContext().ensureActive()
        if (AssiyaSessionRegistry[session.ownerUUID] !== session || entity is Player && !entity.isOnline) {
            return CompletableFuture.completedFuture(session.attribute.snapshot)
        }

        // 塞进缓存
        session.parsedEquipment.putAll(updates)
        // 更新缓存之后再清理变动的槽位
        // 这样频繁触发的事件会一直保留到最后一次解析成功
        session.dirtyEquipmentSlots.removeAll(changedSlots)

        val parsedSources = BukkitEquipmentSlot.entries.associate { slot ->
            slot.sourceId to session.parsedEquipment.getValue(slot)
        }

        // 条件判断结果
        val conditionResults = linkedMapOf<String, BooleanArray>()
        for ((slot, item) in items) {
            val sourceId = slot.sourceId
            val parsed = parsedSources.getValue(sourceId)
            val context = ConditionContextImpl(equipmentSlot = slot, itemStack = item, sourceId = sourceId)
            currentCoroutineContext().ensureActive()
            conditionResults[sourceId] = parsed.evaluateConditions {
                ConditionRegistry.eval(entity, it, context)
            }
        }

        // 满足条件/无条件的可用属性结果
        return withAsync {
            val results = arrayListOf<AttributeSourcePatch>()
            for (slot in BukkitEquipmentSlot.entries) {
                val sourceId = slot.sourceId
                val parsed = parsedSources.getValue(sourceId)
                currentCoroutineContext().ensureActive()

                // 如果物品没有可解析的 part
                // 那么 resolve 的属性结果也会是一个空 Map
                // 搓个无内容 patch 覆盖掉旧装备给的属性
                results += AttributeSourcePatch(
                    sourceId = sourceId,
                    priority = priorities.getValue(slot),
                    lifeCycle = AttributeSourceLifecycle.Stable,
                    attributes = parsed.resolve(conditionResults.getValue(sourceId))
                )
            }
            currentCoroutineContext().ensureActive()
            if (AssiyaSessionRegistry[session.ownerUUID] !== session) {
                return@withAsync CompletableFuture.completedFuture(session.attribute.snapshot)
            }

            AssiyaAPI.addAttribute(session, triggerEvent = true, *results.toTypedArray())
        }
    }
}
