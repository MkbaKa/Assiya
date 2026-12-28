package scripts.handler

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.handler.ProcessorComponentBuilder
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CancellableComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerByEventComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.DamageProcessor
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.api.session.DamageProcessorStack
import github.mkbaka.assiya.platform.bukkit.internal.config.Config
import github.mkbaka.assiya.platform.bukkit.internal.equipment.EquipmentPipeline
import github.mkbaka.assiya.platform.bukkit.internal.script.tools.ScriptListener
import groovy.transform.CompileStatic
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Projectile
import org.bukkit.event.EventPriority
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.entity.ProjectileLaunchEvent
import org.bukkit.projectiles.ProjectileSource
import java.util.function.Consumer

@CompileStatic
class Damage implements Consumer<EntityDamageByEntityEvent> {

    private static final String FORCE_METADATA_KEY = "assiya:force"

    static void onEnable() {
        ScriptListener.create(ProjectileLaunchEvent)
                .setEventPriority(EventPriority.HIGHEST)
                .setIgnoreCancelled(true)
                .setHandler { ProjectileLaunchEvent event ->
                    Projectile projectile = event.entity
                    ProjectileSource shooter = projectile.shooter
                    if (!(shooter instanceof LivingEntity)) return

                    if (!EquipmentPipeline.beforeCombat((LivingEntity) shooter)) {
                        event.cancelled = true
                        return
                    }
                    AssiyaSession session = AssiyaAPI.getSessionOrCreate(projectile)
                    AttributeEngineSnapshot shooterSnapshot = AssiyaAPI.getSnapshot((LivingEntity) shooter)

                    session.metadata.put("assiya:launch", shooterSnapshot)
                    AssiyaAPI.addAttributeSnapshot(session, shooterSnapshot).whenComplete { snapshot, error ->
                        if (error == null) session.metadata.remove("assiya:launch", shooterSnapshot)
                    }
                }
                .register()

        ScriptListener.create(EntityShootBowEvent)
                .setEventPriority(EventPriority.HIGHEST)
                .setIgnoreCancelled(true)
                .setHandler { EntityShootBowEvent event ->
                    AssiyaAPI.getSessionOrCreate(event.projectile, false).metadata.put(FORCE_METADATA_KEY, event.force)
                }
                .register()

        ScriptListener.create(EntityDamageByEntityEvent)
                .setEventPriority(EventPriority.NORMAL)
                .setIgnoreCancelled(true)
                .setHandler(new Damage())
                .register()

        ScriptListener.create(EntityDamageByEntityEvent)
                .setEventPriority(EventPriority.MONITOR)
                .setIgnoreCancelled(false)
                .setHandler(new Cleanup())
                .register()
    }

    private static final class Cleanup implements Consumer<EntityDamageByEntityEvent> {
        @Override
        void accept(EntityDamageByEntityEvent event) {
            DamageProcessorStack stack = AssiyaAPI.getSession(event.damager)?.damageProcessorStack
            if (stack == null) return
            DamageProcessor processor = stack.current
            TriggerByEventComponent component = processor?.get(TriggerByEventComponent.@Key)
            if (component != null && component.event.is(event)) stack.pop()
        }
    }

    private static final class Setup implements Consumer<ProcessorComponentBuilder> {
        final EntityDamageByEntityEvent event
        final double vanilla
        final Float force

        Setup(EntityDamageByEntityEvent event, double vanilla, Float force) {
            this.event = event
            this.vanilla = vanilla
            this.force = force
        }

        @Override
        void accept(ProcessorComponentBuilder builder) {
            builder.add(force == null ? new TriggerByEventComponent(event) : new TriggerByEventComponent(event, force))
            builder.get(DamageMultipleComponent.@Key).setDamage('vanilla', vanilla)
        }
    }

    @Override
    void accept(EntityDamageByEntityEvent event) {
        handle(event)
    }

    private static void handle(EntityDamageByEntityEvent event) {
        // 不处理自定义伤害
        if (event.cause == EntityDamageEvent.DamageCause.CUSTOM) return

        // 不处理展示框之类的非生物实体
        if (!(event.entity instanceof LivingEntity)) return

        AssiyaSession assiyaSession = AssiyaAPI.getSession(event.damager)

        // 避免递归
        if (assiyaSession?.damageMetaStack?.current != null) return

        LivingEntity defender = (LivingEntity) event.entity
        if (!EquipmentPipeline.beforeCombat(defender) ||
                (event.damager instanceof LivingEntity && !EquipmentPipeline.beforeCombat((LivingEntity) event.damager))) {
            // 较早的写入仍在执行时，不阻塞所属线程，也不使用旧装备结算。
            event.cancelled = true
            return
        }
        double vanillaDamage = Config.global.VANILLA_DAMAGE ? event.finalDamage : 0.0d
        DamageProcessor processor

        /**
         * 远程伤害以实际造成伤害的抛射物为 attacker
         * 如果要获取发射者 应使用 [github.mkbaka.assiya.platform.bukkit.api.handler.component.ProjectileComponent.shooter]
         * 取对应 TriggerComponent 实例
         */
        if (event.cause == EntityDamageEvent.DamageCause.PROJECTILE && event.damager instanceof Projectile) {
            Projectile projectile = (Projectile) event.damager
            ProjectileSource shooter = projectile.shooter
            if (!(shooter instanceof LivingEntity)) return

            // 取发射时的蓄力力度
            // 若不存在则默认 1.0
            Float force = assiyaSession?.getMetadata(FORCE_METADATA_KEY)
            if (force == null) force = 1.0f

            processor = DamageProcessor.ofProjectile(
                    projectile, defender, shooter as LivingEntity, force, new Setup(event, vanillaDamage, force)
            )
        } else {
            // 正常攻击伤害
            if (!(event.damager instanceof LivingEntity)) return

            LivingEntity attacker = (LivingEntity) event.damager
            processor = DamageProcessor.of(attacker, defender, new Setup(event, vanillaDamage, null))
        }

        // 由普通攻击触发的 processor 保留到 MONITOR 再清理
        // 这样就可以在 mm 的受伤触发技能里判断本次伤害的信息了
        // 因为他用的是 HIGHEST
        assiyaSession?.damageProcessorStack?.push(processor)
        try {
            processor.process()
        } catch (Throwable exception) {
            assiyaSession?.damageProcessorStack?.pop()
            throw exception
        }

        // 事件同步 processor 的取消状态
        CancellableComponent cancellable = processor.get(CancellableComponent.@Key)
        if (cancellable != null && cancellable.isCancelled()) {
            event.cancelled = true
            return
        }

        // 应用伤害
        event.damage = processor.getComponent(DamageMultipleComponent.@Key).totalDamage
    }

}
