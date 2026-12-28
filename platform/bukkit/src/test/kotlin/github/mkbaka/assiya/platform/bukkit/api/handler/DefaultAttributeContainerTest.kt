package github.mkbaka.assiya.platform.bukkit.api.handler

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.base.Value
import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisherBase
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.common.operation.Operation
import github.mkbaka.assiya.common.source.AttributeValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class DefaultAttributeContainerTest {

    private val add = capture(NumberOperations.Add)
    private val state = AttributeEngineState()

    @Test
    fun temporaryAttackDoesNotRecomputeDefenseEvenWithACustomOperation() {
        var calls = 0
        val counting = capture { current, incoming ->
            calls++
            (current ?: 0.0) + incoming
        }
        state.replace("item", 0, mapOf(
            "attack" to value("attack", 5.0),
            "defense" to value("defense", 8.0, counting)
        ))
        val snapshot = publish()
        val container = DefaultAttributeContainer(snapshot)
        assertSame(snapshot["attack"], container.status("attack"))
        assertSame(snapshot["defense"], container.status("defense"))
        container.addAttribute("attack", Status("value" to 2.0), "buff", null, add)
        assertEquals(7.0, container.status("attack")?.get("value"))
        assertSame(snapshot["defense"], container.status("defense"))
        assertEquals(1, calls)
    }

    @Test
    fun temporaryContributionsUsePriorityThenSequenceAndTheOriginalCapture() {
        val digits = capture { current, incoming -> (current ?: 0.0) * 10 + incoming }
        state.replace("first", 0, mapOf("attack" to value("attack", 1.0, digits)))
        state.replace("second", 0, mapOf("attack" to value("attack", 2.0)))
        state.remove("first")
        val container = DefaultAttributeContainer(publish())
        container.addAttribute("attack", Status("value" to 3.0), "later", 0, add)
        container.addAttribute("attack", Status("value" to 1.0), "earlier", -1, add)
        assertEquals(123.0, container.status("attack")?.get("value"))
    }

    @Test
    fun manualSnapshotsAndCopiesReconstructValuesFromSources() {
        state.replace("item", 0, mapOf("attack" to value("attack", 4.0)))
        val snapshot = publish()
        val incorrect = mapOf("defense" to Status("value" to 9.0))
        val manual = AttributeEngineSnapshot(incorrect, snapshot.sources)
        val copy = snapshot.copy(attributes = incorrect)
        for (unpublished in listOf(manual, copy)) {
            val container = DefaultAttributeContainer(unpublished)
            assertFalse(container.hasAttribute("defense"))
            assertNull(container.status("defense"))
            assertTrue(container.hasAttribute("attack"))
            assertEquals(4.0, container.status("attack")?.get("value"))
        }
    }

    @Test
    fun committedBaseReplacesDraftEditsWithoutLosingTemporaryValues() {
        state.replace("item", 0, mapOf("attack" to value("attack", 6.0)))
        val context = AttributeUpdateContext(state.copy())
        val container = DefaultAttributeContainer(context)
        assertTrue(container.hasAttribute("attack"))
        context.remove("item")
        assertFalse(container.hasAttribute("attack"))
        container.addAttribute("attack", Status("value" to 3.0), "buff", null, add)
        assertTrue(container.hasAttribute("attack"))
        assertEquals(3.0, container.status("attack")?.get("value"))

        // 正式回放否决删除, 保留物品的 6 点贡献.
        container.rebase(publish())
        assertEquals(9.0, container.status("attack")?.get("value"))
        state.replace("item", 0, mapOf("defense" to value("defense", 11.0)))
        val replacement = publish()
        container.rebase(replacement)
        assertEquals(3.0, container.status("attack")?.get("value"))
        assertSame(replacement["defense"], container.status("defense"))
    }

    private fun capture(operation: Operation<Double>) =
        Capture.of(mapOf("value" to Capture.Entry(operation, Value.Number)))

    private fun value(id: String, amount: Double, capture: Capture<Any> = add) =
        AttributeValue(id, Status<Any>("value" to amount), capture)

    private fun publish(): AttributeEngineSnapshot {
        val publisher = AttributeEngineSnapshotPublisherBase()
        publisher.publish(state.attributeIndex.keys, state.sourceIndex.keys, state.sourceIndex, state.attributeIndex)
        return publisher.current()
    }
}
