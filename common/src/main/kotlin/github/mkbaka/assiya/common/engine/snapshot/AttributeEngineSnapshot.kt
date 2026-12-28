package github.mkbaka.assiya.common.engine.snapshot

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.engine.state.AttributeState
import github.mkbaka.assiya.common.source.AttributeSourceInfo

data class AttributeEngineSnapshot(
    // 属性 -> 值
    val attributes: Map<String, Status<*>>,
    // 属性源
    val sources: Map<String, AttributeSourceInfo>,
) {

    // 发布时记录属性实际沿用的合并规则. 手工构造和 copy 均不继承发布标记.
    private var captures: Map<String, Capture<*>>? = null
    private val present: Set<String>?
        get() = captures?.keys
    private var presenceBits = 0L

    internal fun markPublished(attributeIndex: Map<String, AttributeState<*>>) {
        // 即使合并后没有字段, 仍可能有贡献者. 不保留可变的引擎索引.
        var bits = 0L
        captures = attributeIndex.mapValues { (id, state) ->
            bits = bits or (1L shl id.hashCode())
            state.capture
        }
        presenceBits = bits
    }

    internal fun capture(id: String): Capture<*>? = captures?.get(id)

    fun isPublished() = captures != null

    fun containsContribution(id: String): Boolean {
        if (!isPublished()) {
            return sources.values.any { source -> source.attributes.values.any { it.attributeId == id } }
        }
        // 相同位可能对应多个属性, 只有位为 0 时能直接排除.
        return presenceBits and (1L shl id.hashCode()) != 0L && present?.contains(id) == true
    }

    fun isEmpty() = sources.isEmpty() && attributes.isEmpty()

    fun read(attributeId: String, captureId: String) = attributes[attributeId]?.get(captureId)

    operator fun get(attributeId: String) = attributes[attributeId]

    companion object {

        @JvmStatic
        val EMPTY = AttributeEngineSnapshot(
            attributes = emptyMap(),
            sources = emptyMap()
        ).also { it.markPublished(emptyMap()) }

    }

}
