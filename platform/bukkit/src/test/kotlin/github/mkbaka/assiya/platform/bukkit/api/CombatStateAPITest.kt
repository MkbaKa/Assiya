package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import github.mkbaka.assiya.platform.bukkit.internal.registry.registerSession
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

class CombatStateAPITest {

    @Test
    fun delayedHitCannotFollowAReusedSessionToTheNextLogin() {
        val original = entity(UUID.randomUUID())
        val reconnected = entity(original.uniqueId)
        val session = registerSession(original)
        try {
            assertSame(session, session.currentFor(original))
            session.unbindOwner(original)
            assertNull(session.currentFor(original))
            session.bindOwner(reconnected)
            assertNull(session.currentFor(original))
            assertNull(AssiyaAPI.getSessionOrCreate(original, withAttribute = false).currentFor(original))
            assertSame(reconnected, session.owner)
            assertSame(session, session.currentFor(reconnected))
        } finally {
            session.unbindOwner(original)
            session.unbindOwner(reconnected)
            AssiyaSessionRegistry.remove(session)
            session.close()
        }
    }

    @Test
    fun delayedHitWithAnInvalidSessionDoesNotCreateOrUseAReplacement() {
        val owner = entity(UUID.randomUUID())
        val previous = registerSession(owner)
        AssiyaSessionRegistry.remove(previous)
        try {
            assertNull(previous.currentFor(owner))
            assertNull(AssiyaAPI.getSession(owner))
            val replacement = registerSession(owner)
            assertNull(previous.currentFor(owner))
            assertSame(replacement, replacement.currentFor(owner))
        } finally {
            previous.unbindOwner(owner)
            previous.close()
            AssiyaAPI.getSession(owner)?.let { session ->
                session.unbindOwner(owner)
                AssiyaSessionRegistry.remove(session)
                session.close()
            }
        }
    }

    private fun entity(id: UUID): Entity {
        return Proxy.newProxyInstance(Entity::class.java.classLoader, arrayOf(Entity::class.java)) { _, method, _ ->
            if (method.name == "getUniqueId") id else error("Unexpected entity call: $method")
        } as Entity
    }

}
