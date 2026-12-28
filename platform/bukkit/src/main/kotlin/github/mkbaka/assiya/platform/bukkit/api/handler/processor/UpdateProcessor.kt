package github.mkbaka.assiya.platform.bukkit.api.handler.processor

import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.handler.ProcessorComponent
import github.mkbaka.assiya.common.handler.ProcessorComponentBuilder
import github.mkbaka.assiya.platform.bukkit.api.handler.AttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.DefaultAttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.registry.HandlerRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import kotlinx.coroutines.CoroutineScope
import org.bukkit.entity.Entity
import java.util.function.Consumer

class UpdateProcessor(
    override val components: Map<ProcessorComponent.Key<*>, ProcessorComponent>,
    val session: AssiyaSession,
    val context: AttributeUpdateContext,
    attribute: AttributeContainer = DefaultAttributeContainer(context)
) : BukkitProcessor, AttributeContainer by attribute {

    constructor(
        session: AssiyaSession,
        context: AttributeUpdateContext,
        pcb: Consumer<ProcessorComponentBuilder>
    ) : this(
        ProcessorComponentBuilder().apply(pcb::accept).build(),
        session,
        context
    )

    override fun process() {
        HandlerRegistry.publish(HandlerRegistry.select("update") { !isVanillaEffect(it) }, this)
        this[CallbackComponent]?.invoke(this)
    }

    private var effectSnapshot: AttributeEngineSnapshot? = null
    private var effectId: String? = null

    fun <E : Entity> launch(entity: E, action: Consumer<E>) = BukkitCoroutine.launch(entity) {
        val id = effectId
        if (id != null && (session.owner !== entity || session.attribute.isClosed ||
            AssiyaSessionRegistry[session.ownerUUID] !== session ||
            session.attribute.snapshot[id] !== effectSnapshot?.get(id))) return@launch
        action.accept(entity)
    }

    fun launch(entity: Entity, block: suspend CoroutineScope.() -> Unit) = BukkitCoroutine.launch(entity, block = block)

    companion object {
        private fun isVanillaEffect(subscriber: HandlerRegistry.Subscriber): Boolean =
            subscriber.settings.handler == "attribute/health" || subscriber.settings.handler == "attribute/moving"

        // 只重放两个原版修饰符处理器，不派发公开更新事件或重复其他更新脚本。
        internal fun applyEffects(session: AssiyaSession, snapshot: AttributeEngineSnapshot, affected: Set<String>) {
            val owner = session.owner ?: return
            val effects = HandlerRegistry.select("update") { isVanillaEffect(it) && it.attributeId in affected }
            for (effect in effects) {
                val view = DefaultAttributeContainer(snapshot)
                val components = BukkitProcessor.defaults()
                components += TriggerComponent(owner, snapshot, view)
                val processor = UpdateProcessor(components.build(), session, AttributeUpdateContext(AttributeEngineState()), view)
                processor.effectSnapshot = snapshot
                processor.effectId = effect.attributeId
                HandlerRegistry.publish(listOf(effect), processor)
                processor[CallbackComponent]?.invoke(processor)
            }
        }

        @JvmStatic
        fun of(
            session: AssiyaSession,
            context: AttributeUpdateContext
        ): UpdateProcessor {
            return UpdateProcessor(session, context) { pcb ->
                pcb += BukkitProcessor.defaults()
                val entity = session.owner
                if (entity != null) {
                    pcb += TriggerComponent(
                        entity,
                        session.attribute.snapshot,
                        DefaultAttributeContainer(context)
                    )
                }
            }
        }

    }

}
