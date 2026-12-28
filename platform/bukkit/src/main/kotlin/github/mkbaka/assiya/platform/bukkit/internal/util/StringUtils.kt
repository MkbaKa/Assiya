package github.mkbaka.assiya.platform.bukkit.internal.util

import org.bukkit.ChatColor
import java.math.BigDecimal
import java.math.RoundingMode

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
    fun Number.format(digits: Int): String = BigDecimal(toString()).setScale(digits, RoundingMode.HALF_UP).toString()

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

        require(prefix != suffix) { "Prefix and suffix must be different characters" }
        return expand(prefix, suffix) { variables[it] }
    }

    internal inline fun String.expand(prefix: Char, suffix: Char, resolve: (String) -> String?): String {
        var start = indexOf(prefix)
        if (start < 0) return this
        val result = StringBuilder(length + 16)
        var copied = 0
        while (start >= 0) {
            val end = indexOf(suffix, start + 1)
            if (end < 0) break
            val value = resolve(substring(start + 1, end))
            if (value != null) {
                result.append(this, copied, start).append(value)
                copied = end + 1
            }
            start = indexOf(prefix, end + 1)
        }
        return if (copied == 0) this else result.append(this, copied, length).toString()
    }

}
