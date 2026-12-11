package com.orga.app.agent

/**
 * Safe arithmetic evaluator: numbers, + - * / %, parentheses, unary minus,
 * power ^ and functions sqrt/abs/min/max/floor/ceil/round. No eval, no letters
 * other than function names. Throws IllegalArgumentException (French) on error.
 */
object Calculator {

    fun evaluate(expression: String): Double {
        val parser = Parser(expression)
        val value = parser.parseExpression()
        parser.skipSpaces()
        if (!parser.atEnd()) throw IllegalArgumentException("Expression invalide à la position ${parser.pos}")
        if (value.isNaN() || value.isInfinite()) throw IllegalArgumentException("Résultat invalide")
        return value
    }

    fun format(value: Double): String {
        if (value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15) {
            return value.toLong().toString()
        }
        return String.format(java.util.Locale.US, "%.6f", value).trimEnd('0').trimEnd('.')
    }

    private class Parser(private val input: String) {
        var pos = 0

        fun atEnd(): Boolean = pos >= input.length
        fun skipSpaces() { while (pos < input.length && input[pos].isWhitespace()) pos++ }

        private fun peek(): Char? {
            skipSpaces()
            return if (atEnd()) null else input[pos]
        }

        private fun expect(char: Char) {
            skipSpaces()
            if (atEnd() || input[pos] != char) throw IllegalArgumentException("« $char » attendu à la position $pos")
            pos++
        }

        fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                when (peek()) {
                    '+' -> { pos++; value += parseTerm() }
                    '-' -> { pos++; value -= parseTerm() }
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                when (peek()) {
                    '*' -> { pos++; value *= parseFactor() }
                    '/' -> {
                        pos++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw IllegalArgumentException("Division par zéro")
                        value /= divisor
                    }
                    '%' -> {
                        pos++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw IllegalArgumentException("Division par zéro")
                        value %= divisor
                    }
                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double {
            var base = parseUnary()
            if (peek() == '^') {
                pos++
                base = Math.pow(base, parseFactor())
            }
            return base
        }

        private fun parseUnary(): Double = when (peek()) {
            '-' -> { pos++; -parseUnary() }
            '+' -> { pos++; parseUnary() }
            else -> parsePrimary()
        }

        private fun parsePrimary(): Double {
            if (peek() == '(') {
                pos++
                val value = parseExpression()
                expect(')')
                return value
            }
            if (peek()?.isDigit() == true || peek() == '.') return parseNumber()
            val name = parseIdentifier() ?: throw IllegalArgumentException("Nombre ou fonction attendu à la position $pos")
            expect('(')
            val args = mutableListOf(parseExpression())
            while (peek() == ',') {
                pos++
                args.add(parseExpression())
            }
            expect(')')
            return when (name.lowercase()) {
                "sqrt" -> { requireArgCount(name, args, 1); if (args[0] < 0) throw IllegalArgumentException("Racine carrée d'un négatif"); kotlin.math.sqrt(args[0]) }
                "abs" -> { requireArgCount(name, args, 1); kotlin.math.abs(args[0]) }
                "min" -> { if (args.isEmpty()) throw IllegalArgumentException("min() sans argument"); args.minOrNull()!! }
                "max" -> { if (args.isEmpty()) throw IllegalArgumentException("max() sans argument"); args.maxOrNull()!! }
                "floor" -> { requireArgCount(name, args, 1); kotlin.math.floor(args[0]) }
                "ceil" -> { requireArgCount(name, args, 1); kotlin.math.ceil(args[0]) }
                "round" -> { requireArgCount(name, args, 1); kotlin.math.round(args[0]) }
                else -> throw IllegalArgumentException("Fonction inconnue : $name")
            }
        }

        private fun requireArgCount(name: String, args: List<Double>, expected: Int) {
            if (args.size != expected) throw IllegalArgumentException("$name() attend $expected argument(s)")
        }

        private fun parseNumber(): Double {
            skipSpaces()
            val start = pos
            var seenDigit = false
            while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) {
                if (input[pos].isDigit()) seenDigit = true
                pos++
            }
            if (!seenDigit) throw IllegalArgumentException("Nombre invalide à la position $start")
            return input.substring(start, pos).toDoubleOrNull()
                ?: throw IllegalArgumentException("Nombre invalide : ${input.substring(start, pos)} (utilise . pour la décimale)")
        }

        private fun parseIdentifier(): String? {
            skipSpaces()
            val start = pos
            while (pos < input.length && input[pos].isLetter()) pos++
            return if (pos > start) input.substring(start, pos) else null
        }
    }
}
