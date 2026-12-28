package github.mkbaka.assiya.common.formula

import github.mkbaka.assiya.common.base.Status
import java.util.function.DoubleBinaryOperator

/**
 * 配置加载时展开一个 placeholder 的依赖. 每个步骤只引用之前的结果, 同名依赖共用一个槽位.
 */
class BoundFormula private constructor(
    private val steps: Array<Step>,
    private val result: Int
) {

    fun invoke(status: Status<*>): Double {
        val values = DoubleArray(steps.size)
        for (i in steps.indices) {
            val step = steps[i]
            values[i] = when {
                step.operation != null -> step.operation.applyAsDouble(
                    if (step.left < 0) 0.0 else values[step.left],
                    values[step.right]
                )

                step.variable != null -> {
                    val value = status[step.variable]
                    if (value == null) step.number else value.toFormulaNumber()
                }

                else -> step.number
            }
        }
        return values[result]
    }

    private class Step(
        val variable: String? = null,
        val number: Double = 0.0,
        val operation: DoubleBinaryOperator? = null,
        val left: Int = -1,
        val right: Int = -1
    )

    private class Binder(
        private val defaults: Map<String, Double>,
        private val formulas: Map<String, Formula>
    ) {

        private val steps = arrayListOf<Step>()
        private val slots = hashMapOf<String, Int?>()

        fun bind(formula: Formula): BoundFormula? {
            val result = expand(formula, 0) ?: return null
            return BoundFormula(steps.toTypedArray(), result)
        }

        private fun expand(formula: Formula, depth: Int): Int? {
            if (depth > MAX_DEPTH) return null
            val stack = IntArray(formula.postfix.size)
            var size = 0
            for (token in formula.postfix) {
                val slot = when (token) {
                    is FormulaToken.Literal -> append(Step(number = token.value))
                    is FormulaToken.Variable -> variable(token.name, depth) ?: return null
                    is FormulaToken.Op -> {
                        val operator = token.operator
                        val required = if (operator.unary) 1 else 2
                        if (size < required) return null
                        val right = stack[--size]
                        val left = if (operator.unary) -1 else stack[--size]
                        append(Step(operation = operator.operation, left = left, right = right))
                    }

                    is FormulaToken.Fn -> {
                        if (size < token.function.params) return null
                        val right = stack[--size]
                        val left = stack[--size]
                        append(Step(operation = token.function.operation, left = left, right = right))
                    }
                }
                stack[size++] = slot
            }
            return if (size == 1) stack[0] else null
        }

        private fun variable(name: String, depth: Int): Int? {
            // 已登记但尚无结果槽位时遇到循环依赖, 交给原求值路径按需报错.
            if (name in slots) return slots[name]
            val default = defaults[name]
            val slot = if (default != null) {
                append(Step(variable = name, number = default))
            } else {
                val dependency = formulas[name] ?: return null
                slots[name] = null
                expand(dependency, depth + 1) ?: return null
            }
            slots[name] = slot
            return slot
        }

        private fun append(step: Step): Int {
            steps.add(step)
            return steps.lastIndex
        }

    }

    companion object {

        private const val MAX_DEPTH = 64

        fun bind(formula: Formula, defaults: Map<String, Double>, formulas: Map<String, Formula>): BoundFormula? {
            return Binder(defaults, formulas).bind(formula)
        }

    }

}
