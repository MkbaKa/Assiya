package github.mkbaka.assiya.platform.bukkit.api.handler

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.engine.AttributeUpdateContext
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.engine.state.AttributeEngineState
import github.mkbaka.assiya.common.engine.state.AttributeState
import github.mkbaka.assiya.common.source.AttributeSourceLifecycle
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.mergeAttribute
import github.mkbaka.assiya.platform.bukkit.api.attribute.component.ReaderComponent
import github.mkbaka.assiya.platform.bukkit.internal.registry.AttributeRegistry

/**
 * 供 processor 过程中临时操作属性
 */
class DefaultAttributeContainer : AttributeContainer {

    private var base: AttributeEngineState? = null
    private var context: AttributeUpdateContext? = null
    private var snapshot: AttributeEngineSnapshot? = null
    private var temporary: AttributeEngineState? = null
    private var rebased = false

    internal val committedSnapshot: AttributeEngineSnapshot?
        get() = if (rebased) snapshot else null

    constructor(base: AttributeEngineState) {
        this.base = base
    }

    constructor(snapshot: AttributeEngineSnapshot) {
        this.snapshot = snapshot
    }

    internal constructor(context: AttributeUpdateContext) {
        this.context = context
    }

    // 正式回放可能否决草稿中的删除. 回调只沿用本轮临时贡献.
    internal fun rebase(snapshot: AttributeEngineSnapshot) {
        context = null
        base = null
        this.snapshot = snapshot
        rebased = true
    }

    private fun index(): AttributeEngineState {
        base?.let { return it }
        val state = context?.workingState ?: AttributeEngineState.from(checkNotNull(snapshot))
        base = state
        return state
    }

    override fun addAttribute(
        attributeId: String,
        captureId: String,
        value: Any,
        sourceId: String,
        priority: Int?
    ) {
        addAttribute(
            attributeId,
            Status(captureId to value),
            sourceId,
            priority
        )
    }

    override fun addAttribute(
        attributeId: String,
        status: Status<Any>,
        sourceId: String,
        priority: Int?
    ) {
        val reader = findReader(attributeId) ?: return
        addAttribute(attributeId, status, sourceId, priority, reader.capture)
    }

    internal fun addAttribute(
        attributeId: String,
        status: Status<Any>,
        sourceId: String,
        priority: Int?,
        capture: Capture<Any>
    ) {
        val base = index()
        val temporary = temporary ?: AttributeEngineState().also { this.temporary = it }
        val source = temporary.sourceIndex[sourceId]

        val attributes = mergeAttribute(source?.attributes.orEmpty(), attributeId, status, capture)

        // 让临时来源的 sequence 与 base 同步
        // 这样 update 时 patch 的 sequence 就不会跑到 base 前面 导致新值比旧值先计算
        temporary.sequence = maxOf(temporary.sequence, base.sequence)

        temporary.update(
            AttributeSourcePatch(
                sourceId = sourceId,
                priority = priority ?: source?.priority ?: 0,
                lifeCycle = AttributeSourceLifecycle.Stable,
                attributes = attributes
            )
        )
    }

    @Suppress("UNCHECKED_CAST")
    internal fun status(attributeId: String): Status<*>? {
        val extra = temporary?.attributeIndex?.get(attributeId) as? AttributeState<Any>
        val snapshot = snapshot
        if (extra == null && snapshot?.isPublished() == true) return snapshot[attributeId]

        val original = index().attributeIndex[attributeId] as? AttributeState<Any>
        return when {
            original != null -> original.snapshot(extra)
            extra != null -> extra.snapshot()
            else -> null
        }?.takeUnless { it.isEmpty }
    }

    override fun hasAttribute(attributeId: String): Boolean {
        val snapshot = snapshot
        val present = if (snapshot?.isPublished() == true) {
            snapshot.containsContribution(attributeId)
        } else {
            attributeId in index().attributeIndex
        }
        return present || temporary?.attributeIndex?.containsKey(attributeId) == true
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getValue(
        attributeId: String,
        captureId: String
    ): T? {
        val reader = findReader(attributeId) ?: return null
        val status = status(attributeId) ?: return null

        return reader.read(status, captureId) as? T
    }

    private fun findReader(attributeId: String) =
        AttributeRegistry[attributeId]
            ?.get(ReaderComponent.Key)
            ?.reader

}
