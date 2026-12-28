package github.mkbaka.assiya.common.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FormulaCompilerTest {

    @Test
    fun functionKeepsPreviousOperands() {
        val formula = FormulaCompiler.compile("damage", "100 + max(20, 30)")
        assertEquals(130.0, formula.invoke { null })
    }

    @Test
    fun nestedFunctionsKeepOuterArguments() {
        val formula = FormulaCompiler.compile("damage", "100 - min(40, max(20, 30))")
        assertEquals(70.0, formula.invoke { null })
    }

    @Test
    fun rejectsWrongArgumentCounts() {
        for (expression in listOf("max(20)", "100 + max(20)", "max(20, 30, 40)")) {
            assertFailsWith<IllegalArgumentException>(expression) {
                FormulaCompiler.compile("damage", expression)
            }
        }
    }

}
