package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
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
        val session = AssiyaSessionRegistry.getOrCreate(original) { _, _ -> }
        try {
            assertSame(session, CombatStateAPI.combatSession(original, session))
            session.unbindOwner(original)
            assertNull(CombatStateAPI.combatSession(original, session))
            session.bindOwner(reconnected)
            assertNull(CombatStateAPI.combatSession(original, session))
            assertNull(CombatStateAPI.combatSession(original))
            assertSame(session, CombatStateAPI.combatSession(reconnected))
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
        val previous = AssiyaSessionRegistry.getOrCreate(owner) { _, _ -> }
        AssiyaSessionRegistry.remove(previous)
        try {
            assertNull(CombatStateAPI.combatSession(owner, previous))
            assertNull(AssiyaAPI.getSession(owner))
            val replacement = AssiyaSessionRegistry.getOrCreate(owner) { _, _ -> }
            assertNull(CombatStateAPI.combatSession(owner, previous))
            assertSame(replacement, CombatStateAPI.combatSession(owner, replacement))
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
