package github.mkbaka.assiya.common.engine

import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue

/**
 * 本轮刷新的属性草稿与来源操作记录
 * 纯提交批次按需构建草稿。第一次读、修改或移除前补齐之前的所有提交。
 * 来源操作在更新事件未取消时统一回放到引擎, 再发布快照; 取消时整轮草稿丢弃.
 * 单独提交 Refresh(false) 可以避免再次触发 update, 但会排队到后续刷新,
 * 不会修改当前草稿, 也不受本轮更新事件的取消结果约束.
 */
class AttributeUpdateContext internal constructor(
    private val draft: AttributeEngineState,
    private var deferred: Boolean
) {

    constructor(workingState: AttributeEngineState) : this(workingState, false)

    private val commands = arrayListOf<AttributeEngineAction>()

    // 草稿与提交候选始终分离，即使监听器保留了 workingState 也不能改动已提交索引。
    @get:Synchronized
    val workingState: AttributeEngineState
        get() {
            if (deferred) {
                for (command in commands) draft.updateInto((command as AttributeEngineAction.UpdateSource).patch, null)
                deferred = false
            }
            return draft
        }

    operator fun get(sourceId: String): AttributeSourceInfo? {
        return workingState.sourceIndex[sourceId]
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
