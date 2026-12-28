package github.mkbaka.assiya.platform.bukkit.internal.util

import org.bukkit.ChatColor
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object StringUtils {

    @JvmStatic
    fun String.isUUIDEZ(): Boolean {
        if (length != 36) return false

        if (this[8] != '-'
            || this[13] != '-'
            || this[18] != '-'
            || this[23] != '-'
        ) return false

        return true
    }

    @JvmStatic
    fun Number.format(digits: Int): String {
        if (this is Double && digits == 2 && abs(this) < 1e15) {
            val integer = toLong()
            if (this == integer.toDouble()) return "$integer.00"
        }
        return BigDecimal(toString()).setScale(digits, RoundingMode.HALF_UP).toString()
    }

    @JvmStatic
    fun String.colored(): String {
        if ('&' !in this) return this
        return ChatColor.translateAlternateColorCodes('&', this)
    }

    @JvmStatic
    fun String.uncolored(): String {
        if (ChatColor.COLOR_CHAR !in this) return this
        return ChatColor.stripColor(this)!!
    }

    @JvmStatic
    fun List<String>.colored(): List<String> {
        return map { it.colored() }
    }

    @JvmStatic
    fun List<String>.uncolored(): List<String> {
        return map { it.uncolored() }
    }

    @JvmStatic
    @JvmOverloads
    fun String.replaceVariables(
        variables: Map<String, String>,
        prefix: Char = '{',
        suffix: Char = '}'
    ): String {
        if (this.isEmpty() || variables.isEmpty()) {
            return this
        }

        return replaceVariables(prefix, suffix) { variables[it] }
    }

    @JvmStatic
    @JvmOverloads
    inline fun String.replaceVariables(
        prefix: Char = '{',
        suffix: Char = '}',
        resolve: (String) -> String?
    ): String {
        if (isEmpty()) return this
        require(prefix != suffix) { "Prefix and suffix must be different characters" }

        var result: StringBuilder? = null
        var copied = 0
        scanVariables(prefix, suffix) { start, end, key ->
            val value = resolve(key)
            if (value != null) {
                val output = result ?: StringBuilder(length + 16).also { result = it }
                output.append(this, copied, start).append(value)
                copied = end + 1
            }
        }
        return result?.append(this, copied, length)?.toString() ?: this
    }

    @PublishedApi
    internal inline fun String.scanVariables(prefix: Char, suffix: Char, visit: (Int, Int, String) -> Unit) {
        var start = indexOf(prefix)
        while (start >= 0) {
            val end = indexOf(suffix, start + 1)
            if (end < 0) break
            visit(start, end, substring(start + 1, end))
            start = indexOf(prefix, end + 1)
        }
    }

}
