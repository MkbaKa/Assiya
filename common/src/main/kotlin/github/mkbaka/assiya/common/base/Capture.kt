package github.mkbaka.assiya.common.base

import github.mkbaka.assiya.common.operation.Operation
import github.mkbaka.assiya.common.operation.NumberOperations
import github.mkbaka.assiya.common.operation.TextOperations
import java.util.Collections

/**
 * 读取方式与其合并行为
 */
class Capture<T : Any>(
    operations: Map<String, Entry<T>>
) {
    private val operations = Collections.unmodifiableMap(LinkedHashMap(operations))

    // 自定义操作可能依赖外部状态，不能复用提交时的合并结果。
    internal val reusable = operations.values.all {
        val op = it.operation as Operation<*>
        op === NumberOperations.Add || op === NumberOperations.Multiply ||
            op === NumberOperations.Min || op === NumberOperations.Max ||
            op === TextOperations.Append || op === TextOperations.Override || op === TextOperations.Skip
    }

    internal fun compatible(other: Capture<*>) = this === other || operations == other.operations

    val ids: Set<String> get() = operations.keys

    operator fun get(capture: String) = operations[capture]

    operator fun contains(capture: String) = operations.containsKey(capture)

    fun merge(vararg incoming: Status<T>): Status<T> {
        return merge(incoming.asIterable())
    }

    fun merge(incoming: Iterable<Status<T>>): Status<T> = mergeValues(incoming) { it }

    internal fun <V> mergeValues(incoming: Iterable<V>, status: (V) -> Status<T>): Status<T> {
        val merged = linkedMapOf<String, T>()
        val accept = java.util.function.BiConsumer<String, T> { id, value ->
            merged[id] = operations[id]?.operation?.merge(merged[id], value) ?: value
        }
        for (item in incoming) status(item).forEachValue(accept)
        return Status.of(merged)
    }

    data class Entry<T : Any>(
        val operation: Operation<T>,
        val value: Value<T>
    )

    companion object{

        @Suppress("UNCHECKED_CAST")
        fun of(entries: Map<String, Entry<*>>): Capture<Any> {
            return Capture(entries as Map<String, Entry<Any>>)
        }

    }

}
