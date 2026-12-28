package github.mkbaka.assiya.platform.bukkit.api.task

import github.mkbaka.assiya.platform.bukkit.internal.registry.EntityTaskRegistry
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.bukkit.entity.Entity
import java.lang.reflect.Proxy
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EntityTaskTest {

    @Test
    fun replacingASuspendedTaskSkipsCleanupAndExplicitCancellationCleansOnce() = runBlocking {
        val id = UUID.randomUUID()
        val owner = Proxy.newProxyInstance(Entity::class.java.classLoader, arrayOf(Entity::class.java)) { _, method, _ ->
            if (method.name == "getUniqueId") id else error("Unexpected entity call: $method")
        } as Entity
        val cleaned = mutableListOf<String>()

        fun schedule(name: String): EntityTask {
            val job = launch(start = CoroutineStart.UNDISPATCHED) { awaitCancellation() }
            val task = EntityTask(owner, name, job, "combat") { cleaned.add(name) }
            EntityTaskRegistry.add(id, task)
            job.invokeOnCompletion { task.finish(it != null) }
            return task
        }

        val first = schedule("first")
        val second = schedule("second")
        try {
            assertTrue(first.job.isCancelled)
            assertTrue(second.job.isActive)
            assertTrue(cleaned.isEmpty())
            EntityTaskRegistry.cancel(id, "combat")
            second.cancel()
            assertTrue(second.job.isCancelled)
            assertEquals(listOf("second"), cleaned)
        } finally {
            first.cancel()
            second.cancel()
        }
    }

}
