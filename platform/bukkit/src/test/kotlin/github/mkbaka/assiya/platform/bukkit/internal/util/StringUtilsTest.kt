package github.mkbaka.assiya.platform.bukkit.internal.util

import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.colored
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.format
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.replaceVariables
import github.mkbaka.assiya.platform.bukkit.internal.util.StringUtils.uncolored
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class StringUtilsTest {

    @Test
    fun bothVariableOverloadsPreserveUnknownAndUnfinishedTokens() {
        val template = "] [x][x] [missing] [] [[x] [open"
        val variables = mapOf("x" to "[y]", "" to "empty", "[x" to "inner")
        val expected = "] [y][y] [missing] empty inner [open"
        val keys = arrayListOf<String>()
        assertEquals(expected, template.replaceVariables(variables, '[', ']'))
        assertEquals(expected, template.replaceVariables('[', ']') { key ->
            keys += key
            variables[key]
        })
        assertEquals(listOf("x", "x", "missing", "", "[x"), keys)
        assertEquals("/", "{a}/{b}".replaceVariables { "" })
    }

    @Test
    fun unchangedTemplatesAndPlainStringsReturnTheOriginalText() {
        val plain = "plain {unknown} {unfinished"
        assertSame(plain, plain.replaceVariables { null })
        assertSame(plain, plain.replaceVariables(emptyMap(), '$', '$'))
        assertFailsWith<IllegalArgumentException> { plain.replaceVariables('$', '$') { null } }
        assertFailsWith<IllegalArgumentException> { plain.replaceVariables(mapOf("a" to "b"), '$', '$') }
        assertSame(plain, plain.colored())
        assertSame(plain, plain.uncolored())
        assertEquals("§aOK", "&aOK".colored())
        assertEquals("OK", "§aOK".uncolored())
    }

    @Test
    fun integerFastPathKeepsTheHalfUpContractAcrossTypesAndScales() {
        val values = listOf<Number>(
            0.0, -0.0, -23.0, 999999999999999.0, 1e15, -1e15, 1e18,
            2.675, -1.005, 2.0f, Long.MAX_VALUE, BigDecimal("123456789012345678.995")
        )
        for (value in values) {
            for (digits in listOf(-1, 0, 2, 4)) {
                val expected = BigDecimal(value.toString()).setScale(digits, RoundingMode.HALF_UP).toString()
                assertEquals(expected, value.format(digits))
            }
        }
        assertFailsWith<NumberFormatException> { Double.NaN.format(2) }
    }
}
