package github.mkbaka.assiya.common.formula

import java.util.concurrent.ThreadLocalRandom
import java.util.function.DoubleBinaryOperator

/**
 * 内置函数
 */
enum class FormulaFunction(
    val id: String,
    internal val operation: DoubleBinaryOperator
) {

    RANDOM("random", { from, to -> from + (to - from) * ThreadLocalRandom.current().nextDouble() }),

    MIN("min", { a, b -> minOf(a, b) }),

    MAX("max", { a, b -> maxOf(a, b) }),

    ;

    val params = 2
    val apply: (List<Double>) -> Double = { operation.applyAsDouble(it[0], it[1]) }

    companion object {

        private val byId = entries.associateBy { it.id }

        fun of(id: String): FormulaFunction? = byId[id]

    }

}
