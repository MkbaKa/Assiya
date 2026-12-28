package github.mkbaka.assiya.platform.bukkit.api.handler.processor

import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CancellableComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.DamageMultipleComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TargetComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TargetLazyComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import org.bukkit.entity.LivingEntity
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class DamageProcessorTest {

    @Test
    fun snapshotFactoryLetsBuilderOverrideDefaultsAfterInstallingDamageComponents() {
        val attacker = entity()
        val target = entity()
        val snapshot = AttributeEngineSnapshot.EMPTY
        val cancellation = CancellableComponent(true)
        val processor = DamageProcessor.ofSnapshot(attacker, target, emptyList(), snapshot, snapshot) { builder ->
            assertSame(attacker, builder[TriggerComponent]?.entity)
            assertSame(target, builder[TargetComponent]?.entity)
            assertNotNull(builder[CallbackComponent])
            builder += cancellation
            builder[DamageMultipleComponent]!!.setDamage("vanilla", 8.0)
        }

        assertSame(cancellation, processor[CancellableComponent])
        assertEquals(8.0, processor[DamageMultipleComponent]?.totalDamage)
        assertEquals(emptyList(), processor.subscribers)
    }

    @Test
    fun lazyTargetKeepsIndependentDefaultsAndBuilderRemovals() {
        val attacker = entity()
        val snapshot = AttributeEngineSnapshot.EMPTY
        val first = DamageProcessor.ofLazyTarget(attacker, attackerSnapshot = snapshot) { builder ->
            assertIs<TargetLazyComponent>(builder[TargetComponent])
            builder.remove(CallbackComponent)
        }
        val second = DamageProcessor.ofLazyTarget(attacker, attackerSnapshot = snapshot)
        assertNull(first[CallbackComponent])
        assertNotNull(second[CallbackComponent])
        assertNull(second.subscribers)
    }

    private fun entity(): LivingEntity {
        val type = LivingEntity::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            error("Unexpected entity call: $method")
        } as LivingEntity
    }
}
