/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/** Calculadora con parser propio (descenso recursivo). Nunca evalúa código. */
class CalcCommand : Command {
    override val name = "calc"
    override val aliases = listOf("bc", "=")
    override val summary = "Calculadora: + - * / % ^ !, paréntesis, funciones, pi, e, hexadecimal y binario"
    override val usage = "calc <expresión>"
    override val manual = """
        |calc — calculadora
        |
        |  calc 2*(3+4)^2      operadores + - * / % ^ y paréntesis
        |  calc sqrt(2)        funciones: sqrt cbrt exp ln log log2 abs sign
        |                      round floor ceil sin cos tan asin acos atan
        |                      sinh cosh tanh deg rad
        |  calc 5!             factorial (enteros de 0 a 170)
        |  calc 0xff + 0b101   números hexadecimales y binarios
        |  calc 2*pi           constantes: pi, tau, phi, e
        |Los ángulos van en radianes: sin(rad(30)) para grados, deg(pi) = 180.
        |La coma es el separador decimal: 2,5 = 2.5
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (args.isEmpty()) return CommandResult.error("Uso: calc <expresión>")
        val expr = args.joinToString(" ")
        if (expr.length > MAX_LEN) return CommandResult.error("calc: la expresión es demasiado larga")
        return try {
            CommandResult.ok(format(evaluate(expr)))
        } catch (e: IllegalArgumentException) {
            CommandResult.error("calc: ${e.message}")
        }
    }

    companion object {
        const val MAX_LEN = 500
        const val MAX_DEPTH = 64

        /** Evalúa una expresión. Lanza IllegalArgumentException con un mensaje en español. */
        fun evaluate(expr: String): Double {
            if (expr.length > MAX_LEN) throw IllegalArgumentException("la expresión es demasiado larga")
            return Parser(expr).parseAll()
        }

        fun format(v: Double): String = when {
            v.isNaN() -> "NaN"
            v.isInfinite() -> if (v > 0) "∞" else "-∞"
            v == Math.rint(v) && kotlin.math.abs(v) < 1e15 -> v.toLong().toString()
            else -> {
                // Los ceros sobrantes son los de la mantisa: 1.000000000e+20 es 1e+20, no 1e+2.
                val text = "%.10g".format(java.util.Locale.ROOT, v)
                val mark = text.indexOf('e').let { if (it < 0) text.length else it }
                val mantissa = text.substring(0, mark)
                (if ('.' in mantissa) mantissa.trimEnd('0').trimEnd('.') else mantissa) + text.substring(mark)
            }
        }
    }

    private class Parser(private val s: String) {
        private var i = 0
        private var depth = 0

        private fun finite(v: Double, overflow: String = "número demasiado grande"): Double {
            if (v.isNaN()) throw IllegalArgumentException("no es un número")
            if (v.isInfinite()) throw IllegalArgumentException(overflow)
            return v
        }

        fun parseAll(): Double {
            val v = expr()
            skip()
            if (i < s.length) throw IllegalArgumentException("símbolo inesperado: '${s[i]}'")
            return v
        }

        private fun factorial(v: Double): Double {
            if (v < 0 || v > 170 || v != Math.floor(v)) throw IllegalArgumentException("el factorial necesita un entero de 0 a 170")
            var r = 1.0
            for (k in 2..v.toInt()) r *= k
            return r
        }

        private fun skip() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun eat(c: Char): Boolean { skip(); if (i < s.length && s[i] == c) { i++; return true }; return false }

        private fun expr(): Double {
            var v = term()
            while (true) v = when {
                eat('+') -> finite(v + term())
                eat('-') -> finite(v - term())
                else -> return v
            }
        }

        private fun term(): Double {
            var v = power()
            while (true) v = when {
                eat('*') || eat('×') -> finite(v * power())
                eat('/') || eat('÷') -> {
                    val d = power()
                    if (d == 0.0) throw IllegalArgumentException("división por cero")
                    finite(v / d)
                }
                eat('%') -> {
                    val d = power()
                    if (d == 0.0) throw IllegalArgumentException("división por cero")
                    finite(v % d)
                }
                else -> return v
            }
        }

        private fun power(): Double {
            val b = unary()
            return if (eat('^')) finite(Math.pow(b, power())) else b
        }

        private fun unary(): Double {
            if (++depth > MAX_DEPTH) throw IllegalArgumentException("demasiados niveles anidados")
            try {
                return when {
                    eat('-') -> finite(-unary())
                    eat('+') -> unary()
                    else -> {
                        var v = atom()
                        while (eat('!')) v = factorial(v)
                        v
                    }
                }
            } finally {
                depth--
            }
        }

        private fun atom(): Double {
            skip()
            if (++depth > MAX_DEPTH) throw IllegalArgumentException("demasiados niveles anidados")
            try {
                if (eat('(')) {
                    val v = expr()
                    if (!eat(')')) throw IllegalArgumentException("falta ')'")
                    return v
                }
                val start = i
                if (i + 2 < s.length && s[i] == '0' && (s[i + 1] == 'x' || s[i + 1] == 'X' || s[i + 1] == 'b' || s[i + 1] == 'B')) {
                    val radix = if (s[i + 1].lowercaseChar() == 'x') 16 else 2
                    i += 2
                    val ds = i
                    while (i < s.length && Character.digit(s[i], radix) >= 0) i++
                    if (i == ds || i - ds > (if (radix == 16) 13 else 52)) throw IllegalArgumentException("número no válido")
                    return s.substring(ds, i).toLong(radix).toDouble()
                }
                if (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == ',')) {
                    while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == ',')) i++
                    if (i < s.length && (s[i] == 'e' || s[i] == 'E') && i + 1 < s.length &&
                        (s[i + 1].isDigit() || s[i + 1] == '-' || s[i + 1] == '+')
                    ) {
                        i += 2
                        while (i < s.length && s[i].isDigit()) i++
                    }
                    val n = s.substring(start, i).replace(',', '.').toDoubleOrNull()
                        ?: throw IllegalArgumentException("número no válido")
                    return finite(n, "número no válido")
                }
                if (i < s.length && s[i].isLetter()) { i++; while (i < s.length && s[i].isLetterOrDigit()) i++ }
                val id = s.substring(start, i).lowercase()
                if (id.isEmpty()) throw IllegalArgumentException(if (i < s.length) "símbolo inesperado: '${s[i]}'" else "expresión incompleta")
                when (id) {
                    "pi", "π" -> return Math.PI
                    "tau" -> return 2 * Math.PI
                    "phi" -> return (1 + Math.sqrt(5.0)) / 2
                    "e" -> return Math.E
                }
                if (!eat('(')) throw IllegalArgumentException("identificador desconocido: $id")
                val a = expr()
                if (!eat(')')) throw IllegalArgumentException("falta ')'")
                return finite(
                    when (id) {
                        "sqrt" -> Math.sqrt(a)
                        "sin" -> Math.sin(a)
                        "cos" -> Math.cos(a)
                        "tan" -> Math.tan(a)
                        "log" -> Math.log10(a)
                        "ln" -> Math.log(a)
                        "abs" -> Math.abs(a)
                        "round" -> if (Math.abs(a) < 1e15) Math.round(a).toDouble() else a
                        "floor" -> Math.floor(a)
                        "ceil" -> Math.ceil(a)
                        "cbrt" -> Math.cbrt(a)
                        "exp" -> Math.exp(a)
                        "log2" -> Math.log(a) / Math.log(2.0)
                        "sign" -> Math.signum(a)
                        "asin" -> Math.asin(a)
                        "acos" -> Math.acos(a)
                        "atan" -> Math.atan(a)
                        "sinh" -> Math.sinh(a)
                        "cosh" -> Math.cosh(a)
                        "tanh" -> Math.tanh(a)
                        "deg" -> Math.toDegrees(a)
                        "rad" -> Math.toRadians(a)
                        else -> throw IllegalArgumentException("función desconocida: $id")
                    },
                )
            } finally {
                depth--
            }
        }
    }
}
