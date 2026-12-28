package github.mkbaka.assiya.common.formula

import github.mkbaka.assiya.common.base.Status
import java.util.function.DoubleBinaryOperator
import java.util.function.ToDoubleFunction

class Formula(
    val id: String,
    private val postfix: List<FormulaToken>
) {

    private class Step(
        val variable: String? = null,
        val number: Double = 0.0,
        val op: DoubleBinaryOperator? = null,
        val left: Int = -1,
        val right: Int = -1
    )

    // 仅由配置读取器在加载时调用。操作数引用前面的结果槽，栈按本次读取独享。
    fun bind(defaults: Map<String, Double>, formulas: Map<String, Formula>): ToDoubleFunction<Status<*>>? {
        val steps = arrayListOf<Step>()
        val slots = hashMapOf<String, Int>()
        fun emit(formula: Formula, depth: Int): Int? {
            if (depth > 64) return null
            val stack = IntArray(formula.postfix.size)
            var size = 0
            for (token in formula.postfix) {
                val step = when (token) {
                    is FormulaToken.Variable -> {
                        val name = token.name
                        val known = slots[name]
                        if (known != null) {
                            if (known < 0) return null // 循环引用保留原来的按需报错
                            stack[size++] = known
                            continue
                        }
                        val default = defaults[name]
                        if (default == null) {
                            slots[name] = -1
                            val slot = emit(formulas[name] ?: return null, depth + 1) ?: return null
                            slots[name] = slot
                            stack[size++] = slot
                            continue
                        }
                        slots[name] = steps.size
                        Step(variable = name, number = default)
                    }
                    is FormulaToken.Literal -> Step(number = token.value)
                    is FormulaToken.Op, is FormulaToken.Fn -> {
                        val unary = token is FormulaToken.Op && token.operator.unary
                        if (size < (if (unary) 1 else 2)) return null
                        val right = stack[--size]
                        val left = if (unary) -1 else stack[--size]
                        val op = if (token is FormulaToken.Op) token.operator.operation
                            else (token as FormulaToken.Fn).function.operation
                        Step(op = op, left = left, right = right)
                    }
                }
                stack[size++] = steps.size
                steps.add(step)
            }
            return if (size == 1) stack[0] else null
        }
        val result = emit(this, 0) ?: return null
        val code = steps.toTypedArray()
        return ToDoubleFunction { status ->
            val values = DoubleArray(code.size)
            for (i in code.indices) {
                val step = code[i]
                values[i] = when {
                    step.op != null -> step.op.applyAsDouble(
                        if (step.left < 0) 0.0 else values[step.left], values[step.right]
                    )
                    step.variable != null -> when (val value = status[step.variable]) {
                        null -> step.number
                        is Double -> value
                        else -> value.toString().toDouble()
                    }
                    else -> step.number
                }
            }
            values[result]
        }
    }

    fun invoke(resolve: (String) -> Any?): Double {
        val stack = DoubleArray(postfix.size)
        var size = 0
        for (token in postfix) {
            when (token) {
                // 明文数字直接入栈
                is FormulaToken.Literal -> stack[size++] = token.value

                // 解析变量后再入栈
                is FormulaToken.Variable -> {
                    val value = resolve(token.name)
                        ?: throw IllegalArgumentException("Formula $id has invalid variable ${token.name}")
                    stack[size++] = if (value is Double) value else value.toString().toDouble()
                }

                // 运算符
                is FormulaToken.Op -> {
                    val operator = token.operator
                    val right = stack[--size]
                    // 一元运算不需要左边的值 随便捏一个给他
                    // 二元则从栈里取另外一个值
                    val left = if (operator.unary) 0.0 else stack[--size]
                    stack[size++] = operator.operation.applyAsDouble(left, right)
                }

                // 函数调用
                is FormulaToken.Fn -> {
                    val right = stack[--size]
                    stack[size - 1] = token.function.operation.applyAsDouble(stack[size - 1], right)
                }
            }
        }

        // 一顿叽里咕噜操作之后 剩下的那个就是计算结果
        return stack[size - 1]
    }

}

sealed interface FormulaToken {

    data class Literal(val value: Double) : FormulaToken

    data class Variable(val name: String) : FormulaToken

    data class Op(val operator: FormulaOperator) : FormulaToken

    data class Fn(val function: FormulaFunction) : FormulaToken

}
