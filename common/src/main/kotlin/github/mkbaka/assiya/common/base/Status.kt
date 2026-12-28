package github.mkbaka.assiya.common.base

import java.util.Collections

/**
 * 匹配/提取后的结果
 *
 * capture id 指向读取后的值
 * 读取后就应该是不可变对象了 可以异步随便读
 */
data class Status<T : Any> private constructor(
    private val values: Map<String, T>
) {

    // 只复用已持有独立只读 Map 的实例. 自定义字段值仍由提供者保证不可变.
    private var owned = false

    constructor(vararg values: Pair<String, T>) : this(Collections.unmodifiableMap(values.toMap())) {
        owned = true
    }

    internal fun frozen(): Status<T> {
        return if (owned) this else copy()
    }

    val isEmpty: Boolean get() = values.isEmpty()

    val entries: Set<Map.Entry<String, T>> get() = values.entries

    operator fun get(captureId: String): T? = values[captureId]

    fun copy(): Status<T> {
        return of(values)
    }

    companion object {

        fun <T : Any> empty(): Status<T> = of(emptyMap())

        fun <T : Any> of(map: Map<String, T>): Status<T> {
            val safe = when (map.size) {
                0 -> emptyMap()
                1 -> map.entries.first().let { Collections.singletonMap(it.key, it.value) }
                else -> Collections.unmodifiableMap(LinkedHashMap(map))
            }
            return Status(safe).also { it.owned = true }
        }

    }

}
