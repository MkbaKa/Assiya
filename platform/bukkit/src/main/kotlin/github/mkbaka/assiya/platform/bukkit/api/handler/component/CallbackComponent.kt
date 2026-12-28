package github.mkbaka.assiya.platform.bukkit.api.handler.component

import github.mkbaka.assiya.common.handler.ForkableComponent
import github.mkbaka.assiya.common.handler.ProcessorComponent
import github.mkbaka.assiya.platform.bukkit.api.handler.BukkitProcessor
import github.mkbaka.assiya.platform.bukkit.internal.util.logEx
import java.util.UUID

/**
 * processor 执行结束后的回调
 *
 * @param [callbacks]
 */
class CallbackComponent(
    callbacks: Map<String, Callback> = emptyMap()
) : ProcessorComponent, ForkableComponent<CallbackComponent> {

    private var container = if (callbacks.isEmpty()) null else Container(callbacks)
    private var anonymous: Runnable? = null
    private var ignoreCancelledForAnonymous = false

    override val key: ProcessorComponent.Key<*> = Key

    @JvmOverloads
    fun callback(
        ignoreCancelled: Boolean = false,
        id: String? = null,
        runnable: Runnable
    ) {
        if (id == null && anonymous == null && container == null) {
            anonymous = runnable
            ignoreCancelledForAnonymous = ignoreCancelled
            return
        }

        val target = container ?: Container(emptyMap()).also { container = it }
        // 只有登记更多回调或需要按 ID 查询时才建索引. 首条匿名回调仍排在前面.
        anonymous?.let {
            target.register(null, ignoreCancelledForAnonymous, it)
            anonymous = null
        }
        target.register(id, ignoreCancelled, runnable)
    }

    fun invoke(id: String, processor: BukkitProcessor) {
        val callback = container?.callbacks?.get(id) ?: return

        if (processor[CancellableComponent]?.isCancelled == true
            && !callback.ignoreCancelled
        ) return

        callback.action.run()
    }

    fun invoke(processor: BukkitProcessor) {
        invokeAll(processor, ::logEx)
    }

    internal fun invokeAll(processor: BukkitProcessor, reportFailure: (Throwable, String) -> Unit) {
        fun run(action: Runnable, ignoreCancelled: Boolean, id: String) {
            if (!ignoreCancelled && processor[CancellableComponent]?.isCancelled == true) return
            try {
                action.run()
            } catch (e: Throwable) {
                reportFailure(e, "Failed to invoke callback action: $id")
            }
        }

        anonymous?.let {
            run(it, ignoreCancelledForAnonymous, "anonymous")
            return
        }
        for (callback in container?.loop ?: return) {
            run(callback.action, callback.ignoreCancelled, callback.id)
        }
    }

    override fun fork(): CallbackComponent {
        val copy = CallbackComponent(container?.callbacks.orEmpty())
        copy.anonymous = anonymous
        copy.ignoreCancelledForAnonymous = ignoreCancelledForAnonymous
        return copy
    }

    private class Container(initial: Map<String, Callback>) {
        val callbacks = LinkedHashMap(initial)
        val loop = ArrayList(initial.values)

        fun register(id: String?, ignoreCancelled: Boolean, action: Runnable) {
            val key = id ?: UUID.randomUUID().toString()
            val callback = Callback(key, ignoreCancelled, action)
            callbacks[key] = callback
            loop.add(callback)
        }

    }

    data class Callback(
        val id: String,
        val ignoreCancelled: Boolean,
        val action: Runnable
    )

    companion object Key : ProcessorComponent.Key<CallbackComponent>

}
