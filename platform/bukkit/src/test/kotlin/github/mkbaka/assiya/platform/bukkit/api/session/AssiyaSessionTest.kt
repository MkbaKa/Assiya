package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AssiyaSessionTest {

    @Test
    fun readingAnUnregisteredOwnerDoesNotCreateASession() {
        val owner = entity()
        assertNull(AssiyaAPI.getSession(owner))
        assertSame(AttributeEngineSnapshot.EMPTY, AssiyaAPI.getSnapshot(owner))
        assertNull(AssiyaAPI.getSession(owner.uniqueId))
    }

    @Test
    fun concurrentAttributeClosesOnlyCloseTheEngineOnce() {
        val owner = entity()
        val engine = RecordingEngine()
        val attribute = AttributeSession(AssiyaSession(owner), engine)
        race { attribute.close() }
        attribute.close()
        assertTrue(attribute.isClosed)
        assertEquals(1, engine.closes.get())
    }

    @Test
    fun reconnectInvalidatesThePreviousOwnerAndIgnoresItsLateUnbind() {
        val previous = entity()
        val current = entity(previous.uniqueId)
        val session = AssiyaSession(previous)
        assertSame(previous, session.owner)
        session.unbindOwner(previous)
        assertNull(session.owner)

        session.bindOwner(current)
        session.unbindOwner(previous)
        assertSame(current, session.owner)

        session.unbindOwner(current)
        session.close()
        session.bindOwner(current)
        assertNull(session.owner)
    }

    @Test
    fun closingTheAttributeSessionInvalidatesItWhileTheOwnerIsStillBound() {
        val owner = entity()
        val session = AssiyaSession(owner)
        val engine = RecordingEngine()
        val attribute = AttributeSession(session, engine)
        assertTrue(attribute.isActiveFor(owner))
        attribute.close()
        assertSame(owner, session.owner)
        assertFalse(attribute.isActiveFor(owner))
        session.unbindOwner(owner)
        session.close()
        assertEquals(1, engine.closes.get())
    }

    @Test
    fun aDifferentOwnerCannotTakeOverADetachedSession() {
        val owner = entity()
        val session = AssiyaSession(owner)
        session.unbindOwner(owner)
        assertFailsWith<IllegalArgumentException> { session.bindOwner(entity()) }
        assertNull(session.owner)
        session.bindOwner(owner)
        assertSame(owner, session.owner)
        session.unbindOwner(owner)
        session.close()
    }

    private fun entity(id: UUID = UUID.randomUUID()): Entity {
        return Proxy.newProxyInstance(Entity::class.java.classLoader, arrayOf(Entity::class.java)) { _, method, _ ->
            when (method.name) {
                "getUniqueId" -> id
                "toString" -> id.toString()
                else -> error("Unexpected entity call: $method")
            }
        } as Entity
    }

    private fun race(action: () -> Unit) {
        val start = CyclicBarrier(2)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val tasks = List(2) {
                executor.submit {
                    start.await(5, TimeUnit.SECONDS)
                    action()
                }
            }
            for (task in tasks) task.get(5, TimeUnit.SECONDS)
        } finally {
            executor.shutdownNow()
        }
    }

    private class RecordingEngine : AttributeEngine {
        val closes = AtomicInteger()

        override fun push(vararg action: AttributeEngineAction) = error("Unexpected engine action")

        override fun snapshot() = AttributeEngineSnapshot.EMPTY

        override fun close() {
            closes.incrementAndGet()
        }
    }
}
