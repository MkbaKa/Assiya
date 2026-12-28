package github.mkbaka.assiya.platform.bukkit.api.handler.component

import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.api.handler.processor.DamageProcessor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CallbackComponentTest {

    private val processor = DamageProcessor(BukkitProcessor.defaults().build())
    private val callbacks = processor.getComponent(CallbackComponent)
    private val cancellation = processor.getComponent(CancellableComponent)
    private val executed = mutableListOf<String>()

    @Test
    fun singleAnonymousCallbackHonorsCancellationAndForksIndependently() {
        callbacks.invoke(processor)
        callbacks.callback { executed += "first" }
        cancellation.isCancelled = true
        callbacks.invoke(processor)
        assertTrue(executed.isEmpty())

        val fork = processor.fork()
        val forkCallbacks = fork.getComponent(CallbackComponent)
        forkCallbacks.callback(true) { executed += "fork" }
        forkCallbacks.invoke(fork)
        assertEquals(listOf("fork"), executed)
        cancellation.isCancelled = false
        callbacks.invoke(processor)
        assertEquals(listOf("fork", "first"), executed)
    }

    @Test
    fun promotionAndForkKeepRegistrationOrderAndCheckCancellationBeforeEachAction() {
        callbacks.callback(true) { executed += "anonymous" }
        cancellation.isCancelled = true
        callbacks.invoke(processor)
        assertEquals(listOf("anonymous"), executed)
        executed.clear()
        callbacks.callback(true, "cancel") {
            executed += "cancel"
            cancellation.isCancelled = true
        }
        callbacks.callback(id = "skip") { executed += "skip" }
        callbacks.callback(true) { executed += "last" }
        val copy = callbacks.fork()
        callbacks.callback(true) { executed += "original" }

        cancellation.isCancelled = false
        copy.invoke(processor)
        assertEquals(listOf("anonymous", "cancel", "last"), executed)
        executed.clear()
        copy.invoke("skip", processor)
        copy.invoke("missing", processor)
        copy.invoke("cancel", processor)
        assertEquals(listOf("cancel"), executed)
    }

    @Test
    fun duplicateIdsRetainBothRegistrationsButLookupTargetsTheLatest() {
        callbacks.callback(id = "event") { executed += "old" }
        callbacks.callback(id = "event") { executed += "new" }
        callbacks.invoke("event", processor)
        callbacks.invoke(processor)
        assertEquals(listOf("new", "old", "new"), executed)
    }

    @Test
    fun failedCallbacksAreReportedAndLaterCallbacksCanRun() {
        val failures = mutableListOf<Pair<String?, String>>()
        val report: (Throwable, String) -> Unit = { cause, message -> failures += cause.message to message }
        processor.runCallback({ error("first") }, false, "anonymous", report)
        processor.runCallback({ error("second") }, false, "broken", report)
        processor.runCallback({ executed += "after" }, false, "last", report)
        assertEquals(
            listOf<Pair<String?, String>>(
                "first" to "Failed to invoke callback action: anonymous",
                "second" to "Failed to invoke callback action: broken"
            ),
            failures
        )
        assertEquals(listOf("after"), executed)
    }
}
