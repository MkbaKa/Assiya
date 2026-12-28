package github.mkbaka.assiya.platform.bukkit.api.handler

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
class DefaultAttributeContainer private constructor(
    // 已建索引或待展开的更新草稿，两者互斥。只读战斗直接从 published 取值。
    private var base: Any?,
    private val published: AttributeEngineSnapshot?
) : AttributeContainer {

    constructor(base: AttributeEngineState) : this(base, null)
    constructor(snapshot: AttributeEngineSnapshot) : this(
        if (snapshot.isPublished()) null else AttributeEngineState.from(snapshot),
        snapshot.takeIf { it.isPublished() }
    )

    private var temporary: AttributeEngineState? = null
    internal constructor(context: AttributeUpdateContext) : this(context, null)

    private fun index(): AttributeEngineState {
        val current = base
        if (current is AttributeEngineState) return current
        return (if (current is AttributeUpdateContext) current.workingState
                else AttributeEngineState.from(checkNotNull(published))).also { base = it }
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
        val base = index()
        val temporary = temporary ?: AttributeEngineState().also { temporary = it }
        val source = temporary.sourceIndex[sourceId]

        val attributes = mergeAttribute(source?.attributes.orEmpty(), attributeId, status, reader.capture)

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
    private fun status(attributeId: String): Status<Any>? {
        if (temporary == null && published?.canReadMerged(attributeId) == true) {
            return published[attributeId] as? Status<Any>
        }
        val original = index().attributeIndex[attributeId] as? AttributeState<Any>

        val extra =
            temporary?.attributeIndex?.get(attributeId) as? AttributeState<Any>

        return when {
            original != null -> original.snapshot(extra)
            extra != null -> extra.snapshot()
            else -> null
        }?.takeUnless { it.isEmpty }
    }

    override fun hasAttribute(attributeId: String): Boolean {
        val present = if (published != null) published.containsContribution(attributeId)
            else attributeId in index().attributeIndex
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
