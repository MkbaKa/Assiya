package github.mkbaka.assiya.common.engine.state

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.engine.snapshot.AttributeEngineSnapshot
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.common.source.AttributeSourcePatch
import github.mkbaka.assiya.common.source.AttributeValue

/**
 * 引擎中的所有属性值管理
 *      非线程安全
 */
class AttributeEngineState {

    var sequence = 0L

    val sourceIndex: Map<String, AttributeSourceInfo>
        field = linkedMapOf()

    val attributeIndex: Map<String, AttributeState<*>>
        field = linkedMapOf<String, AttributeState<*>>()

    fun copy(): AttributeEngineState = duplicate(false)

    internal fun copyCommitted(): AttributeEngineState = duplicate(true)

    private fun duplicate(frozen: Boolean): AttributeEngineState {
        return AttributeEngineState().also { result ->
            result.sequence = sequence

            if (frozen) {
                result.sourceIndex.putAll(sourceIndex)
            } else {
                for ((id, source) in sourceIndex) {
                    result.sourceIndex[id] = source.copy(attributes = source.attributes.toMap())
                }
            }

            for ((attributeId, attribute) in attributeIndex) {
                result.attributeIndex[attributeId] = attribute.copy()
            }
        }
    }

    fun update(patch: AttributeSourcePatch): AttributeSourceDiff {
        return replace(
            sourceId = patch.sourceId,
            priority = patch.priority,
            attributes = patch.attributes
        )
    }

    fun modify(
        sourceId: String,
        attributes: Map<String, AttributeValue<*>>,
        priority: Int? = null
    ): AttributeSourceDiff {
        val previous = requireNotNull(sourceIndex[sourceId]) {
            "Unknown attribute source: $sourceId"
        }

        return replace(
            sourceId = sourceId,
            priority = priority ?: previous.priority,
            attributes = attributes
        )
    }

    fun remove(sourceId: String): AttributeSourceRemoveResult {
        val maybe = sourceIndex.remove(sourceId)
            ?: return AttributeSourceRemoveResult(false, emptySet())

        val affected = maybe.attributes.keys.toHashSet()
        for (attributeId in maybe.attributes.keys) {
            removeAttr(attributeId, sourceId)
        }

        return AttributeSourceRemoveResult(true, affected)
    }

    fun removeAttributeContribution(sourceId: String, attributeId: String) {
        val source = sourceIndex[sourceId] ?: return
        sourceIndex[sourceId] = source.copy(
            attributes = source.attributes - attributeId
        )
        removeAttr(attributeId, sourceId)
    }

    fun replace(
        sourceId: String,
        priority: Int,
        attributes: Map<String, AttributeValue<*>>
    ): AttributeSourceDiff {
        val affected = linkedSetOf<String>()
        replaceInto(sourceId, priority, attributes, affected)
        return AttributeSourceDiff(affected, setOf(sourceId))
    }

    internal fun updateInto(patch: AttributeSourcePatch, affected: MutableSet<String>?) {
        replaceInto(patch.sourceId, patch.priority, patch.attributes, affected)
    }

    private fun replaceInto(
        sourceId: String,
        priority: Int,
        attributes: Map<String, AttributeValue<*>>,
        affected: MutableSet<String>?
    ) {
        val previous = sourceIndex[sourceId]

        if (previous != null) {
            for (attributeId in previous.attributes.keys) {
                affected?.add(attributeId)
                removeAttr(attributeId, sourceId)
            }
        }

        val source = AttributeSourceInfo(
            sourceId = sourceId,
            priority = priority,
            sequence = ++sequence,
            attributes = attributes
        )

        sourceIndex[sourceId] = source

        for ((attributeId, attribute) in source.attributes) {
            affected?.add(attributeId)
            setAttr(source, attribute)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> setAttr(
        source: AttributeSourceInfo,
        attribute: AttributeValue<T>,
        capture: Capture<*> = attribute.capture
    ) {
        val state = attributeIndex.computeIfAbsent(attribute.attributeId) {
            AttributeState(capture)
        } as AttributeState<T>
        state.put(source, attribute.status)
    }

    private fun removeAttr(attributeId: String, sourceId: String) {
        val state = attributeIndex[attributeId] ?: return
        state.remove(sourceId)
        if (state.isEmpty()) {
            attributeIndex.remove(attributeId)
        }
    }

    data class AttributeSourceDiff(
        val affectedAttributes: Set<String>,
        val changedSources: Set<String>
    )

    data class AttributeSourceRemoveResult(
        val success: Boolean,
        val affectedAttributes: Set<String>
    )

    companion object {

        fun from(snapshot: AttributeEngineSnapshot): AttributeEngineState {
            val state = AttributeEngineState()

            for ((sourceId, source) in snapshot.sources) {
                state.sourceIndex[sourceId] = source
                state.sequence = maxOf(state.sequence, source.sequence)

                for (attribute in source.attributes.values) {
                    val capture = snapshot.capture(attribute.attributeId) ?: attribute.capture
                    state.setAttr(source, attribute, capture)
                }
            }

            return state
        }
    }

}
