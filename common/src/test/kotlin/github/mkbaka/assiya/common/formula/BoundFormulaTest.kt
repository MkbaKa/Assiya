package github.mkbaka.assiya.common.formula

import github.mkbaka.assiya.common.base.Status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BoundFormulaTest {

    @Test
    fun reusesNamedDependenciesWithinOneReadOnly() {
        val formulas = mapOf(
            "roll" to FormulaCompiler.compile("roll", "random(0, 10)"),
            "alias" to FormulaCompiler.compile("alias", "<roll>")
        )
        val total = FormulaCompiler.compile("total", "<alias> - <roll> + max(-<bonus>, 3)")
        val bound = assertNotNull(BoundFormula.bind(total, mapOf("bonus" to 0.0), formulas))

        assertEquals(3.0, bound.invoke(Status.empty<Any>()))
        assertEquals(7.0, bound.invoke(Status("bonus" to "-7")))
        assertEquals(5.0, bound.invoke(Status("bonus" to -5.0)))
    }

    @Test
    fun unresolvedAndCyclicReferencesCannotBeBound() {
        val a = FormulaCompiler.compile("a", "<b>")
        val b = FormulaCompiler.compile("b", "<a>")
        assertNull(BoundFormula.bind(a, emptyMap(), emptyMap()))
        assertNull(BoundFormula.bind(a, emptyMap(), mapOf("a" to a, "b" to b)))
    }

}
