package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.api.session.AttributeSession
import org.bukkit.entity.Projectile
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertSame

class ProjectileInheritanceTest {

    @Test
    fun unregisteredEntitiesHaveNoPublishedOrPendingSnapshot() {
        val arrow = projectile()
        assertSame(AttributeEngineSnapshot.EMPTY, ProjectileInheritance.projectileSnapshot(arrow))
        assertSame(AttributeEngineSnapshot.EMPTY, ProjectileInheritance.shooterSnapshot(arrow))
    }

    @Test
    fun refreshingNonLivingOwnerNeverRemovesInheritedDefaultSource() {
        val arrow = projectile()
        val session = AssiyaSession(arrow)
        val launch = snapshot(AttributeSession.DEFAULT_SOURCE)
        val engine = object : AttributeEngine {
            override fun snapshot() = launch
            override fun push(vararg action: AttributeEngineAction) = error("Unexpected projectile update")
            override fun close() = Unit
        }
        AttributeSession(session, engine).use { attribute ->
            attribute.refreshDefaultAttributes()
            assertSame(arrow, session.owner)
            assertSame(launch, attribute.snapshot)
        }
    }

    private fun snapshot(sourceId: String) = AttributeEngineSnapshot(
        emptyMap(), mapOf(sourceId to AttributeSourceInfo(sourceId, 80, 1L, emptyMap()))
    )

    private fun projectile(): Projectile {
        val id = UUID.randomUUID()
        val type = Projectile::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            if (method.name == "getUniqueId") id else error("Unexpected projectile call: $method")
        } as Projectile
    }

}
