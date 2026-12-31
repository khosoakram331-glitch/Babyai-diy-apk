package com.example.core

import java.text.DecimalFormat
import kotlin.math.pow

data class MathResult(val expression: String, val value: Double, val formatted: String)

object MathEvaluator {
    private val decimalFormatter: ThreadLocal<DecimalFormat> =
        ThreadLocal.withInitial { DecimalFormat("#,##0.######") }

    private val percentOfRegex =
        Regex("(-?\\d+(?:\\.\\d+)?)\\s*%\\s*(?:of|ka|ki)\\s*(-?\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
    private val percentOfReverseRegex =
        Regex("(-?\\d+(?:\\.\\d+)?)\\s*(?:ka|of)\\s*(-?\\d+(?:\\.\\d+)?)\\s*(?:%|percent|feesad)", RegexOption.IGNORE_CASE)
    private val exprExtractRegex = Regex("[0-9().+\\-*/^%\\s]{3,}")

    private val dateLikeRegex = Regex("\\b\\d{4}-\\d{1,2}-\\d{1,2}\\b")
    private val phoneLikeRegex = Regex("\\b\\d{3,5}[-\\s]\\d{6,8}\\b")
    private val explicitMathHintRegex = Regex("\\b(calculate|calc|hisab|what is|solve|plus|minus|times|multiply|divided|divide|jama|zarb|zarrab|taqseem)\\b", RegexOption.IGNORE_CASE)
    private val mulBetweenDigitsRegex = Regex("(?<=\\d)\\s*[x×]\\s*(?=\\d)", RegexOption.IGNORE_CASE)

    fun tryEvaluateNatural(rawInput: String): MathResult? {
        val lower = rawInput.lowercase().trim()

        // Guard against dates (e.g. 2026-12-29) and phone numbers (e.g. 0300-1234567)
        val hasExplicitHint = explicitMathHintRegex.containsMatchIn(lower)
        if (!hasExplicitHint && (dateLikeRegex.containsMatchIn(lower) || phoneLikeRegex.containsMatchIn(lower))) {
            return null
        }

        // Direct "X% of Y" or "X% ka Y"
        percentOfRegex.find(lower)?.let { match ->
            val pct = match.groupValues[1].toDoubleOrNull() ?: return null
            val base = match.groupValues[2].toDoubleOrNull() ?: return null
            val value = (pct / 100.0) * base
            return MathResult("$pct% of $base", value, formatNumber(value))
        }

        // Roman Urdu / English "Y ka X percent" or "Y of X%"
        percentOfReverseRegex.find(lower)?.let { match ->
            val base = match.groupValues[1].toDoubleOrNull() ?: return null
            val pct = match.groupValues[2].toDoubleOrNull() ?: return null
            val value = (pct / 100.0) * base
            return MathResult("$pct% of $base", value, formatNumber(value))
        }

        val normalized = lower
            .replace("what is", " ")
            .replace("calculate", " ")
            .replace("calc", " ")
            .replace("hisab karo", " ")
            .replace("hisab", " ")
            .replace("batao", " ")
            .replace("kitna hota hai", " ")
            .replace("kitnay hotay hain", " ")
            .replace("plus", "+")
            .replace("jama", "+")
            .replace("minus", "-")
            .replace("kam karo", "-")
            .replace("multiplied by", "*")
            .replace("multiply by", "*")
            .replace("multiply", "*")
            .replace("times", "*")
            .replace("zarb", "*")
            .replace("zarrab", "*")
            .replace(mulBetweenDigitsRegex, "*")
            .replace("×", "*")
            .replace("divided by", "/")
            .replace("divide by", "/")
            .replace("divide", "/")
            .replace("taqseem", "/")
            .replace("÷", "/")
            .replace("?", " ")
            .replace("=", " ")
            .trim()

        // Only evaluate if there is at least one operator and two digits
        val match = exprExtractRegex.find(normalized)?.value?.trim() ?: return null
        if (!match.any { it in "+-*/^%" }) return null
        if (match.count { it.isDigit() } < 2) return null

        val clean = match.replace("\\s+".toRegex(), "")
        // Reject bare unary strings like "-12" unless explicit hint is given
        if (!hasExplicitHint && Regex("^-?\\d+(?:\\.\\d+)?$").matches(clean)) return null
        val value = runCatching { Parser(clean).parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return MathResult(clean, value, formatNumber(value))
    }

    fun evaluateStrict(expression: String): Result<MathResult> {
        val clean = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace("\\s+".toRegex(), "")
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Enter a math expression."))
        return runCatching {
            val value = Parser(clean).parse()
            if (value.isNaN() || value.isInfinite()) {
                throw ArithmeticException("Result is undefined or too large.")
            }
            MathResult(clean, value, formatNumber(value))
        }
    }

    private fun formatNumber(value: Double): String {
        val rounded = kotlin.math.round(value)
        return if (kotlin.math.abs(value - rounded) < 1e-9 && kotlin.math.abs(rounded) < 1e15) {
            DecimalFormat("#,##0").format(rounded.toLong())
        } else {
            (decimalFormatter.get() ?: DecimalFormat("#,##0.######")).format(value)
        }
    }

    private class Parser(private val str: String) {
        private var pos = -1
        private var ch = 0

        fun parse(): Double {
            nextChar()
            val x = parseExpression()
            if (pos < str.length) throw IllegalArgumentException("Unexpected character: '${ch.toChar()}'")
            return x
        }

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        private fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                when {
                    eat('*'.code) -> x *= parseFactor()
                    eat('/'.code) -> {
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Cannot divide by zero.")
                        x /= divisor
                    }
                    eat('%'.code) -> {
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("Cannot modulo by zero.")
                        x %= divisor
                    }
                    else -> return x
                }
            }
        }

        private fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()

            var x: Double
            val startPos = pos
            if (eat('('.code)) {
                x = parseExpression()
                if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis.")
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = str.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected token in expression.")
            }

            if (eat('^'.code)) x = x.pow(parseFactor())
            return x
        }
    }
}
