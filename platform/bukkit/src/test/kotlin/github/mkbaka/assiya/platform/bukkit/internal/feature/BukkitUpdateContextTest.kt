package github.mkbaka.assiya.platform.bukkit.internal.feature

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.base.Value
import github.mkbaka.assiya.common.engine.AttributeEngine
import github.mkbaka.assiya.common.engine.AttributeEngineAction
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisherBase
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.common.source.AttributeValue
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.DefaultAttributeContainer
import github.mkbaka.assiya.platform.bukkit.api.handler.component.CallbackComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.component.TriggerComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.UpdateProcessor
import github.mkbaka.assiya.platform.bukkit.api.session.AssiyaSession
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BukkitUpdateContextTest {

    private val owner = entity()
    private val session = AssiyaSession(owner)
    private val capture = Capture.of(mapOf("base" to Capture.Entry(NumberOperations.Add, Value.Number)))

    @Test
    fun processorInvokesItsCallbacksOnceInOrderWithThePublishedBaseAndTemporaryValues() {
        val context = BukkitUpdateContext(AttributeEngineState())
        val view = DefaultAttributeContainer(context)
        view.addAttribute("hp", Status("base" to 3.0), "temporary", null, capture)
        val components = BukkitProcessor.defaults()
        val trigger = TriggerComponent(owner, AttributeEngineSnapshot.EMPTY, view)
        val independent = TriggerComponent(owner, AttributeEngineSnapshot.EMPTY, DefaultAttributeContainer(retainedSource()))
        components += trigger
        val processor = UpdateProcessor(components.build(), session, context, view)
        val callbacks = processor.getComponent(CallbackComponent)
        val results = arrayListOf<Any?>()
        callbacks.callback { results += view.status("hp")?.get("base") }
        callbacks.callback { results += trigger.snapshot.read("hp", "base") }
        processor.process()
        assertTrue(results.isEmpty())
        assertSame(AttributeEngineSnapshot.EMPTY, trigger.snapshot)
        assertSame(AttributeEngineSnapshot.EMPTY, independent.snapshot)
        assertEquals(3.0, view.status("hp")?.get("base"))

        val committed = retainedSource()
        context.committed(committed)
        context.committed(committed)
        assertEquals(listOf<Any?>(13.0, 10.0), results)
        assertSame(committed, trigger.snapshot)
        assertSame(AttributeEngineSnapshot.EMPTY, independent.snapshot)
    }

    @Test
    fun aReleasedProcessorCannotRunOnAnotherUpdateEvenWhenItIgnoresCancellation() {
        session.unbindOwner(owner)
        val cancelled = BukkitUpdateContext(AttributeEngineState())
        val original = UpdateProcessor.of(session, cancelled)
        val calls = arrayListOf<String>()
        original.getComponent(CallbackComponent).callback(ignoreCancelled = true) { calls += "cancelled" }
        original.process()
        cancelled.release()
        cancelled.committed(retainedSource())

        val next = BukkitUpdateContext(AttributeEngineState())
        val offline = UpdateProcessor.of(session, next)
        assertNull(offline[TriggerComponent])
        offline.getComponent(CallbackComponent).callback {
            if (offline.hasAttribute("hp")) calls += "committed"
        }
        offline.process()
        assertTrue(calls.isEmpty())
        next.committed(retainedSource())
        assertEquals(listOf("committed"), calls)
    }

    @Test
    fun factorySharesThePublishedViewWithItsTriggerOnly() {
        session.installAttribute(object : AttributeEngine {
            override fun push(vararg action: AttributeEngineAction) = error("Unexpected action")
            override fun snapshot() = AttributeEngineSnapshot.EMPTY
            override fun close() {}
        })
        val context = BukkitUpdateContext(AttributeEngineState())
        val processor = UpdateProcessor.of(session, context)
        val trigger = processor.getComponent(TriggerComponent)
        val independent = TriggerComponent(owner, AttributeEngineSnapshot.EMPTY)
        assertFalse(processor.hasAttribute("hp"))
        assertFalse(trigger.hasAttribute("hp"))
        processor.process()
        val snapshot = retainedSource()
        context.committed(snapshot)
        assertTrue(processor.hasAttribute("hp"))
        assertTrue(trigger.hasAttribute("hp"))
        assertSame(snapshot, trigger.snapshot)
        assertSame(AttributeEngineSnapshot.EMPTY, independent.snapshot)
        session.unbindOwner(owner)
        session.close()
    }

    private fun retainedSource(): AttributeEngineSnapshot {
        val state = AttributeEngineState()
        val hp = AttributeValue("hp", Status<Any>("base" to 10.0), capture)
        state.replace("kept", 0, mapOf("hp" to hp))
        val publisher = AttributeEngineSnapshotPublisherBase()
        publisher.publish(state.attributeIndex.keys, state.sourceIndex.keys, state.sourceIndex, state.attributeIndex)
        return publisher.current()
    }

    private fun entity(): Entity {
        val id = UUID.randomUUID()
        return Proxy.newProxyInstance(Entity::class.java.classLoader, arrayOf(Entity::class.java)) { _, method, _ ->
            when (method.name) {
                "getUniqueId" -> id
                "toString" -> id.toString()
                else -> error("Unexpected entity call: $method")
            }
        } as Entity
    }
}
