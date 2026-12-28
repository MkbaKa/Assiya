package github.mkbaka.assiya.platform.bukkit.api.handler.processor

import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.handler.ProcessorComponent
import github.mkbaka.assiya.common.handler.ProcessorComponentBuilder
import github.mkbaka.assiya.platform.bukkit.api.handler.AttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.DefaultAttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine
import github.mkbaka.assiya.platform.bukkit.internal.feature.BukkitUpdateContext
import github.mkbaka.assiya.platform.bukkit.internal.registry.HandlerRegistry
import kotlinx.coroutines.CoroutineScope
import org.bukkit.entity.Entity
import java.util.function.Consumer

class UpdateProcessor(
    override val components: Map<ProcessorComponent.Key<*>, ProcessorComponent>,
    val session: AssiyaSession,
    val context: AttributeUpdateContext,
    private val attribute: AttributeContainer = DefaultAttributeContainer(context)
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
        HandlerRegistry.publish("update", this)
        (context as? BukkitUpdateContext)?.bind(this)
    }

    // 保留本轮临时贡献, 用正式结果替换 Pre 草稿. 删除否决后也能读到仍然生效的来源.
    internal fun committed(snapshot: AttributeEngineSnapshot) {
        (attribute as? DefaultAttributeContainer)?.rebase(snapshot)
        this[TriggerComponent]?.rebase(snapshot, attribute)
        this[CallbackComponent]?.invoke(this)
    }

    fun <E : Entity> launch(entity: E, action: Consumer<E>) = BukkitCoroutine.launch(entity) {
        action.accept(entity)
    }

    fun launch(entity: Entity, block: suspend CoroutineScope.() -> Unit) = BukkitCoroutine.launch(entity, block = block)

    companion object {

        @JvmStatic
        fun of(
            session: AssiyaSession,
            context: AttributeUpdateContext
        ): UpdateProcessor {
            val attribute = DefaultAttributeContainer(context)
            val components = BukkitProcessor.defaults()
            val entity = session.owner
            if (entity != null) {
                components += TriggerComponent(entity, session.attribute.snapshot, attribute)
            }
            return UpdateProcessor(components.build(), session, context, attribute)
        }

    }

}
