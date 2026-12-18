// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset

internal data class WorkToolsValue(val label: String, val text: String)
internal data class WorkToolsAnswer(
    val values: List<WorkToolsValue> = emptyList(),
    val hint: String? = null
)

private fun BigDecimal.plain() = stripTrailingZeros().toPlainString()

/** Deliberately small grammar. No command execution, external lookups or saved history. */
internal object WorkToolsEngine {
    const val LIMIT = 160
    val examples = listOf(
        "Tiempo de transferencia" to "12 GiB / 100 Mbps",
        "Espacio en disco" to "1,5 TB",
        "Calculadora" to "(125 + 35) * 1,21",
        "Bases numéricas" to "0xFF",
        "Permisos de Linux" to "chmod 750",
        "Fecha y hora UTC" to "unix 1700000000"
    )

    private val integer = Regex("[+-]?[0-9]+")
    private val baseNumber = Regex("([+-]?)0([xXbBoO])([0-9a-fA-F]+)")
    private val mode = Regex("chmod +([0-7]{3,4})", RegexOption.IGNORE_CASE)
    private val symbolic = Regex("[-d]?([r-][w-][xsS-][r-][w-][xsS-][r-][w-][xtT-])")
    private val epoch = Regex("unix +([+-]?[0-9]+(?:[.,][0-9]{1,3})?) *(ms|s)?", RegexOption.IGNORE_CASE)
    private val date = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}(?:[Tt ].*)?")
    private const val QUANTITY = "([0-9]+(?:[.,][0-9]+)?) *([kKmMgGtTpPeE]?[iI]?[Bb])"
    private val unit = Regex("$QUANTITY(/s|ps)?")
    private val transfer = Regex("$QUANTITY */ *$QUANTITY(?:/s|ps)")
    private val invalid = WorkToolsAnswer(hint = "Revisa la entrada o toca un ejemplo para editarlo.")
    private val range = WorkToolsAnswer(hint = "El valor queda fuera del intervalo admitido.")

    fun query(input: String): WorkToolsAnswer {
        if (input.length > LIMIT) return WorkToolsAnswer(hint = "Máximo de $LIMIT caracteres.")
        val text = input.trim().replace('−', '-')
        if (text.isEmpty()) return WorkToolsAnswer()
        return try {
            when {
                text.startsWith("chmod", ignoreCase = true) -> {
                    val bits = mode.matchEntire(text)?.groupValues?.get(1)
                        ?: return WorkToolsAnswer(hint = "Usa tres o cuatro dígitos del 0 al 7, como chmod 644.")
                    permissions(bits.toInt(8))
                }
                symbolic.matches(text) -> permissions(parsePermissions(text.takeLast(9)))
                text.startsWith("unix", ignoreCase = true) -> {
                    val match = epoch.matchEntire(text) ?: return WorkToolsAnswer(
                        hint = "Prueba unix 1700000000 o unix 1500 ms."
                    )
                    val (number, suffix) = match.destructured
                    timestamp(number, suffix)
                }
                date.matches(text) -> fromDate(text)
                else -> {
                    transfer.matchEntire(text)?.let { return conversion(it.groupValues, true) }
                    unit.matchEntire(text)?.let { return conversion(it.groupValues, false) }
                    baseNumber.matchEntire(text)?.let {
                        val (sign, prefix, digits) = it.destructured
                        val radix = when (prefix.lowercase()) { "b" -> 2; "o" -> 8; else -> 16 }
                        return bases(BigInteger(sign + digits, radix))
                    }
                    if (integer.matches(text)) {
                        val asBases = bases(BigInteger(text))
                        if (isEpochLength(text)) {
                            val utc = timestamp(text, "").values.firstOrNull()
                            if (utc != null) return WorkToolsAnswer(listOf(utc) + asBases.values)
                        }
                        return asBases
                    }
                    Calculator(text.replace(',', '.')).solve()
                }
            }
        } catch (_: DateTimeException) {
            WorkToolsAnswer(hint = "Revisa la fecha y la hora. Prueba 2026-03-15T12:30:00Z.")
        } catch (_: ArithmeticException) {
            range
        } catch (_: IllegalArgumentException) {
            invalid
        }
    }

    private fun bases(value: BigInteger): WorkToolsAnswer {
        fun encoded(prefix: String, radix: Int): String =
            (if (value.signum() < 0) "-" else "") + prefix + value.abs().toString(radix).uppercase()
        return WorkToolsAnswer(listOf(
            WorkToolsValue("Decimal", value.toString()),
            WorkToolsValue("Hexadecimal", encoded("0x", 16)),
            WorkToolsValue("Binario", encoded("0b", 2)),
            WorkToolsValue("Octal", encoded("0o", 8))
        ))
    }

    private fun isEpochLength(text: String) = text.trimStart('-', '+').length in setOf(10, 13)

    private fun timestamp(number: String, suffix: String): WorkToolsAnswer {
        val value = number.replace(',', '.').toBigDecimal()
        val millis = suffix.equals("ms", true) ||
            (suffix.isEmpty() && integer.matches(number) && number.trimStart('-', '+').length == 13)
        return timeValues(Instant.ofEpochMilli((if (millis) value else value.movePointRight(3)).longValueExact()))
    }

    private fun fromDate(text: String): WorkToolsAnswer {
        val iso = text.replace(' ', 'T')
        val instant = when {
            iso.length == 10 -> LocalDate.parse(iso).atStartOfDay().toInstant(ZoneOffset.UTC)
            iso.endsWith("Z", true) || '+' in iso || iso.lastIndexOf('-') > 9 ->
                OffsetDateTime.parse(iso).toInstant()
            else -> LocalDateTime.parse(iso).toInstant(ZoneOffset.UTC)
        }
        return timeValues(instant)
    }

    private fun timeValues(instant: Instant): WorkToolsAnswer {
        if (instant.atOffset(ZoneOffset.UTC).year !in 1..9999) return range
        if (instant.nano % 1_000_000 != 0) return WorkToolsAnswer(hint = "La precisión máxima es de un milisegundo.")
        val millis = instant.toEpochMilli()
        return WorkToolsAnswer(listOf(
            WorkToolsValue("Fecha UTC", instant.toString()),
            WorkToolsValue("Unix · segundos", BigDecimal.valueOf(millis, 3).plain()),
            WorkToolsValue("Unix · milisegundos", millis.toString())
        ), "Las fechas sin zona horaria se interpretan en UTC.")
    }

    private fun parsePermissions(symbols: String): Int {
        var bits = 0
        symbols.forEachIndexed { index, c ->
            if (c in "rwxst") bits = bits or (1 shl (8 - index))
            if (c in "sStT") bits = bits or (1 shl (11 - index / 3))
        }
        return bits
    }

    private fun permissions(bits: Int): WorkToolsAnswer {
        val groups = listOf("Propietario", "Grupo", "Otros")
        val rows = mutableListOf<WorkToolsValue>()
        val symbols = CharArray(9) { if (bits and (1 shl (8 - it)) != 0) "rwx"[it % 3] else '-' }
        groups.forEachIndexed { index, group ->
            val pos = 3 * index
            val rights = mutableListOf<String>()
            if (symbols[pos] == 'r') rights.add("lectura")
            if (symbols[pos + 1] == 'w') rights.add("escritura")
            val exec = symbols[pos + 2] == 'x'
            if (exec) rights.add("ejecución")
            if (bits and (1 shl (11 - index)) != 0) {
                symbols[pos + 2] = if (exec) "sst"[index] else "SST"[index]
                rights.add(listOf("setuid", "setgid", "sticky")[index])
            }
            rows.add(WorkToolsValue(group, rights.joinToString(", ").ifEmpty { "sin permisos" }))
        }
        return WorkToolsAnswer(listOf(
            WorkToolsValue("Permisos simbólicos", symbols.concatToString()),
            WorkToolsValue("Modo octal", bits.toString(8).padStart(3, '0'))
        ) + rows, "Solo interpreta los permisos. También puedes escribir rwxr-x---.")
    }

    private val eight = BigDecimal(8)
    private const val PREFIXES = " KMGTPE"
    private fun inBits(number: String, unit: String): BigDecimal {
        val prefix = unit.dropLast(1).uppercase()
        val binary = prefix.endsWith('I')
        val power = if (prefix.isEmpty()) 0 else PREFIXES.indexOf(prefix.first())
        require(power >= 0)
        val factor = BigDecimal(if (binary) 1024 else 1000).pow(power)
        return number.replace(',', '.').toBigDecimal() * factor * (if (unit.endsWith('B')) eight else BigDecimal.ONE)
    }

    private fun conversion(parts: List<String>, duration: Boolean): WorkToolsAnswer {
        val bits = inBits(parts[1], parts[2])
        val rows = mutableListOf<WorkToolsValue>()
        fun add(label: String, number: BigDecimal, unit: String) {
            val shown = number.round(MathContext(12))
            val name = if (shown.compareTo(number) == 0) label else "$label · aprox."
            rows.add(WorkToolsValue(name, "${shown.plain()} $unit"))
        }
        if (duration) {
            val rate = inBits(parts[3], parts[4])
            if (rate.signum() == 0) return WorkToolsAnswer(hint = "La velocidad debe ser mayor que cero.")
            val seconds = bits.divide(rate, MathContext.DECIMAL128)
            val total = seconds.setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
            fun pad(value: Long) = value.toString().padStart(2, '0')
            val clock = "${pad(total / 3600)}:${pad(total / 60 % 60)}:${pad(total % 60)}"
            if (total > 0) rows.add(WorkToolsValue("Tiempo ideal · h:mm:ss", clock))
            add("Duración ideal", seconds, "s")
            add("Velocidad", rate.divide(eight).movePointLeft(6), "MB/s")
            return WorkToolsAnswer(rows, "Estimación a velocidad constante, sin contar la sobrecarga del protocolo.")
        }
        val rate = parts[3].isNotEmpty()
        val bytes = bits.divide(eight)
        val suffix = if (rate) "/s" else ""
        fun scaled(label: String, base: Int, mark: String, value: BigDecimal, end: String) {
            var amount = value
            var power = 0
            val divisor = BigDecimal(base)
            while (amount >= divisor && power < PREFIXES.lastIndex) {
                amount = amount.divide(divisor)
                power++
            }
            if (power > 0 || end == "bps") {
                val prefix = if (power == 0) "" else "${PREFIXES[power]}$mark"
                add(label, amount, prefix + end)
            }
        }
        scaled("Decimal", 1000, "", bytes, "B$suffix")
        scaled("Binario", 1024, "i", bytes, "B$suffix")
        if (rate) scaled("Bits por segundo", 1000, "", bits, "bps")
        rows.add(WorkToolsValue(if (rate) "Bytes por segundo" else "Bytes", "${bytes.plain()} B$suffix"))
        return WorkToolsAnswer(rows, "B indica bytes y b indica bits. Prueba 12 GiB / 100 Mbps.")
    }

    // Keep integer fractions through the last operation, so e.g. 1/3 * 3 returns exactly 1.
    // The total number of digits across all factors is bounded by the input limit.
    private class Fraction(val top: BigInteger, val bottom: BigInteger) {
        operator fun unaryMinus() = Fraction(-top, bottom)
        operator fun plus(other: Fraction) =
            Fraction(top * other.bottom + other.top * bottom, bottom * other.bottom)
        operator fun times(other: Fraction) = Fraction(top * other.top, bottom * other.bottom)
        operator fun div(other: Fraction): Fraction {
            if (other.top.signum() == 0) throw ArithmeticException()
            return Fraction(top * other.bottom, bottom * other.top)
        }
    }

    /** + and - bind less tightly than * and /. Nested groups have a separate stack limit. */
    private class Calculator(private val source: String) {
        private var pos = 0

        fun solve(): WorkToolsAnswer {
            val fraction = try {
                expression(0)
            } catch (_: ArithmeticException) {
                return WorkToolsAnswer(hint = "No se puede dividir entre cero.")
            }
            require(pos == source.length)
            val numerator = fraction.top.toBigDecimal()
            val denominator = fraction.bottom.toBigDecimal()
            val row = try {
                WorkToolsValue("Resultado", numerator.divide(denominator).plain())
            } catch (_: ArithmeticException) {
                val rounded = numerator.divide(denominator, MathContext.DECIMAL128)
                WorkToolsValue("Resultado aproximado", rounded.plain())
            }
            return WorkToolsAnswer(listOf(row))
        }

        private fun take(vararg options: Char): Char? {
            while (pos < source.length && source[pos].isWhitespace()) pos++
            val c = source.getOrNull(pos) ?: return null
            if (c !in options) return null
            pos++
            return c
        }

        private fun expression(depth: Int): Fraction {
            require(depth <= 16)
            var result = term(depth)
            while (true) {
                val op = take('+', '-') ?: return result
                val next = term(depth)
                result += if (op == '+') next else -next
            }
        }

        private fun term(depth: Int): Fraction {
            var result = factor(depth)
            while (true) {
                val op = take('*', '×', '/', '÷') ?: return result
                val next = factor(depth)
                result = if (op == '*' || op == '×') result * next else result / next
            }
        }

        private fun factor(depth: Int): Fraction {
            val negative = take('+', '-') == '-'
            val value = if (take('(') != null) {
                expression(depth + 1).also { require(take(')') != null) }
            } else {
                val start = pos
                while (pos < source.length && source[pos] in "0123456789.") pos++
                require(pos > start)
                val number = source.substring(start, pos).toBigDecimal()
                Fraction(number.unscaledValue(), BigInteger.TEN.pow(number.scale()))
            }
            return if (negative) -value else value
        }
    }
}
