package github.mkbaka.assiya.common.formula

import kotlin.math.pow

/**
 * 运算符
 */
enum class FormulaOperator(
    val symbol: Char,
    val priority: Int,
    val rightAssociative: Boolean = false,
    val unary: Boolean = false,
    internal val operation: java.util.function.DoubleBinaryOperator
) {

    ADD('+', 1, operation = { l, r -> l + r }),
    SUBTRACT('-', 1, operation = { l, r -> l - r }),
    MULTIPLY('*', 2, operation = { l, r -> l * r }),
    DIVIDE('/', 2, operation = { l, r -> l / r }),
    REMAINDER('%', 2, operation = { l, r -> l % r }),
    POWER('^', 3, rightAssociative = true, operation = { l, r -> l.pow(r) }),
    NEGATE('-', 4, rightAssociative = true, unary = true, operation = { _, r -> -r }),

    ;

    val apply: (Double, Double) -> Double = operation::applyAsDouble

    companion object {

        private val binaryBySymbol = entries.filter { !it.unary }.associateBy { it.symbol }

        fun binaryOf(symbol: Char): FormulaOperator? = binaryBySymbol[symbol]

    }


}
