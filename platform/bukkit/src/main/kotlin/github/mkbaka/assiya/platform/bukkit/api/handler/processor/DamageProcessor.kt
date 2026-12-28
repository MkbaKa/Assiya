package github.mkbaka.assiya.platform.bukkit.api.handler.processor

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.handler.ForkableComponent
import github.mkbaka.assiya.common.handler.ProcessorComponent
import github.mkbaka.assiya.common.handler.ProcessorComponentBuilder
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.internal.config.FormulaManager
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.component.*
import github.mkbaka.assiya.platform.bukkit.internal.registry.HandlerRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.HandlerRegistry.Subscriber
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile
import java.util.function.Consumer

/**
 * 一次伤害处理的过程
 * 可以通过 [HandlerRegistry.select] 提前筛出允许执行的 subscriber
 */
class DamageProcessor(
    components: Map<ProcessorComponent.Key<*>, ProcessorComponent>,
    val subscribers: List<Subscriber>? = null
) : BukkitProcessor {

    private val formulas = FormulaManager.current()

    // 只索引工厂自己构造的副本。通过公开构造器传入的表和外部已取得的表均可变。
    private val table = components
    private var hot: Hot? = null
    override val components: Map<ProcessorComponent.Key<*>, ProcessorComponent>
        get() {
            hot = null
            return table
        }

    private class Hot(table: Map<ProcessorComponent.Key<*>, ProcessorComponent>) {
        val cancel = table[CancellableComponent]
        val cancelledAttributes = table[CancellableAttributeComponent]
        val attacker = table[TriggerComponent]
        val target = table[TargetComponent]
        val damage = table[DamageMultipleComponent]
        val callbacks = table[CallbackComponent]
    }

    @Suppress("UNCHECKED_CAST")
    override fun <C : ProcessorComponent> get(key: ProcessorComponent.Key<C>): C? {
        val slots = hot ?: return table[key] as C?
        return when {
            key === CancellableComponent -> slots.cancel
            key === CancellableAttributeComponent -> slots.cancelledAttributes
            key === TriggerComponent -> slots.attacker
            key === TargetComponent -> slots.target
            key === DamageMultipleComponent -> slots.damage
            key === CallbackComponent -> slots.callbacks
            else -> table[key]
        } as C?
    }

    override fun formula(id: String, variables: Map<String, Any?>): Double {
        val formula = formulas[id] ?: throw IllegalArgumentException("Unknown formula $id")
        return formula.invoke(variables::get)
    }

    constructor(pcb: Consumer<ProcessorComponentBuilder>) : this(
        ProcessorComponentBuilder().apply(pcb::accept).build()
    )

    constructor(
        subscribers: List<Subscriber>?,
        pcb: Consumer<ProcessorComponentBuilder>
    ) : this(
        ProcessorComponentBuilder().apply(pcb::accept).build(),
        subscribers
    )

    override fun process() {
        val selected = subscribers
        if (selected == null) {
            HandlerRegistry.publish("damage", this)
        } else {
            HandlerRegistry.publish(selected, this)
        }
        this[CallbackComponent]?.invoke(this)
    }

    /**
     * 基于当前组件数据创建新的 BukkitProcessor
     *
     * 只有实现 [ForkableComponent] 接口的才参与创建
     */
    @JvmOverloads
    fun fork(builder: Consumer<ProcessorComponentBuilder>? = null): DamageProcessor {
        val pcb = ProcessorComponentBuilder()

        for (component in table.values) {
            val forkable = component as? ForkableComponent<*> ?: continue
            pcb += forkable.fork()
        }

        builder?.accept(pcb)

        return DamageProcessor(pcb.build(), subscribers)
    }

    companion object {

        @JvmStatic
        fun of(
            attacker: Entity,
            defender: LivingEntity,
            builder: Consumer<ProcessorComponentBuilder>?
        ): DamageProcessor {
            return ofSnapshot(attacker, defender, builder = builder)
        }

        @JvmStatic
        @JvmOverloads
        fun ofSnapshot(
            attacker: Entity,
            defender: LivingEntity,
            subscribers: List<Subscriber>? = null,
            attackerSnapshot: AttributeEngineSnapshot = AssiyaAPI.getSnapshot(attacker),
            defenderSnapshot: AttributeEngineSnapshot = AssiyaAPI.getSnapshot(defender),
            builder: Consumer<ProcessorComponentBuilder>? = null
        ): DamageProcessor {
            val pcb = BukkitProcessor.defaults()
            pcb += TriggerComponent(attacker, attackerSnapshot)
            pcb += TargetDefaultComponent(defender, defenderSnapshot)
            pcb += DamageMultipleComponent()
            builder?.accept(pcb)
            return DamageProcessor(pcb.build(), subscribers).also { it.hot = Hot(it.table) }
        }

        @JvmStatic
        fun ofProjectile(
            projectile: Projectile,
            defender: LivingEntity,
            shooter: Entity,
            force: Float,
            builder: Consumer<ProcessorComponentBuilder>?
        ): DamageProcessor {
            val launch = AssiyaAPI.getSession(projectile)?.getMetadata<AttributeEngineSnapshot>("assiya:launch")
            return ofSnapshot(projectile, defender, attackerSnapshot = launch ?: AssiyaAPI.getSnapshot(projectile)) { pcb ->
                pcb += ProjectileComponent(
                    TriggerComponent(shooter, AssiyaAPI.getSnapshot(shooter)),
                    pcb[TriggerComponent]!!,
                    force
                )
                builder?.accept(pcb)
            }
        }

        @JvmStatic
        @JvmOverloads
        fun ofLazyTarget(
            attacker: Entity,
            subscribers: List<Subscriber>? = null,
            attackerSnapshot: AttributeEngineSnapshot = AssiyaAPI.getSnapshot(attacker),
            builder: Consumer<ProcessorComponentBuilder>? = null
        ): DamageProcessor {
            val pcb = BukkitProcessor.defaults()
            pcb += TriggerComponent(attacker, attackerSnapshot)
            pcb += TargetLazyComponent()
            pcb += DamageMultipleComponent()
            builder?.accept(pcb)
            return DamageProcessor(pcb.build(), subscribers)
        }

    }

}
