package github.mkbaka.assiya.platform.bukkit.api.session

import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.platform.bukkit.api.AssiyaAPI
import github.mkbaka.assiya.platform.bukkit.internal.registry.AssiyaSessionRegistry
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AssiyaSessionTest {

    @Test
    fun creationPublishesOneSessionBeforeReentrantLookup() {
        val owner = entity()
        val created = AtomicInteger()
        try {
            val sessions = race { _ ->
                AssiyaSessionRegistry.getOrCreate(owner) { session, entity ->
                    created.incrementAndGet()
                    assertSame(owner, entity)
                    assertSame(session, AssiyaAPI.getSession(owner.uniqueId))
                    assertSame(session, AssiyaAPI.getSessionOrCreate(owner, withAttribute = false))
                    assertSame(AttributeEngineSnapshot.EMPTY, AssiyaAPI.getSnapshot(owner))
                }
            }
            assertEquals(1, created.get())
            assertSame(sessions.first(), sessions.last())
        } finally {
            AssiyaSessionRegistry[owner]?.let { session ->
                session.unbindOwner(owner)
                AssiyaSessionRegistry.remove(session)
                session.close()
            }
        }
    }

    @Test
    fun competingInstallsOnlyCloseTheUnusedEngine() {
        val owner = entity()
        val session = AssiyaSession(owner)
        val engines = listOf(RecordingEngine(), RecordingEngine())
        val results = race { index -> session.installAttribute(engines[index]) }
        val installed = results.indices.single { results[it] === owner }
        assertEquals(1, engines[1 - installed].closes.get())
        assertNull(session.installAttribute(engines[installed]))
        assertEquals(0, engines[installed].closes.get())

        session.unbindOwner(owner)
        race { index -> if (index == 0) session.close() else session.attribute.close() }
        session.close()
        assertNull(session.installAttribute(engines[installed]))
        assertEquals(1, engines[installed].closes.get())
    }

    @Test
    fun reconnectRetainsAttributesButInvalidatesThePreviousOwner() {
        val previous = entity()
        val current = entity(previous.uniqueId)
        val session = AssiyaSession(previous)
        val engine = RecordingEngine()
        assertSame(previous, session.installAttribute(engine))
        val attribute = session.attribute
        assertTrue(attribute.isActiveFor(previous))

        session.unbindOwner(previous)
        assertFalse(attribute.isActiveFor(previous))
        assertNull(session.installAttribute(engine))
        assertEquals(0, engine.closes.get())

        session.bindOwner(current)
        session.unbindOwner(previous)
        assertFalse(attribute.isActiveFor(previous))
        assertTrue(attribute.isActiveFor(current))
        assertSame(attribute, session.attribute)

        session.unbindOwner(current)
        session.close()
        session.bindOwner(current)
        assertNull(session.owner)
        assertTrue(attribute.isClosed)
        assertEquals(1, engine.closes.get())
    }

    @Test
    fun timeoutOnlyReleasesTheDetachedSession() {
        val previous = entity()
        val current = entity(previous.uniqueId)
        val expired = AssiyaSessionRegistry.getOrCreate(previous) { _, _ -> }
        val engine = RecordingEngine()
        expired.installAttribute(engine)
        expired.unbindOwner(previous)
        assertTrue(AssiyaSessionRegistry.remove(expired))

        val replacement = AssiyaSessionRegistry.getOrCreate(current) { _, _ -> }
        try {
            expired.close()
            assertEquals(1, engine.closes.get())
            assertFalse(AssiyaSessionRegistry.remove(expired))
            assertSame(replacement, AssiyaAPI.getSession(current))
            assertSame(current, replacement.owner)
        } finally {
            replacement.unbindOwner(current)
            AssiyaSessionRegistry.remove(replacement)
            replacement.close()
        }
    }

    @Test
    fun closingTheAttributeSessionStopsInitializationWhileStillBound() {
        val owner = entity()
        val session = AssiyaSession(owner)
        val engine = RecordingEngine()
        session.installAttribute(engine)
        session.attribute.close()
        assertSame(owner, session.owner)
        assertFalse(session.attribute.isActiveFor(owner))
        session.unbindOwner(owner)
        session.close()
        assertEquals(1, engine.closes.get())
    }

    @Test
    fun onlyOfflineSessionsCanRebindAfterRejectingAnEngine() {
        val owner = entity()
        val session = AssiyaSession(owner)
        session.unbindOwner(owner)
        val offline = RecordingEngine()
        assertNull(session.installAttribute(offline))
        assertEquals(1, offline.closes.get())
        assertFalse(session.hasAttribute)

        session.bindOwner(owner)
        assertSame(owner, session.owner)
        session.unbindOwner(owner)
        session.close()
        session.bindOwner(owner)
        val closed = RecordingEngine()
        assertNull(session.installAttribute(closed))
        assertEquals(1, closed.closes.get())
        assertFalse(session.hasAttribute)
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

    private fun <T> race(action: (Int) -> T): List<T> {
        val start = CyclicBarrier(2)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val tasks = List(2) { index ->
                executor.submit<T> {
                    start.await(5, TimeUnit.SECONDS)
                    action(index)
                }
            }
            return tasks.map { it.get(5, TimeUnit.SECONDS) }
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
