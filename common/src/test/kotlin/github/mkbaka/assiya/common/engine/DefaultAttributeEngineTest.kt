package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.base.Value
import github.mkbaka.assiya.common.engine.AttributeEngineAction.Batch
import github.mkbaka.assiya.common.engine.AttributeEngineAction.CheckExpiration
import github.mkbaka.assiya.common.engine.AttributeEngineAction.ModifySource
import github.mkbaka.assiya.common.engine.AttributeEngineAction.Refresh
import github.mkbaka.assiya.common.engine.AttributeEngineAction.RemoveSource
import github.mkbaka.assiya.common.engine.AttributeEngineAction.UpdateSource
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisherBase
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.common.operation.Operation
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration

class DefaultAttributeEngineTest {

    @Test
    fun refreshIncludesEarlierSubmissionsAndFreezesNestedInput() = withEngine {
        data class Token(val id: Int)

        val rules = linkedMapOf("base" to Capture.Entry(NumberOperations.Add, Value.Number))
        val hp = AttributeValue("hp", Status("base" to 10.0, "extra" to 4.0), Capture(rules))
        val tag = AttributeValue("tag", Status("id" to Token(1)), Capture<Token>(emptyMap()))
        val input = linkedMapOf<String, AttributeValue<*>>("hp" to hp, "tag" to tag)
        val nested = mutableListOf<AttributeEngineAction>(update("a", input))
        push(Batch(nested))
        nested.clear()
        input.clear()
        rules.clear()

        pre = { context ->
            val source = context["a"]!!
            assertReadOnly(source.attributes)
            assertEquals(Token(1), source.attributes.getValue("tag").status["id"])
            true
        }
        val result = flush(update("b", values(20.0, NumberOperations.Max)))
        assertEquals(30.0, result.read("hp", "base"))
        assertReadOnly(result.sources)
        assertReadOnly(result.attributes)
        assertReadOnly(result.sources.getValue("a").attributes)
        assertFailsWith<UnsupportedOperationException> {
            (hp.status.entries.first() as MutableMap.MutableEntry<String, Double>).setValue(0.0)
        }
        assertEquals(10.0, hp.status["base"])
    }

    @Test
    fun preSeesEditsButCannotBypassRemovalVetoOrMutateCommittedContributors() = withEngine {
        flush(update("a", values(10.0)), update("b", values(20.0)))
        val modified = values(25.0).toMutableMap()
        push(ModifySource("b", modified))
        modified.clear()
        lateinit var held: AttributeUpdateContext
        pre = { context ->
            held = context
            assertNull(context["a"])
            assertEquals(25.0, context["b"]!!.attributes.getValue("hp").status["base"])
            val submitted = values(5.0).toMutableMap()
            context.submit(update("c", submitted).patch)
            submitted.clear()
            context.modify("b", values(30.0))
            assertEquals(35.0, context.workingState.attributeIndex.getValue("hp").snapshot()["base"])
            true
        }
        allowRemove = { it != "a" }
        val result = flush(RemoveSource("a"))
        assertEquals(45.0, result.read("hp", "base"))
        assertTrue(posts.isEmpty())
        held.remove("b")
        held.modify("c", values(0.0))
        pre = { true }
        assertEquals(46.0, flush(update("d", values(1.0))).read("hp", "base"))
    }

    @Test
    fun cancellationAndMergeFailureLeaveNoChangesForTheNextRefresh() = withEngine {
        val original = flush(update("a", values(1.0)), update("b", values(2.0)))
        push(update("pending", values(100.0)))
        pre = { context ->
            context.remove("a")
            false
        }
        assertSame(original, flush(update("cancelled", values(10.0))))

        pre = { true }
        val broken = AttributeValue(
            "broken",
            Status("base" to 1.0),
            Capture(mapOf("base" to Capture.Entry(Operation<Double> { _, _ -> error("merge") }, Value.Number)))
        )
        assertFailsWith<IllegalStateException> {
            flush(RemoveSource("a"), update("new", mapOf("broken" to broken)))
        }
        assertSame(original, snapshot())
        assertSame(original, commits.single().second)
        val next = flush(update("c", values(4.0)))
        assertEquals(7.0, next.read("hp", "base"))
        assertEquals(3L, next.sources.getValue("c").sequence)
        assertTrue(posts.isEmpty())
    }

