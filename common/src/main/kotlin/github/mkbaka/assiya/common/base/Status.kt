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

    // data class 的 JVM copy(Map) 可由 Java 传入可变表。仅复用自身工厂创建的实例。
    private var owned = false

    constructor(vararg values: Pair<String, T>) : this(Collections.unmodifiableMap(values.toMap())) {
        owned = true
    }

    internal fun frozen(): Status<T> {
        for ((key, value) in entries) {
            require(value is String || value is Double || value is Float || value is Long ||
                value is Int || value is Short || value is Byte || value is Boolean || value is Char) {
                "Unsupported mutable or custom field $key"
            }
        }
        return if (owned) this else copy()
    }

    val isEmpty: Boolean get() = values.isEmpty()

    val entries: Set<Map.Entry<String, T>> get() = values.entries

    internal fun forEachValue(action: java.util.function.BiConsumer<String, T>) = values.forEach(action)

    operator fun get(captureId: String): T? = values[captureId]

    fun copy(): Status<T> {
        return of(values)
    }

    companion object {

        fun <T : Any> empty(): Status<T> = Status(emptyMap())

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
