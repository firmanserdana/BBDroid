package dev.example.bbdroid.domain

import java.math.BigDecimal
import java.math.RoundingMode

enum class QuickToggleKind {
    FLASHLIGHT,
    DND,
    ROTATION,
    WIFI,
    BLUETOOTH,
    SETTINGS,
}

/** BB10-style Search instant actions: inline calculator, quick call/mail, or toggle shortcuts. */
sealed interface InstantAction {
    data class Calculate(val expression: String, val result: String) : InstantAction
    data class Call(val target: String) : InstantAction
    data class Mail(val target: String) : InstantAction
    data class Toggle(val kind: QuickToggleKind, val label: String) : InstantAction

    companion object {
        private val MATH_CHARS = Regex("""^[0-9+\-*/().%\s^]+$""")
        private val HAS_OPERATOR = Regex("""[+\-*/%^]""")
        private val PHONE_RE = Regex("""^[+]?[0-9(][0-9\s\-()]{4,}$""")

        /**
         * "100-25" is a sum and "555-1234" is a number to call. Without a minus or brackets it can only be a phone
         * number; otherwise it must look like one: international or trunk prefix, or 7+ digits ending in a group of 4+.
         */
        private fun isPhoneNumber(q: String): Boolean {
            if (!PHONE_RE.matches(q)) return false
            if (q.none { it == '-' || it == '(' }) return true
            if (q.startsWith('+') || q.startsWith('0')) return true
            return q.count(Char::isDigit) >= 7 && q.takeLastWhile(Char::isDigit).length >= 4 && !SPACED_MINUS.containsMatchIn(q)
        }
        private val SPACED_MINUS = Regex("""\s-\s""")

        fun parse(rawQuery: String): InstantAction? {
            val q = rawQuery.trim()
            if (q.isEmpty()) return null
            val lower = q.lowercase()

            when {
                lower.startsWith("call ") -> {
                    val target = q.substring(5).trim()
                    if (target.isNotEmpty()) return Call(target)
                }
                lower.startsWith("dial ") -> {
                    val target = q.substring(5).trim()
                    if (target.isNotEmpty()) return Call(target)
                }
                isPhoneNumber(q) -> return Call(q)
                lower.startsWith("mail ") || lower.startsWith("email ") -> {
                    val target = q.substringAfter(' ').trim()
                    if (target.isNotEmpty()) return Mail(target)
                }
                q.contains('@') && !q.contains(' ') && q.substringAfter('@').contains('.') ->
                    return Mail(q)
                lower in setOf("flashlight", "torch", "light") ->
                    return Toggle(QuickToggleKind.FLASHLIGHT, "Toggle flashlight")
                lower in setOf("dnd", "do not disturb", "mute") ->
                    return Toggle(QuickToggleKind.DND, "Toggle Do not disturb")
                lower in setOf("rotate", "rotation", "auto-rotate", "autorotate") ->
                    return Toggle(QuickToggleKind.ROTATION, "Toggle auto-rotate")
                lower in setOf("wifi", "wi-fi", "internet") ->
                    return Toggle(QuickToggleKind.WIFI, "Open Wi-Fi panel")
                lower in setOf("bluetooth", "bt") ->
                    return Toggle(QuickToggleKind.BLUETOOTH, "Open Bluetooth settings")
                lower in setOf("settings", "bbdroid settings") ->
                    return Toggle(QuickToggleKind.SETTINGS, "Open Settings")
            }

            if (MATH_CHARS.matches(q) && HAS_OPERATOR.containsMatchIn(q) && q.any { it.isDigit() }) {
                val value = evalExpression(q) ?: return null
                return Calculate(q, formatNumber(value))
            }
            return null
        }

        private fun formatNumber(value: Double): String {
            if (!value.isFinite()) return value.toString()
            val bd = BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros()
            return bd.toPlainString()
        }

        /** Safe recursive-descent arithmetic evaluator (`+ - * / ^ % ( )`). */
        internal fun evalExpression(expr: String): Double? {
            val parser = ExprParser(expr)
            val result = runCatching { parser.parse() }.getOrNull() ?: return null
            return result.takeIf { it.isFinite() }
        }

        private class ExprParser(private val s: String) {
            private var pos = 0

            fun parse(): Double {
                val v = parseAddSub()
                skipWs()
                require(pos == s.length) { "Unexpected char" }
                return v
            }

            private fun skipWs() {
                while (pos < s.length && s[pos].isWhitespace()) pos++
            }

            private fun parseAddSub(): Double {
                var v = parseMulDiv()
                while (true) {
                    skipWs()
                    v = when {
                        match('+') -> v + parseMulDiv()
                        match('-') -> v - parseMulDiv()
                        else -> return v
                    }
                }
            }

            private fun parseMulDiv(): Double {
                var v = parseUnary()
                while (true) {
                    skipWs()
                    when {
                        match('*') -> v *= parseUnary()
                        match('/') -> {
                            val rhs = parseUnary()
                            require(rhs != 0.0) { "Division by zero" }
                            v /= rhs
                        }
                        match('%') -> {
                            val rhs = parseUnary()
                            require(rhs != 0.0) { "Modulo by zero" }
                            v %= rhs
                        }
                        else -> return v
                    }
                }
            }

            private fun parseUnary(): Double {
                skipWs()
                return when {
                    match('+') -> parseUnary()
                    match('-') -> -parseUnary()
                    else -> parsePower()
                }
            }

            private fun parsePower(): Double {
                val base = parsePrimary()
                skipWs()
                return if (match('^')) Math.pow(base, parseUnary()) else base
            }

            private fun parsePrimary(): Double {
                skipWs()
                if (match('(')) {
                    val v = parseAddSub()
                    skipWs()
                    require(match(')')) { "Missing ')'" }
                    return v
                }
                val start = pos
                var seenDot = false
                while (pos < s.length) {
                    val c = s[pos]
                    if (c.isDigit()) {
                        pos++
                    } else if (c == '.' && !seenDot) {
                        seenDot = true
                        pos++
                    } else {
                        break
                    }
                }
                require(pos > start) { "Expected number" }
                return s.substring(start, pos).toDouble()
            }

            private fun match(c: Char): Boolean {
                if (pos < s.length && s[pos] == c) {
                    pos++
                    return true
                }
                return false
            }
        }
    }
}