    @Test
    fun failedPublicationPreservesTheOriginalExpirationAndDiscardsTheNewOne() = withEngine {
        val replacement = CompletableDeferred<AttributeEngineSnapshot>()
        val expired = CompletableDeferred<AttributeEngineSnapshot>()
        pre = {
            failPublication = !replacement.isCompleted
            true
        }
        post = { expired.complete(snapshot()) }

        // 同一批先发布初始来源, 再尝试交换到期安排. 定时器在整批结束后才有机会处理到期.
        push(
            update("temporary", values(1.0), Duration.ZERO),
            update("stable", values(2.0)),
            Refresh(false),
            RemoveSource("temporary"),
            update("stable", values(3.0), Duration.ZERO),
            Refresh(reply = replacement)
        )
        assertFailsWith<IllegalStateException> { replacement.await() }
        assertEquals(setOf("stable"), expired.await().sources.keys)
        assertEquals(listOf("temporary"), posts.map { it.first })
    }

    @Test
    fun expirationCommitsTheAcceptedRemovalsWithTheActualRemainingContributions() = withEngine {
        val events = arrayListOf<String>()
        pre = { context ->
            events += "pre"
            assertNull(context["keep"])
            assertNull(context["remove"])
            assertNull(context["pending"])
            true
        }
        allowRemove = { it != "keep" }
        post = { events += "removed" }
        onCommit = { events += "committed" }
        val end = CompletableDeferred<AttributeEngineSnapshot>()
        push(
            update("keep", values(1.0), Duration.ZERO),
            update("remove", values(2.0), Duration.ZERO),
            Refresh(false),
            update("pending", values(4.0)),
            CheckExpiration,
            Refresh(false, end)
        )
        assertEquals(5.0, end.await().read("hp", "base"))
        assertEquals(listOf("pre", "removed", "committed"), events)
        val (context, snapshot) = commits.single()
        assertEquals(setOf("keep"), context.workingState.sourceIndex.keys)
        assertEquals(1.0, context.workingState.attributeIndex.getValue("hp").snapshot()["base"])
        assertSame(snapshot, posts.single().second)
        assertEquals(setOf("keep"), snapshot.sources.keys)
    }

    @Test
    fun cancelledExpirationWaitsForAnotherDeadlineAndVetoDoesNotCommit() = withEngine {
        var attempts = 0
        pre = { ++attempts > 1 }
        val tried = arrayListOf<String>()
        allowRemove = { id ->
            tried += id
            false
        }
        val end = CompletableDeferred<AttributeEngineSnapshot>()
        push(
            update("cancelled", values(1.0), Duration.ZERO),
            Refresh(false),
            CheckExpiration,
            CheckExpiration,
            update("later", values(2.0), Duration.ZERO),
            Refresh(false),
            CheckExpiration,
            CheckExpiration,
            Refresh(false, end)
        )
        assertEquals(3.0, end.await().read("hp", "base"))
        assertEquals(2, attempts)
        assertEquals(listOf("cancelled", "later"), tried)
        assertTrue(commits.isEmpty())
        assertTrue(posts.isEmpty())
        val old = snapshot()
        assertSame(old, flush(RemoveSource("later")))
        assertTrue(commits.isEmpty())
        assertSame(flush(), commits.single().second)
    }

    @Test
    fun failedPublicationDoesNotAdvanceTheNextSnapshotBase() = withEngine {
        val original = flush(update("a", values(1.0)))
        failPublication = true
        assertFailsWith<IllegalStateException> { flush(RemoveSource("a")) }
        failPublication = false
        assertSame(original, snapshot())
        assertEquals(original, flush())
        assertTrue(posts.isEmpty())
    }

    @Test
    fun postSeesPublishedResultAndItsFailureDoesNotFailTheReplyOrSkipLaterPosts() = withEngine {
        flush(update("a", values(1.0)), update("b", values(2.0)))
        post = { if (it == "a") error("post") }
        val result = flush(RemoveSource("a"), RemoveSource("b"))
        assertTrue(result.isEmpty())
        assertEquals(listOf("a", "b"), posts.map { it.first })
        for ((_, snapshot) in posts) assertSame(result, snapshot)
    }

