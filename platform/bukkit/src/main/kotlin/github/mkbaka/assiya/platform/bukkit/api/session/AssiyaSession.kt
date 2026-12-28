package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.common.parser.AttributeParsedSource
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.platform.bukkit.api.cooldown.Cooldown
import github.mkbaka.assiya.platform.bukkit.api.counter.CounterStore
import github.mkbaka.assiya.platform.bukkit.api.event.AttributeSessionInitEvent
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.equipment.EquipmentPipeline
import github.mkbaka.assiya.platform.bukkit.internal.equipment.slot.BukkitEquipmentSlot
import github.mkbaka.assiya.platform.bukkit.internal.feature.BukkitAttributeEngine
import github.mkbaka.assiya.platform.bukkit.internal.util.EventUtils.call
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.lang.ref.WeakReference
import java.util.EnumMap
import java.util.EnumSet
import java.util.concurrent.ConcurrentHashMap

class AssiyaSession(
    entity: Entity
) {

    @Volatile
    private var ownerReference = WeakReference(entity)

    val owner: Entity?
        get() = ownerReference.get()

    val ownerUUID = entity.uniqueId

    val combatState: CombatState? = if (entity is Player) CombatState(this) else null

    @Volatile lateinit var attribute: AttributeSession
    @Volatile private var closed = false
    private var equipmentTicket: AttributeEngineAction.Ticket? = null

    @Synchronized internal fun nextEquipmentTicket(): AttributeEngineAction.Ticket {
        check(!closed) { "Session is closed" }
        equipmentTicket?.invalidate()
        return AttributeEngineAction.Ticket().also { equipmentTicket = it }
    }
    val hasAttribute: Boolean get() = this::attribute.isInitialized

    val damageMetaStack = DamageMetaStack()
    val damageProcessorStack = DamageProcessorStack()

    val cooldown = Cooldown()
    val counter = CounterStore()

    val metadata = ConcurrentHashMap<String, Any>()

    internal val dirtyEquipmentSlots = EnumSet.allOf(BukkitEquipmentSlot::class.java)
    internal val parsedEquipment = EnumMap<BukkitEquipmentSlot, AttributeParsedSource>(BukkitEquipmentSlot::class.java)

    @JvmOverloads
    fun initAttribute(engine: BukkitAttributeEngine, refreshEquipment: Boolean = true) {
        val entity = synchronized(this) {
            val current = owner
            if (closed || current == null || hasAttribute) {
                engine.close()
                return
            }
            attribute = AttributeSession(this, engine)
            current
        }
        attribute.refreshDefaultAttributes()

        if (refreshEquipment && entity is LivingEntity) {
            EquipmentPipeline.refresh(entity)
        }

        AttributeSessionInitEvent(attribute, entity).call()
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> getMetadata(key: String): T? {
        return metadata[key] as? T
    }

    fun refresh() {
        if (hasAttribute) attribute.refreshDefaultAttributes()
    }

    fun close() {
        val entity = synchronized(this) {
            if (closed) return
            closed = true
            equipmentTicket?.invalidate()
            owner.also { ownerReference.clear() }
        }
        cooldown.clear()
        counter.clear()
        if (entity != null) {
            EquipmentPipeline.cancel(ownerUUID)
            BukkitCoroutine.launch(entity) {
                combatState?.leave()
                clearEquipment()
            }
        } else {
            clearEquipment()
        }
        if (this::attribute.isInitialized) {
            attribute.close()
        }
    }

    @Synchronized internal fun bindOwner(entity: Entity) {
        require(entity.uniqueId == ownerUUID) { "The entity does not belong to this session" }
        if (closed) return
        if (owner !== entity) equipmentTicket?.invalidate()
        ownerReference = WeakReference(entity)
    }

    @Synchronized internal fun unbindOwner(entity: Entity) {
        if (ownerReference.get() === entity) {
            equipmentTicket?.invalidate()
            ownerReference.clear()
        }
    }

    private fun clearEquipment() {
        dirtyEquipmentSlots.clear()
        parsedEquipment.clear()
    }

}
