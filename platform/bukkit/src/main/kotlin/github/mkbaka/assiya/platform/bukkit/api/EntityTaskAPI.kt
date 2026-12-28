package github.mkbaka.assiya.platform.bukkit.api

import github.mkbaka.assiya.platform.bukkit.api.task.EntityTask
import github.mkbaka.assiya.platform.bukkit.api.task.EntityTaskBuilder
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.delayTicks
import github.mkbaka.assiya.platform.bukkit.internal.coroutine.BukkitCoroutine.launch
import github.mkbaka.assiya.platform.bukkit.internal.registry.EntityTaskRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ensureActive
import org.bukkit.entity.Entity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.function.BiConsumer
import java.util.function.Consumer

object EntityTaskAPI {

    private val tasks = ConcurrentHashMap<String, PresetTask>()

    @JvmStatic
    @JvmOverloads
    fun registerTask(
        taskId: String,
        task: BiConsumer<Entity, Map<String, Any>>,
        onTerminate: BiConsumer<Entity, Map<String, Any>>? = null
    ) {
        registerTaskKt(
            taskId,
            task = { entity, params -> task.accept(entity, params) },
            onTerminate = onTerminate?.let { it::accept }
        )
    }

    @JvmStatic
    fun registerTaskKt(
        taskId: String,
        task: suspend (Entity, Map<String, Any>) -> Unit,
        onTerminate: ((Entity, Map<String, Any>) -> Unit)? = null
    ) {
        tasks[taskId] = PresetTask(task, onTerminate)
    }

    @JvmStatic
    fun cancelTask(owner: Entity, key: String) {
        cancelTask(owner.uniqueId, key)
    }

    @JvmStatic
    fun cancelTask(ownerUUID: UUID, key: String) {
        EntityTaskRegistry.cancel(ownerUUID, key)
    }

    @JvmStatic
    @JvmOverloads
    fun runTaskKt(
        owner: Entity,
        taskId: String,
        builder: (EntityTaskBuilder.() -> Unit)? = null
    ) = runTask(owner, taskId, builder)

    @JvmStatic
    @JvmOverloads
    fun runTask(
        owner: Entity,
        taskId: String,
        builder: Consumer<EntityTaskBuilder>? = null
    ): EntityTask {
        val task = tasks[taskId] ?: error("Entity task '$taskId' is not registered")

        val options = EntityTaskBuilder()
        builder?.accept(options)

        val key = options.key
        val delay = options.delay
        val period = options.period
        val count = options.count
        val async = options.async
        val params = options.params

        val execute: suspend CoroutineScope.() -> Unit = {
            if (delay > 0) {
                delayTicks(delay)
            }

            var executed = 0
            while (count != null && executed < count) {
                ensureActive()
                task.action(owner, params)
                executed++

                if (period > 0 && executed < count) {
                    delayTicks(period)
                }
            }
        }

        val job = if (async) {
            launch(start = CoroutineStart.LAZY, block = execute)
        } else {
            launch(owner, start = CoroutineStart.LAZY, block = execute)
        }

        val entityTask = EntityTask(owner, taskId, job, key) {
            task.onTerminate?.invoke(owner, params)
        }
        EntityTaskRegistry.add(entityTask.ownerId, entityTask)
        job.invokeOnCompletion { cause ->
            entityTask.finish(cause != null)
        }
        job.start()
        return entityTask
    }

    private class PresetTask(
        val action: suspend (Entity, Map<String, Any>) -> Unit,
        val onTerminate: ((Entity, Map<String, Any>) -> Unit)?
    )

}
