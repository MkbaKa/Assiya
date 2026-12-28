package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.engine.exception.AttributeEngineOverloadedException
import github.mkbaka.assiya.common.engine.expiration.AttributeExpirationScheduler
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisher
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshotPublisherBase
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Logger

/**
 * 基于消息队列的引擎实现
 * 普通消息由 actor 串行处理。所属线程仅能在没有排队写入且能立即取得写权限时提交装备。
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

    protected fun afterCommit(notification: () -> Unit) {
        notifications.add(notification)
    }

    /**
     * 若为调用 refresh 则暂存消息 攒着一起提交
     */
    private var pending = arrayListOf<AttributeEngineAction>()

    // refresh 期间的上下文
    private var workingContext: AttributeUpdateContext? = null

    private val replies = ConcurrentHashMap.newKeySet<CompletableDeferred<AttributeEngineSnapshot>>()

    protected val channel = Channel<AttributeEngineAction>(CAPACITY)
    private val writer = Mutex()
    private val queued = AtomicInteger()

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
            writer.withLock {
                if (action is AttributeEngineAction.Batch) queued.decrementAndGet()
                handleSafely(action)
            }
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
        if (action is AttributeEngineAction.Batch) queued.incrementAndGet()
        val result = channel.trySend(action)
        if (result.isSuccess) return
        if (action is AttributeEngineAction.Batch) queued.decrementAndGet()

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

    // 不等待 actor，不越过已经排队的写入或到期检查。复用原事务、事件和提交票据。
    protected fun tryEquipmentCommit(actions: List<AttributeEngineAction>): Boolean {
        if (!writer.tryLock()) return false
        try {
            ensureOpen()
            if (queued.get() != 0 || expiration.isDue()) return false
            handleSafely(AttributeEngineAction.Batch(actions).freeze())
            return true
        } finally {
            writer.unlock()
        }
    }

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

            is AttributeEngineAction.UpdateSource -> {
                val context = workingContext
                if (context == null) pending += action else context.submit(action.patch)
            }

            is AttributeEngineAction.ModifySource -> {
                val context = workingContext
                if (context == null) {
                    pending += action
                } else {
                    context.modify(
                        sourceId = action.sourceId,
                        attributes = action.attributes,
                        priority = action.priority,
                        create = action.create,
                        lifeCycle = action.lifeCycle
                    )
                }
            }

            is AttributeEngineAction.RemoveSource -> {
                val context = workingContext
                if (context == null) pending += action else context.remove(action.sourceId)
            }

            is AttributeEngineAction.Refresh -> {
                val commands = pending.toList()
                pending.clear()
                action.checkTicket()
                val context = AttributeUpdateContext(state.copyCommitted(), deferred = true)
                workingContext = context
                try {
                    for (command in commands) {
                        execute(command)
                    }
                } finally {
                    workingContext = null
                }
                val snapshot = refresh(action, context)
                action.reply?.complete(snapshot)
            }

            AttributeEngineAction.CheckExpiration -> {
                val expired = expiration.expiredSourceIds()
                if (expired.isNotEmpty()) {
                    commit(null) { affected, changed ->
                        for (id in expired) removeSource(id, affected, changed)
                    }
                }
            }
        }
    }

    protected open fun refresh(
        action: AttributeEngineAction.Refresh,
        context: AttributeUpdateContext
    ): AttributeEngineSnapshot {
        return commit(action) { affected, changed ->
            for (command in context.commands()) apply(command, affected, changed)
        }
    }

    // state 仅由本实体的消费者访问。草稿可能被扩展持有，需隔离回放并尊重逐源删除否决。
    private fun commit(
        action: AttributeEngineAction.Refresh?,
        replay: (MutableSet<String>, MutableSet<String>) -> Unit
    ): AttributeEngineSnapshot {
        val previous = state
        val affected = linkedSetOf<String>()
        val changed = linkedSetOf<String>()
        state = previous.copyCommitted()
        try {
            replay(affected, changed)
            if (action == null && changed.isEmpty()) return snapshot()
            val target = publisher
            if (target is AttributeEngineSnapshotPublisherBase && target.javaClass == AttributeEngineSnapshotPublisherBase::class.java) {
                val candidate = target.buildSnapshot(affectedAttributes = affected, changedSources = changed,
                    sourceIndex = state.sourceIndex, attributeIndex = state.attributeIndex)
                if (action == null) target.install(candidate) else action.commit { target.install(candidate) }
            } else {
                target.publish(affected, changed, state.sourceIndex, state.attributeIndex)
            }
        } catch (failure: Throwable) {
            state = previous
            scheduleChanges.clear()
            notifications.clear()
            throw failure
        }
        for (change in scheduleChanges) change()
        scheduleChanges.clear()
        val result = snapshot()
        for (notification in notifications) {
            runCatching(notification).onFailure { logger.log(Level.WARNING, "Post-commit notification failed", it) }
        }
        notifications.clear()
        runCatching { committed(result, affected) }.onFailure { logger.log(Level.WARNING, "Effect update failed", it) }
        return result
    }

    protected open fun committed(snapshot: AttributeEngineSnapshot, affected: Set<String>) {}

    protected fun publish(affectedAttributes: Set<String>, changedSources: Set<String>) {
        if (affectedAttributes.isNotEmpty() || changedSources.isNotEmpty()) {
            publisher.publish(affectedAttributes, changedSources, state.sourceIndex, state.attributeIndex)
        }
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
        // 完整提交不消费其他调用遗留的暂存命令。单独 Refresh 仍可显式刷出旧式暂存。
        val staged = pending
        if (staged.isNotEmpty() && action is AttributeEngineAction.Batch &&
            action.actions.size > 1 && action.actions.last() is AttributeEngineAction.Refresh) {
            pending = arrayListOf()
        }
        try {
            execute(action)
        } catch (e: AttributeEngineAction.Superseded) {
            visitReplies(action) { it.completeExceptionally(e) }
        } catch (e: CancellationException) {
            visitReplies(action) { it.completeExceptionally(e) }
            throw e
        } catch (e: Throwable) {
            visitReplies(action) { it.completeExceptionally(e) }
            logger.log(Level.WARNING, "Failed to process engine action $action", e)
        } finally {
            pending = staged
            expiration.reschedule()
        }
    }

    companion object {

        private const val CAPACITY = 2048

    }
    
}
