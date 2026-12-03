package com.fieldphoto.app

import java.math.BigDecimal
import java.math.MathContext

internal val fractionPattern = Regex("""\(([^()\r\n]+)\)/\(([^()\r\n]+)\)|\[([^\[\]\r\n]+)\]/\[([^\[\]\r\n]+)\]""")
private val separatedDigits = Regex("""[0-9.]\s+[0-9.]""")

internal fun calculateNoteFormula(expression: String): String {
    require(expression.length in 1..512 && !separatedDigits.containsMatchIn(expression))
    val formula = fractionPattern.replace(expression) { "(${it.value})" }.filterNot { it.isWhitespace() }
    return FormulaParser(formula).parse().stripTrailingZeros().toPlainString()
}

internal fun formulaLineResult(line: String): String? {
    val expression = line.substringBefore('=').trim()
    if (expression.none { it in "+−-×xX*/÷" }) return null
    return try {
        calculateNoteFormula(expression)
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

internal fun saveLatestFormulaResult(content: String): String {
    val lastLine = content.substringAfterLast('\n')
    val result = formulaLineResult(lastLine) ?: return content
    return content.dropLast(lastLine.length) + lastLine.substringBefore('=').trimEnd() + " = " + result
}

private class FormulaParser(private val formula: String) {
    private var position = 0
    private val precision = MathContext.DECIMAL128

    fun parse(): BigDecimal {
        val result = sum()
        require(position == formula.length)
        return result
    }

    private fun sum(): BigDecimal {
        var result = product()
        while (true) {
            result = when (current()) {
                '+' -> { position++; result.add(product(), precision) }
                '-', '−' -> { position++; result.subtract(product(), precision) }
                else -> return result
            }
        }
    }

    private fun product(): BigDecimal {
        var result = operand()
        while (true) {
            result = when (current()) {
                '*', '×', 'x', 'X' -> { position++; result.multiply(operand(), precision) }
                '/', '÷' -> { position++; result.divide(operand(), precision) }
                else -> return result
            }
        }
    }

    private fun operand(): BigDecimal {
        return when (current()) {
            '+' -> { position++; operand() }
            '-', '−' -> { position++; operand().negate() }
            '(' -> group(')')
            '[' -> group(']')
            else -> number()
        }
    }

    private fun group(close: Char): BigDecimal {
        position++
        val result = sum()
        require(current() == close)
        position++
        return result
    }

    private fun number(): BigDecimal {
        val start = position
        while (current()?.let { it in '0'..'9' || it == '.' } == true) position++
        return formula.substring(start, position).toBigDecimal(precision)
    }

    private fun current(): Char? = formula.getOrNull(position)
}

