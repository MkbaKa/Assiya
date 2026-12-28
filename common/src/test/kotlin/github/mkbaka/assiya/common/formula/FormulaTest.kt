package github.mkbaka.assiya.common.formula

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FormulaTest {

    @Test
    fun respectsOperandOrderAndConvertsNumericValues() {
        val formula = FormulaCompiler.compile("damage", "(-<base> + 2 ^ 3 ^ 2) / 10 % 7")
        assertEquals(1.0, formula.invoke { "12" })
        assertEquals(1.0, formula.invoke { 12 })
    }

    @Test
    fun invalidVariableIdentifiesTheFormulaAndVariable() {
        val formula = FormulaCompiler.compile("damage", "100 + <bonus>")
        val failure = assertFailsWith<IllegalArgumentException> { formula.invoke { null } }
        assertTrue(failure.message.orEmpty().contains("damage"))
        assertTrue(failure.message.orEmpty().contains("bonus"))
    }

    @Test
    fun operatorsAndFunctionsAcceptTwoPrimitiveOperands() {
        assertEquals(6.0, FormulaOperator.SUBTRACT.operation.applyAsDouble(10.0, 4.0))
        assertEquals(-4.0, FormulaOperator.NEGATE.operation.applyAsDouble(10.0, 4.0))
        assertEquals(2, FormulaFunction.MIN.params)
        assertEquals(4.0, FormulaFunction.MIN.operation.applyAsDouble(10.0, 4.0))
        assertEquals(8.0, FormulaFunction.RANDOM.operation.applyAsDouble(8.0, 8.0))
    }

}
