package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.engine.exception.AttributeEngineOverloadedException
import github.mkbaka.assiya.common.engine.expiration.AttributeExpirationScheduler
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisher
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Logger

/**
 * 基于消息队列的引擎实现
 * 所有消息会被压到一条处理线程执行 不需要锁也能保证线程安全
 * 提供快照供外部并发读取 与消息的写入行为互不冲突
 * 只存在时序问题 异步线程读到的可能是操作前/后的某次结果
 */
open class DefaultAttributeEngine(
    parentScope: CoroutineScope,
    protected val publisher: AttributeEngineSnapshotPublisher,
    protected val logger: Logger
) : AttributeEngine {

    protected val engineJob = SupervisorJob(parentScope.coroutineContext[Job])

    protected val scope = CoroutineScope(parentScope.coroutineContext + engineJob)

    /**
     * 属性值
     */
    protected var state = AttributeEngineState()
        private set

    private val scheduleChanges = arrayListOf<() -> Unit>()
    private val notifications = arrayListOf<() -> Unit>()

    // 仅在一次到期检查中存在. 逐来源删除被否决时, 该来源不再参与失败重试.
    private var retryOnFailure: MutableSet<String>? = null

    /**
     * 同一 actor 上的所有来源命令共享暂存区, 直到遇到 Refresh.
     */
    private val pending = arrayListOf<AttributeEngineAction>()

    private val replies = ConcurrentHashMap.newKeySet<CompletableDeferred<AttributeEngineSnapshot>>()

    protected val channel = Channel<AttributeEngineAction>(CAPACITY)

    /**
     * 临时属性源
     */
    protected val expiration =
        AttributeExpirationScheduler(scope, channel)

    /**
     * 关闭状态
     */
    protected val closed = AtomicBoolean(false)

    /**
     * 启动一个协程任务 不断遍历处理队列内的消息
     * 没消息的时候会自己挂起
     */
    protected val actorJob = scope.launch {
        for (action in channel) {
            handleSafely(action)
        }
    }

    init {
        actorJob.invokeOnCompletion { cause ->
            closed.set(true)
            channel.close()
            failReplies(cause ?: CancellationException("The engine has stopped"))
            engineJob.cancel()
        }
    }

    private fun visitReplies(action: AttributeEngineAction, visitor: (CompletableDeferred<AttributeEngineSnapshot>) -> Unit) {
        when (action) {
            is AttributeEngineAction.Refresh -> action.reply?.let(visitor)
            is AttributeEngineAction.Batch -> {
                for (child in action.actions) visitReplies(child, visitor)
            }
        }
    }

    private fun failReplies(cause: Throwable) {
        for (reply in replies) reply.completeExceptionally(cause)
    }

    protected fun ensureOpen() {
        check(!closed.get()) { "The engine is closed and cannot process more tasks" }
    }

    protected fun send(action: AttributeEngineAction) {
        val result = channel.trySend(action)
        if (result.isSuccess) return

        if (result.isClosed) {
            throw IllegalStateException(
                "The engine is closed and cannot process more tasks",
                result.exceptionOrNull()
            )
        }

        throw AttributeEngineOverloadedException()
    }

    override fun push(vararg action: AttributeEngineAction) {
        // 保证单次提交多条命令的连续性
        val batch = AttributeEngineAction.Batch(action.toList())

        // 找出 batch 里那条可能存在的 refresh
        // 然后保存它的 reply 以实现 batch 里有命令执行失败时统一结束
        visitReplies(batch) { reply ->
            replies += reply
            reply.invokeOnCompletion { replies.remove(reply) }
        }

        try {
            ensureOpen()
            send(batch.freeze())
        } catch (cause: Throwable) {
            visitReplies(batch) { it.completeExceptionally(cause) }
            throw cause
        }
    }

    override fun snapshot() = publisher.current()

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            channel.close()
            actorJob.cancel()
            scope.cancel()
            failReplies(CancellationException("The engine is closed"))
        }
    }

    protected open fun removeSource(
        sourceId: String,
        affectedAttributes: MutableSet<String>,
        changedSources: MutableSet<String>
    ) {
        val result = state.remove(sourceId)
        if (result.success) {
            scheduleChanges.add { expiration.unbind(sourceId) }
            affectedAttributes += result.affectedAttributes
            changedSources += sourceId
        }
    }

    protected fun execute(action: AttributeEngineAction) {
        when (action) {
            is AttributeEngineAction.Batch -> {
                for (child in action.actions) {
                    execute(child)
                }
            }

            is AttributeEngineAction.UpdateSource,
            is AttributeEngineAction.ModifySource,
            is AttributeEngineAction.RemoveSource -> pending += action

            is AttributeEngineAction.Refresh -> {
                val context = try {
                    createUpdateContext(state.copyCommitted()).also { it.replay(pending) }
                } finally {
                    pending.clear()
                }
                val snapshot = refresh(action, context)
                action.reply?.complete(snapshot)
            }

            AttributeEngineAction.CheckExpiration -> checkExpiration()
        }
    }

    private fun checkExpiration() {
        val expired = expiration.expiredSourceIds()
        if (expired.isEmpty()) return

        // 到期有独立的草稿和回滚范围, 不取用调用方暂存的来源命令.
        val retry = expired.toMutableSet()
        retryOnFailure = retry
        try {
            val context = createUpdateContext(state.copyCommitted())
            for (sourceId in expired) context.remove(sourceId)
            // 整轮 Pre 取消时保留全部已检查标记, 随其他来源正常到期再试.
            refresh(AttributeEngineAction.Refresh(), context)
        } catch (failure: Throwable) {
            expiration.retry(retry)
            throw failure
        } finally {
            retryOnFailure = null
        }
    }

    protected open fun createUpdateContext(draft: AttributeEngineState): AttributeUpdateContext {
        return AttributeUpdateContext(draft)
    }

    protected open fun refresh(
        action: AttributeEngineAction.Refresh,
        context: AttributeUpdateContext
    ): AttributeEngineSnapshot {
        try {
            if (!publishChanges(context)) return snapshot()
            for (change in scheduleChanges) change()
            val result = snapshot()
            for (notification in notifications) notifyPost(notification)
            if (action.triggerEvent) notifyPost { committed(context, result) }
            return result
        } finally {
            scheduleChanges.clear()
            notifications.clear()
        }
    }

    protected open fun committed(context: AttributeUpdateContext, snapshot: AttributeEngineSnapshot) {}

    // 扩展可以保留草稿. 正式回放单独构建候选, 逐个来源接受或否决删除.
    private fun publishChanges(context: AttributeUpdateContext): Boolean {
        val previous = state
        val affectedAttributes = linkedSetOf<String>()
        val changedSources = linkedSetOf<String>()
        var vetoed = false
        state = previous.copyCommitted()
        try {
            for (command in context.commands()) {
                apply(command, affectedAttributes, changedSources)
                if (command is AttributeEngineAction.RemoveSource && command.sourceId in state.sourceIndex) {
                    vetoed = true
                    retryOnFailure?.remove(command.sourceId)
                }
            }
            // 全部删除被否决且没有其他提交时不执行回调. 无来源命令的显式刷新仍正常发布.
            if (changedSources.isEmpty() && (vetoed || retryOnFailure != null)) {
                state = previous
                return false
            }
            if (vetoed) context.rebase(state)
            publish(affectedAttributes, changedSources)
            return true
        } catch (failure: Throwable) {
            state = previous
            throw failure
        }
    }

    // 正式回放时记录删除通知. 发布失败则随本轮调度变更一起丢弃.
    protected fun afterCommit(notification: () -> Unit) {
        notifications.add(notification)
    }

    protected fun notifyPost(notification: () -> Unit) {
        try {
            notification()
        } catch (failure: Throwable) {
            logger.log(Level.WARNING, "Post-commit notification failed", failure)
        }
    }

    protected fun publish(affectedAttributes: Set<String>, changedSources: Set<String>) {
        publisher.publish(affectedAttributes, changedSources, state.sourceIndex, state.attributeIndex)
    }

    protected fun apply(
        action: AttributeEngineAction,
        affectedAttributes: MutableSet<String>,
        changedSources: MutableSet<String>
    ) {
        when (action) {
            is AttributeEngineAction.UpdateSource -> {
                state.updateInto(action.patch, affectedAttributes)
                scheduleChanges.add { expiration.bind(action.patch) }
                changedSources += action.patch.sourceId
            }

            is AttributeEngineAction.ModifySource -> {
                if (action.sourceId !in state.sourceIndex) return
                val diff = state.modify(action.sourceId, action.attributes, action.priority)
                affectedAttributes += diff.affectedAttributes
                changedSources += diff.changedSources
            }

            is AttributeEngineAction.RemoveSource -> {
                removeSource(action.sourceId, affectedAttributes, changedSources)
            }

            else -> error("Not a source operation: $action")
        }
    }

    protected fun handleSafely(action: AttributeEngineAction) {
        try {
            execute(action)
        } catch (e: CancellationException) {
            visitReplies(action) { it.completeExceptionally(e) }
            throw e
        } catch (e: Throwable) {
            visitReplies(action) { it.completeExceptionally(e) }
            logger.log(Level.WARNING, "Failed to process engine action $action", e)
        } finally {
            expiration.reschedule()
        }
    }

    companion object {

        private const val CAPACITY = 2048

    }
    
}
