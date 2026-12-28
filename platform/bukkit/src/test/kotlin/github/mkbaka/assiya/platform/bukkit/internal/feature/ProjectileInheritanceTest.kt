package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import github.mkbaka.assiya.platform.bukkit.api.session.AttributeSession
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.registerSession
import kotlinx.coroutines.CompletableDeferred
import org.bukkit.entity.Projectile
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProjectileInheritanceTest {

    private val launch = snapshot(AttributeSession.DEFAULT_SOURCE)
    private val own = snapshot("arrow")

    @Test
    fun multipleHitsUsePendingUntilPublicationAndClearingDoesNotRestoreIt() = withProjectile { arrow, session ->
        ProjectileInheritance.inherit(session, launch)
        repeat(2) { assertSame(launch, ProjectileInheritance.projectileSnapshot(arrow)) }
        current = own
        assertSame(own, ProjectileInheritance.projectileSnapshot(arrow))
        current = launch
        replies.single().complete(current)
        assertTrue(session.metadata.isEmpty())
        current = AttributeEngineSnapshot.EMPTY
        assertSame(current, ProjectileInheritance.projectileSnapshot(arrow))
    }

    @Test
    fun olderCompletionCannotRemoveAnotherRegistrationOfTheSameSnapshot() = withProjectile { arrow, session ->
        ProjectileInheritance.inherit(session, launch)
        ProjectileInheritance.inherit(session, launch)
        replies.first().complete(launch)
        assertSame(launch, ProjectileInheritance.projectileSnapshot(arrow))
        replies.last().completeExceptionally(IllegalStateException("rejected"))
        assertTrue(session.metadata.isEmpty())
        assertSame(AttributeEngineSnapshot.EMPTY, ProjectileInheritance.projectileSnapshot(arrow))
    }

    @Test
    fun publicationBetweenFirstReadAndPendingLookupIsVisible() = withProjectile { arrow, session ->
        ProjectileInheritance.inherit(session, launch)
        afterRead = {
            current = own
            replies.single().complete(current)
        }
        assertSame(own, ProjectileInheritance.projectileSnapshot(arrow))
        assertEquals(2, reads)
    }

    @Test
    fun shooterReadUsesOnlyTheRegisteredOwnerAndItsPublishedSnapshot() = withProjectile { owner, session ->
        current = own
        assertSame(own, ProjectileInheritance.shooterSnapshot(owner))
        session.unbindOwner(owner)
        assertSame(AttributeEngineSnapshot.EMPTY, ProjectileInheritance.shooterSnapshot(owner))
        assertEquals(1, reads)
    }

    @Test
    fun refreshingNonLivingOwnerNeverRemovesInheritedDefaultSource() = withProjectile { _, session ->
        current = launch
        session.attribute.refreshDefaultAttributes()
        session.refresh()
        assertSame(launch, session.attribute.snapshot)
        assertTrue(replies.isEmpty())
    }

    private fun snapshot(sourceId: String) = AttributeEngineSnapshot(
        emptyMap(), mapOf(sourceId to AttributeSourceInfo(sourceId, 80, 1L, emptyMap()))
    )

    private fun withProjectile(block: PendingEngine.(Projectile, AssiyaSession) -> Unit) {
        val id = UUID.randomUUID()
        val type = Projectile::class.java
        val arrow = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            if (method.name == "getUniqueId") id else error("Unexpected projectile call: $method")
        } as Projectile
        val session = registerSession(arrow)
        val engine = PendingEngine()
        try {
            session.installAttribute(engine)
            engine.block(arrow, session)
        } finally {
            session.unbindOwner(arrow)
            AssiyaSessionRegistry.remove(session)
            session.close()
        }
    }

    private class PendingEngine : AttributeEngine {
        var current = AttributeEngineSnapshot.EMPTY
        val replies = mutableListOf<CompletableDeferred<AttributeEngineSnapshot>>()
        var reads = 0
        var afterRead: (() -> Unit)? = null

        override fun snapshot(): AttributeEngineSnapshot {
            reads++
            return current.also { afterRead?.invoke() }
        }

        override fun push(vararg action: AttributeEngineAction) {
            val refresh = action.last() as AttributeEngineAction.Refresh
            check(!refresh.triggerEvent)
            replies += checkNotNull(refresh.reply)
        }

        override fun close() = Unit
    }
}
