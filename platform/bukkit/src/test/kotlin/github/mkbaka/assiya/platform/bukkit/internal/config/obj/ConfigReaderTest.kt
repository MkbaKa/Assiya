package github.mkbaka.assiya.platform.bukkit.internal.config.obj

import github.mkbaka.assiya.common.base.Capture
import github.mkbaka.assiya.common.base.Status
import github.mkbaka.assiya.common.base.Value
import github.mkbaka.assiya.common.formula.FormulaCompiler
import github.mkbaka.assiya.common.operation.NumberOperations
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ConfigReaderTest {

    private val capture = Capture.of(
        mapOf(
            "base" to Capture.Entry(NumberOperations.Add, Value.Number),
            "multiplier" to Capture.Entry(NumberOperations.Multiply, Value.Number)
        )
    )

    private fun reader(vararg expressions: Pair<String, String>): ConfigReader {
        val formulas = expressions.associate { (name, expression) ->
            name to FormulaCompiler.compile(name, expression)
        }
        return ConfigReader("damage", capture, emptyList(), capture.ids, formulas, bind = true)
    }

    @Test
    fun numericCapturesTakePrecedenceInsideFormulasAndKeepOperationDefaults() {
        val reader = reader("base" to "99", "total" to "(<base> + 10) * <multiplier>")
        val empty = Status.empty<Any>()
        val filled = Status("base" to 5.0, "multiplier" to 2.0)
        assertEquals(99.0, reader.read(empty, "base"))
        assertEquals(10.0, reader.read(empty, "total"))
        assertEquals(30.0, reader.read(filled, "total"))
        assertEquals(10.0, reader.evaluate(empty).read("total"))
        assertEquals(30.0, reader.evaluate(filled).read("total"))
    }

    @Test
    fun explicitEvaluationSharesTheSameRandomResultAcrossReads() {
        val reader = reader("roll" to "random(0, 1)", "total" to "<roll> + <roll>")
        val evaluation = reader.evaluate(Status.empty<Any>())
        val total = evaluation.read("total")
        val roll = evaluation.read("roll") as Double
        assertEquals(roll + roll, total)
        assertEquals(total, evaluation.read("total"))
    }

    @Test
    fun unavailableBindingsReportOnlyWhenReadAndAllowRetryAfterFailure() {
        val reader = reader("a" to "<b>", "b" to "<a>", "missing" to "<unknown>", "ok" to "42")
        val status = Status("unknown" to 7.0)
        assertEquals(42.0, reader.read(status, "ok"))
        assertFailsWith<IllegalStateException> { reader.read(status, "a") }
        assertFailsWith<IllegalArgumentException> { reader.read(status, "missing") }

        val evaluation = reader.evaluate(status)
        repeat(2) {
            val failure = assertFailsWith<IllegalArgumentException> { evaluation.read("missing") }
            assertTrue(failure.message.orEmpty().contains("unknown"))
        }
    }

}
