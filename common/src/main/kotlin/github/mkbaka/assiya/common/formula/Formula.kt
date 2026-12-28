package github.mkbaka.assiya.common.formula

class Formula(
    val id: String,
    internal val postfix: List<FormulaToken>
) {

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
                    stack[size++] = value.toFormulaNumber()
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

internal fun Any.toFormulaNumber(): Double = if (this is Double) this else toString().toDouble()

sealed interface FormulaToken {

    data class Literal(val value: Double) : FormulaToken

    data class Variable(val name: String) : FormulaToken

    data class Op(val operator: FormulaOperator) : FormulaToken

    data class Fn(val function: FormulaFunction) : FormulaToken

}
