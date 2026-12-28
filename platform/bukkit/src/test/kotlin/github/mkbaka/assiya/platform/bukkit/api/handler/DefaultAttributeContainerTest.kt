package github.mkbaka.assiya.platform.bukkit.api.handler

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisherBase
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.source.AttributeValue
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DefaultAttributeContainerTest {

    private val capture = Capture<Double>(emptyMap())
    private val state = AttributeEngineState()

    @Test
    fun publishedSnapshotKeepsContributorsWithNoMergedFields() {
        val empty = AttributeValue("attack", Status.empty(), capture)
        state.replace("item", 0, mapOf("attack" to empty))
        val snapshot = publish()
        assertNull(snapshot["attack"])
        val container = DefaultAttributeContainer(snapshot)
        assertTrue(container.hasAttribute("attack"))
        assertFalse(container.hasAttribute("defense"))
    }

    @Test
    fun manualSnapshotsAndCopiesDeterminePresenceFromSources() {
        state.replace("item", 0, mapOf("attack" to value("attack", 4.0)))
        val snapshot = publish()
        val incorrect = mapOf("defense" to Status("value" to 9.0))
        val manual = AttributeEngineSnapshot(incorrect, snapshot.sources)
        val copy = snapshot.copy(attributes = incorrect)
        for (unpublished in listOf(manual, copy)) {
            val container = DefaultAttributeContainer(unpublished)
            assertFalse(container.hasAttribute("defense"))
            assertTrue(container.hasAttribute("attack"))
        }
    }

    @Test
    fun committedSnapshotReplacesDraftPresenceAfterRemovalVeto() {
        state.replace("item", 0, mapOf("attack" to value("attack", 6.0)))
        val context = AttributeUpdateContext(state.copy())
        val container = DefaultAttributeContainer(context)
        assertTrue(container.hasAttribute("attack"))
        context.remove("item")
        assertFalse(container.hasAttribute("attack"))

        // 正式回放否决删除, 保留物品的 6 点贡献.
        container.rebase(publish())
        assertTrue(container.hasAttribute("attack"))
        state.replace("item", 0, mapOf("defense" to value("defense", 11.0)))
        container.rebase(publish())
        assertFalse(container.hasAttribute("attack"))
        assertTrue(container.hasAttribute("defense"))
    }

    private fun value(id: String, amount: Double) = AttributeValue(id, Status("value" to amount), capture)

    private fun publish(): AttributeEngineSnapshot {
        val publisher = AttributeEngineSnapshotPublisherBase()
        publisher.publish(state.attributeIndex.keys, state.sourceIndex.keys, state.sourceIndex, state.attributeIndex)
        return publisher.current()
    }
}