    @Test
    fun expirationRetriesRolledBackRemovalsAndLeavesVetoedAndPendingSourcesAlone() = withEngine {
        val attempted = arrayListOf<String>()
        var failOnce = true
        allowRemove = { id ->
            attempted += id
            if (id == "failed" && failOnce) {
                failOnce = false
                error("remove")
            }
            id != "vetoed"
        }
        val retried = CompletableDeferred<AttributeEngineSnapshot>()
        post = { if (it == "unvisited") retried.complete(snapshot()) }
        val initial = CompletableDeferred<AttributeEngineSnapshot>()
        val failed = CompletableDeferred<AttributeEngineSnapshot>()
        push(
            update("vetoed", values(1.0), Duration.ZERO),
            update("accepted", values(2.0), Duration.ZERO),
            update("failed", values(3.0), Duration.ZERO),
            update("unvisited", values(4.0), Duration.ZERO),
            Refresh(reply = initial),
            update("pending", values(10.0)),
            CheckExpiration,
            Refresh(reply = failed)
        )
        assertFailsWith<IllegalStateException> { failed.await() }
        assertSame(initial.await(), snapshot())
        assertTrue(posts.isEmpty())
        assertEquals(setOf("vetoed"), retried.await().sources.keys)
        assertEquals(listOf("accepted", "failed", "unvisited"), posts.map { it.first })
        assertEquals(1, attempted.count { it == "vetoed" })
        assertEquals(11.0, flush().read("hp", "base"))

        allowRemove = { true }
        val later = CompletableDeferred<AttributeEngineSnapshot>()
        post = { if (it == "later") later.complete(snapshot()) }
        flush(update("later", values(5.0), Duration.ZERO))
        assertEquals(setOf("pending"), later.await().sources.keys)
    }

    private fun <K, V> assertReadOnly(map: Map<K, V>) {
        assertFailsWith<UnsupportedOperationException> {
            val entry = map.entries.first() as MutableMap.MutableEntry<K, V>
            entry.setValue(entry.value)
        }
    }

    private fun values(
        amount: Double,
        operation: Operation<Double> = NumberOperations.Add
    ): Map<String, AttributeValue<*>> {
        val capture = Capture(mapOf("base" to Capture.Entry(operation, Value.Number)))
        return mapOf("hp" to AttributeValue("hp", Status("base" to amount), capture))
    }

    private fun update(id: String, values: Map<String, AttributeValue<*>>, duration: Duration? = null): UpdateSource {
        val lifecycle = if (duration == null) {
            AttributeSourceLifecycle.Stable
        } else {
            AttributeSourceLifecycle.Temporary(duration)
        }
        return UpdateSource(AttributeSourcePatch(id, 0, lifecycle, values))
    }

    private fun withEngine(block: suspend RecordingEngine.() -> Unit) = runBlocking {
        val engine = RecordingEngine(this)
        try {
            withTimeout(5_000L) { engine.block() }
        } finally {
            engine.close()
        }
    }

    private class RecordingPublisher : AttributeEngineSnapshotPublisherBase() {
        var fail = false

        override fun publish(snapshot: AttributeEngineSnapshot) {
            check(!fail) { "publish" }
            super.publish(snapshot)
        }
    }

    private class RecordingEngine(
        scope: CoroutineScope,
        private val output: RecordingPublisher = RecordingPublisher()
    ) : DefaultAttributeEngine(scope, output, Logger.getAnonymousLogger().apply { level = Level.OFF }) {
        var failPublication by output::fail
        var pre: (AttributeUpdateContext) -> Boolean = { true }
        var allowRemove: (String) -> Boolean = { true }
        var post: (String) -> Unit = {}
        val posts = arrayListOf<Pair<String, AttributeEngineSnapshot>>()
        var onCommit: () -> Unit = {}
        val commits = arrayListOf<Pair<AttributeUpdateContext, AttributeEngineSnapshot>>()

        suspend fun flush(vararg commands: AttributeEngineAction): AttributeEngineSnapshot {
            val reply = CompletableDeferred<AttributeEngineSnapshot>()
            push(*commands, Refresh(reply = reply))
            return reply.await()
        }

        override fun refresh(action: Refresh, context: AttributeUpdateContext): AttributeEngineSnapshot {
            if (action.triggerEvent && !pre(context)) return snapshot()
            return super.refresh(action, context)
        }

        override fun committed(context: AttributeUpdateContext, snapshot: AttributeEngineSnapshot) {
            commits += context to snapshot
            onCommit()
        }

        override fun removeSource(
            sourceId: String,
            affectedAttributes: MutableSet<String>,
            changedSources: MutableSet<String>
        ) {
            if (sourceId !in state.sourceIndex || !allowRemove(sourceId)) return
            super.removeSource(sourceId, affectedAttributes, changedSources)
            afterCommit {
                posts += sourceId to snapshot()
                post(sourceId)
            }
        }
    }
}
