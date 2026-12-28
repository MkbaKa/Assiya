package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue

/**
 * 本轮刷新的属性草稿与来源操作记录
 * 引擎先记录连续提交, 首次读取, 修改或删除时才回放, 后续操作对同轮 handler 立即可见.
 * 更新事件未取消时, 来源操作会在独立的提交候选上重新执行. 取消时整轮草稿丢弃.
 * 单独提交 Refresh(false) 可以避免再次触发 update, 但会排队到后续刷新,
 * 不会修改当前草稿, 也不受本轮更新事件的取消结果约束.
 */
open class AttributeUpdateContext(workingState: AttributeEngineState) {

    private var draft = workingState
    private var deferred = false
    private val commands = arrayListOf<AttributeEngineAction>()

    @get:Synchronized
    val workingState: AttributeEngineState
        get() {
            if (deferred) {
                for (command in commands) {
                    draft.updateInto((command as AttributeEngineAction.UpdateSource).patch, null)
                }
                deferred = false
            }
            return draft
        }

    operator fun get(sourceId: String): AttributeSourceInfo? {
        return workingState.sourceIndex[sourceId]
    }

    internal fun replay(pending: List<AttributeEngineAction>) {
        deferred = true
        for (command in pending) {
            when (command) {
                is AttributeEngineAction.UpdateSource -> submit(command.patch)
                is AttributeEngineAction.ModifySource -> modify(
                    sourceId = command.sourceId,
                    attributes = command.attributes,
                    priority = command.priority,
                    create = command.create,
                    lifeCycle = command.lifeCycle
                )
                is AttributeEngineAction.RemoveSource -> remove(command.sourceId)
            }
        }
    }

    // 正式回放可能否决草稿中的部分删除. 回调读取独立副本, 不能改写引擎持有的状态.
    internal fun rebase(committed: AttributeEngineState) {
        draft = committed.copyCommitted()
        deferred = false
    }

    fun submit(patch: AttributeSourcePatch) {
        val accepted = patch.copy(
            attributes = patch.attributes.freezeValues()
        )

        if (!deferred) draft.updateInto(accepted, null)

        commands += AttributeEngineAction.UpdateSource(
            patch = accepted
        )
    }

    fun modify(
        sourceId: String,
        attributes: Map<String, AttributeValue<*>>,
        priority: Int? = null,
        create: Boolean = false,
        lifeCycle: AttributeSourceLifecycle? = null
    ) {
        val previous = workingState.sourceIndex[sourceId]
        if (previous == null && !create) return

        if (previous == null || lifeCycle != null) {
            submit(
                AttributeSourcePatch(
                    sourceId = sourceId,
                    priority = requireNotNull(priority ?: previous?.priority) {
                        "Priority is required to create attribute source: $sourceId"
                    },
                    lifeCycle = lifeCycle ?: AttributeSourceLifecycle.Stable,
                    attributes = attributes
                )
            )
            return
        }

        val accepted = attributes.freezeValues()
        workingState.modify(sourceId, accepted, priority)

        commands += AttributeEngineAction.ModifySource(
            sourceId = sourceId,
            attributes = accepted,
            priority = priority
        )
    }

    fun remove(sourceId: String) {
        if (!workingState.remove(sourceId).success) {
            return
        }

        commands += AttributeEngineAction.RemoveSource(sourceId)
    }

    fun commands(): List<AttributeEngineAction> {
        return commands.toList()
    }

}
