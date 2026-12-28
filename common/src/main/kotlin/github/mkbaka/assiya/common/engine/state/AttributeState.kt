package github.mkbaka.assiya.common.engine.state

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.source.AttributeSourceInfo

/**
 * 属性总状态
 *      可能有各种 "源" 贡献了各种各样的值
 */
class AttributeState<T : Any>(
    internal val capture: Capture<T>
) {

    private var contributors = linkedMapOf<String, Contributor<T>>()
    private var shared = false

    // 草稿和候选共享旧表. 任意一方首次写入时只复制该属性的贡献者.
    private fun writable(): MutableMap<String, Contributor<T>> {
        if (shared) {
            contributors = LinkedHashMap(contributors)
            shared = false
        }
        return contributors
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

        values.sortWith(
            compareBy<Contributor<T>> { it.priority }
                .thenBy { it.sequence }
        )

        return capture.merge(values.map { it.status })
    }

    private class Contributor<T : Any>(
        val priority: Int,
        val sequence: Long,
        val status: Status<T>
    )

}
