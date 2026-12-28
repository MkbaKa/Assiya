package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.parser.AttributeParsedSource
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
    private var ownerReference: WeakReference<Entity>? = WeakReference(entity)

    private var closed = false

    val owner: Entity?
        get() = ownerReference?.get()

    val ownerUUID = entity.uniqueId

    val combatState: CombatState? = if (entity is Player) CombatState(this) else null

    @Volatile
    lateinit var attribute: AttributeSession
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
        val entity = installAttribute(engine) ?: return
        val installed = attribute

        // 刷新可能同步执行脚本. 不在会话锁内回调, 后续步骤逐一核对原实体.
        if (!installed.isActiveFor(entity)) return
        installed.refreshDefaultAttributes(entity)

        if (refreshEquipment && entity is LivingEntity) {
            if (!installed.isActiveFor(entity)) return
            EquipmentPipeline.refresh(entity)
        }

        if (installed.isActiveFor(entity)) {
            AttributeSessionInitEvent(installed, entity).call()
        }
    }

    internal fun installAttribute(engine: AttributeEngine): Entity? {
        synchronized(this) {
            if (hasAttribute && attribute.uses(engine)) return null

            val entity = owner
            if (!closed && entity != null && !hasAttribute) {
                attribute = AttributeSession(this, engine)
                return entity
            }
        }
        engine.close()
        return null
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
            owner.also { ownerReference = null }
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
        if (hasAttribute) {
            attribute.close()
        }
    }

    @Synchronized
    internal fun bindOwner(entity: Entity) {
        require(entity.uniqueId == ownerUUID) { "The entity does not belong to this session" }
        if (closed) return
        ownerReference = WeakReference(entity)
    }

    @Synchronized
    internal fun unbindOwner(entity: Entity) {
        if (owner === entity) {
            ownerReference = null
        }
    }

    private fun clearEquipment() {
        dirtyEquipmentSlots.clear()
        parsedEquipment.clear()
    }

}
