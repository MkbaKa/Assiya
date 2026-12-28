package github.mkbaka.assiya.common.engine.snapshot

import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.source.AttributeSourceInfo

data class AttributeEngineSnapshot(
    // 属性 -> 值
    val attributes: Map<String, Status<*>>,
    // 属性源
    val sources: Map<String, AttributeSourceInfo>,
) {
    // 公开构造与 data class 的 copy 均无发布标记，仍按来源重建。
    private var present: Set<String>? = null
    private var presenceBits = 0L
    internal var dynamic: Set<String> = emptySet()
        private set

    internal fun markPublished(ids: Set<String>, dynamicIds: Set<String>) {
        // 只快速排除不存在的属性，哈希冲突仍回到精确集合判断。
        var bits = 0L
        var sameKeys = ids.size == attributes.size
        for (id in ids) {
            bits = bits or (1L shl id.hashCode())
            if (sameKeys && id !in attributes) sameKeys = false
        }
        presenceBits = bits
        // 如果有贡献但合并结果为空，仍须单独保留该 id。不能保存工作草稿的键视图。
        present = if (sameKeys) attributes.keys else ids.toSet()
        dynamic = dynamicIds
    }

    fun isPublished() = present != null
    fun containsContribution(id: String) =
        presenceBits and (1L shl id.hashCode()) != 0L && present?.contains(id) == true
    fun canReadMerged(id: String) = isPublished() && id !in dynamic

    fun isEmpty() = sources.isEmpty() && attributes.isEmpty()

    fun read(attributeId: String, captureId: String) = attributes[attributeId]?.get(captureId)

    operator fun get(attributeId: String) = attributes[attributeId]

    companion object {

        @JvmStatic
        val EMPTY = AttributeEngineSnapshot(
            attributes = emptyMap(),
            sources = emptyMap()
        ).also { it.markPublished(emptySet(), emptySet()) }

    }

}
