package com.harissabtulibur.harislauncher.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Evaluator aritmatika murni untuk kalkulator cepat di Unified Search.
 * Aman (tanpa eval / script engine), mendukung +, -, *, /, x, ×, ÷, koma/titik desimal, dan tanda kurung.
 */
object QuickCalcHelper {

    data class CalcResult(
        val expression: String,
        val formattedResult: String
    )

    private val ALLOWED_CHARS = Regex("^[0-9+\\-*/().]+$")
    private val HAS_OPERATOR = Regex("[+\\-*/]")
    private val HAS_DIGIT = Regex("\\d")

    fun evaluate(raw: String): CalcResult? {
        val normalized = raw
            .trim()
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", ".")
            .replace(Regex("\\s+"), "")

        if (normalized.length < 3 || normalized.length > 64) return null
        if (!ALLOWED_CHARS.matches(normalized)) return null
        if (!HAS_OPERATOR.containsMatchIn(normalized.removePrefix("-"))) return null
        if (!HAS_DIGIT.containsMatchIn(normalized)) return null

        val parser = Parser(normalized)
        val value = parser.parseExpression()
        if (!parser.isAtEnd() || value.isNaN() || value.isInfinite()) return null

        val clean = if (abs(value) < 1e-12) 0.0 else value
        val symbols = DecimalFormatSymbols(Locale("id", "ID"))
        val formatter = DecimalFormat("#,##0.######", symbols)
        return CalcResult(
            expression = raw.trim(),
            formattedResult = formatter.format(clean)
        )
    }

    private class Parser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        fun parseExpression(): Double {
            var left = parseTerm()
            while (peek() == '+' || peek() == '-') {
                val op = input[pos++]
                val right = parseTerm()
                left = if (op == '+') left + right else left - right
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (peek() == '*' || peek() == '/') {
                val op = input[pos++]
                val right = parseFactor()
                left = if (op == '/') {
                    if (right == 0.0) Double.NaN else left / right
                } else {
                    left * right
                }
            }
            return left
        }

        private fun parseFactor(): Double {
            return when (peek()) {
                '+' -> {
                    pos++
                    parseFactor()
                }
                '-' -> {
                    pos++
                    -parseFactor()
                }
                '(' -> {
                    pos++
                    val value = parseExpression()
                    if (peek() != ')') return Double.NaN
                    pos++
                    value
                }
                else -> {
                    val start = pos
                    var dots = 0
                    while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                        if (input[pos] == '.') dots++
                        pos++
                    }
                    if (start == pos || dots > 1) return Double.NaN
                    input.substring(start, pos).toDoubleOrNull() ?: Double.NaN
                }
            }
        }
    }
}
