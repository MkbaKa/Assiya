package github.mkbaka.assiya.common.engine.snapshot

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.source.AttributeValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AttributeEngineSnapshotTest {

    private val state = AttributeEngineState()
    private val publisher = AttributeEngineSnapshotPublisherBase()
    private val capture = Capture<Double>(emptyMap())

    @Test
    fun fullPresenceBitsStillRequireExactIdsAndOldSnapshotsRetainTheirKeys() {
        // 连续字符填满 64 位, Aa 和 BB 还有相同的完整哈希值.
        val ids = (0 until 80).map { "id-" + ('一' + it) } + "Aa"
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val values = ids.associateWith { AttributeValue(it, Status("value" to 1.0), capture) }
        val first = replace(values)
        for (id in ids) assertTrue(first.containsContribution(id))
        assertFalse(first.containsContribution("BB"))

        val second = replace(mapOf("BB" to AttributeValue("BB", Status("value" to 2.0), capture)))
        assertTrue(second.containsContribution("BB"))
        assertFalse(second.containsContribution("Aa"))
        assertNull(second["Aa"])
        assertTrue(first.containsContribution("Aa"))
        assertFalse(first.containsContribution("BB"))
    }

    @Test
    fun emptyStatusHasAContributorUntilItsSourceIsDeleted() {
        val snapshot = replace(mapOf("empty" to AttributeValue("empty", Status.empty(), capture)))
        assertNull(snapshot["empty"])
        assertTrue(snapshot.containsContribution("empty"))
        val removal = state.remove("item")
        publisher.publish(removal.affectedAttributes, setOf("item"), state.sourceIndex, state.attributeIndex)
        assertFalse(publisher.current().containsContribution("empty"))
        assertTrue(snapshot.containsContribution("empty"))
    }

    @Test
    fun publicationDoesNotTransferToCopiesOrManualSnapshots() {
        val snapshot = replace(mapOf("attack" to AttributeValue("attack", Status("value" to 2.0), capture)))
        assertTrue(snapshot.isPublished())
        assertTrue(AttributeEngineSnapshot.EMPTY.isPublished())
        assertFalse(snapshot.copy().isPublished())
        assertFalse(AttributeEngineSnapshot(snapshot.attributes, snapshot.sources).isPublished())
        assertFalse(snapshot.copy(sources = emptyMap()).containsContribution("attack"))
    }

    private fun replace(values: Map<String, AttributeValue<*>>): AttributeEngineSnapshot {
        val diff = state.replace("item", 0, values)
        publisher.publish(diff.affectedAttributes, diff.changedSources, state.sourceIndex, state.attributeIndex)
        return publisher.current()
    }
}
