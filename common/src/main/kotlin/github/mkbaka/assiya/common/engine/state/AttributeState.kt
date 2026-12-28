package github.mkbaka.assiya.common.engine.state

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.source.AttributeSourceInfo
import github.mkbaka.assiya.common.source.AttributeValue

/**
 * 属性总状态
 *      可能有各种 "源" 贡献了各种各样的值
 */
class AttributeState<T : Any>(
    private var capture: Capture<T>
) {

    private var contributors = linkedMapOf<String, Contributor<T>>()
    private var shared = false
    private var rulesChanged = false

    // 草稿与候选先共享不可变贡献表，任何一方第一次写入时分离。
    private fun writable(): MutableMap<String, Contributor<T>> {
        if (shared) {
            contributors = LinkedHashMap(contributors)
            shared = false
        }
        return contributors
    }

    internal fun putValue(info: AttributeSourceInfo, value: AttributeValue<T>) {
        if (value.capture !== capture) rulesChanged = true
        put(info, value.status)
    }

    // 按最终贡献集合选取操作，允许同批切换整组规则，拒绝同一属性混用。
    @Suppress("UNCHECKED_CAST")
    internal fun reconcile(id: String, sources: Map<String, AttributeSourceInfo>): Boolean {
        if (!rulesChanged) return capture.reusable
        val first = sources.getValue(contributors.keys.first()).attributes.getValue(id).capture
        for (key in contributors.keys) {
            require(first.compatible(sources.getValue(key).attributes.getValue(id).capture)) {
                "Incompatible capture rules for $id"
            }
        }
        capture = first as Capture<T>
        rulesChanged = false
        return first.reusable
    }

    fun put(info: AttributeSourceInfo, status: Status<T>) {
        writable()[info.sourceId] = Contributor(
            priority = info.priority,
            sequence = info.sequence,
            status = status
        )
    }

    operator fun contains(info: AttributeSourceInfo): Boolean = contributors.containsKey(info.sourceId)

    fun sourceIds(): List<String> = contributors.keys.toList()

    fun remove(sourceId: String) = writable().remove(sourceId) != null

    fun isEmpty() = contributors.isEmpty()

    fun copy(): AttributeState<T> {
        return AttributeState(capture).also { result ->
            shared = true
            result.shared = true
            result.contributors = contributors
            result.rulesChanged = rulesChanged
        }
    }

    fun snapshot(): Status<T> {
        return snapshot(null)
    }

    fun snapshot(additional: AttributeState<T>?): Status<T> {
        val values = ArrayList<Contributor<T>>(
            contributors.size + (additional?.contributors?.size ?: 0)
        )

        values.addAll(contributors.values)

        if (additional != null) {
            values.addAll(additional.contributors.values)
        }

        values.sortWith { a, b ->
            val order = a.priority.compareTo(b.priority)
            if (order == 0) a.sequence.compareTo(b.sequence) else order
        }
        return capture.mergeValues(values) { it.status }
    }

    private class Contributor<T : Any>(
        val priority: Int,
        val sequence: Long,
        val status: Status<T>
    )

}
