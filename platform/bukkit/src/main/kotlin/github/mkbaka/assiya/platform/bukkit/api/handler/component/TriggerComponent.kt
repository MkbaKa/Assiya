package github.mkbaka.assiya.platform.bukkit.api.handler.component

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.handler.ProcessorComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.AttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.DefaultAttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.EntityProcessorComponent
import org.bukkit.entity.Entity

/**
 * 触发 processor 的来源
 *
 * @param [entity]
 * @param [snapshot]
 */
class TriggerComponent @JvmOverloads constructor(
    override val entity: Entity,
    snapshot: AttributeEngineSnapshot,
    private val attribute: AttributeContainer = DefaultAttributeContainer(snapshot)
) : ProcessorComponent, EntityProcessorComponent, AttributeContainer by attribute {

    override val key: ProcessorComponent.Key<*> = Key

    private val initialSnapshot = snapshot

    // 仅共享本轮更新容器的触发者跟随提交结果, 普通触发者沿用构造时的快照.
    override val snapshot: AttributeEngineSnapshot
        get() = (attribute as? DefaultAttributeContainer)?.committedSnapshot ?: initialSnapshot

    companion object Key : ProcessorComponent.Key<TriggerComponent>

}
