/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import android.app.ActivityManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun human(bytes: Long): String {
    val units = listOf("B", "K", "M", "G", "T")
    var v = bytes.toDouble()
    var u = 0
    while (v >= 1024 && u < units.lastIndex) { v /= 1024; u++ }
    return if (u == 0) "${bytes}B" else String.format(Locale.ROOT, "%.1f%s", v, units[u])
}

class DateCommand : Command {
    override val name = "date"
    override val aliases = listOf("time")
    override val summary = "Muestra la fecha y la hora"
    override val usage = "date [-u] [iso | +FORMATO]"
    override val manual = """
        |date — fecha y hora actuales
        |
        |  date                fecha y hora locales completas
        |  date -u             en UTC
        |  date iso            ISO 8601
        |  date +%s            segundos desde 1970
        |  date +%Y-%m-%d      formato a medida
        |Códigos: %Y año, %y año de 2 cifras, %m mes, %d día, %e día (sin cero),
        |%H hora, %I hora 1-12, %p AM/PM, %M minuto, %S segundo, %s segundos desde 1970,
        |%j día del año, %u día de la semana 1-7, %V semana ISO, %A/%a día, %B/%b mes,
        |%Z zona, %z diferencia, %F = %Y-%m-%d, %T = %H:%M:%S, %n salto de línea, %% tanto por ciento
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val now = Instant.now()
        val zone = if ("-u" in args) ZoneOffset.UTC else ZoneId.systemDefault()
        val z = now.atZone(zone)
        val fi = args.indexOfFirst { it.startsWith("+") }
        if (fi >= 0) {
            val fmt = args.subList(fi, args.size).joinToString(" ").substring(1)
            if (fmt.length > MAX_FMT) return CommandResult.error("date: el formato es demasiado largo")
            return CommandResult.ok(format(z, fmt))
        }
        val bad = args.firstOrNull { it != "-u" && it != "iso" }
        if (bad != null) return CommandResult.error("date: opción desconocida '$bad'. Uso: $usage")
        if ("iso" in args) return CommandResult.ok(DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(z))
        val f = DateTimeFormatter.ofPattern("EEE d MMM yyyy HH:mm:ss zzz", Locale.forLanguageTag("es"))
        return CommandResult.ok(f.format(z))
    }

    companion object {
        const val MAX_FMT = 200

        /** Subconjunto de strftime; códigos desconocidos se copian tal cual. */
        fun format(z: java.time.ZonedDateTime, fmt: String): String {
            fun p(pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.forLanguageTag("es")).format(z)
            val sb = StringBuilder()
            var i = 0
            while (i < fmt.length) {
                val c = fmt[i]
                if (c != '%' || i + 1 >= fmt.length) { sb.append(c); i++; continue }
                val code = fmt[i + 1]
                sb.append(
                    when (code) {
                        'Y' -> p("yyyy")
                        'y' -> p("yy")
                        'm' -> p("MM")
                        'd' -> p("dd")
                        'e' -> z.dayOfMonth.toString()
                        'H' -> p("HH")
                        'I' -> p("hh")
                        'p' -> if (z.hour < 12) "AM" else "PM"
                        'M' -> p("mm")
                        'S' -> p("ss")
                        's' -> z.toEpochSecond().toString()
                        'j' -> p("DDD")
                        'u' -> z.dayOfWeek.value.toString()
                        'V' -> "%02d".format(Locale.ROOT, z.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR))
                        'A' -> p("EEEE")
                        'a' -> p("EEE")
                        'B' -> p("MMMM")
                        'b' -> p("MMM")
                        'Z' -> p("zzz")
                        'z' -> p("xx")
                        'F' -> p("yyyy-MM-dd")
                        'T' -> p("HH:mm:ss")
                        'n' -> "\n"
                        '%' -> "%"
                        else -> "%$code"
                    },
                )
                i += 2
            }
            return sb.toString()
        }
    }
}

class UptimeCommand : Command {
    override val name = "uptime"
    override val summary = "Tiempo desde el último arranque del móvil"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val s = SystemClock.elapsedRealtime() / 1000
        val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
        val txt = buildString {
            append("up ")
            if (d > 0) append("$d d, ")
            append(String.format(Locale.ROOT, "%02d:%02d", h, m))
        }
        return CommandResult.ok(txt)
    }
}

class DfCommand : Command {
    override val name = "df"
    override val summary = "Muestra el espacio de almacenamiento"
    override val usage = "df"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val rows = ArrayList<String>()
        rows += String.format(Locale.ROOT, "%-12s %8s %8s %8s %5s", "Disco", "Tamaño", "Usado", "Libre", "Uso%")
        fun row(label: String, path: String?) {
            if (path == null) return
            val st = try { StatFs(path) } catch (_: Exception) { return }
            val total = st.totalBytes; val free = st.availableBytes; val used = total - free
            val pct = if (total > 0) used * 100 / total else 0
            rows += String.format(Locale.ROOT, "%-12s %8s %8s %8s %4d%%", label, human(total), human(used), human(free), pct)
        }
        row("/data", Environment.getDataDirectory().path)
        row("storage", ctx.appContext.getExternalFilesDir(null)?.path)
        return CommandResult.ok(*rows.toTypedArray())
    }
}

class FreeCommand : Command {
    override val name = "free"
    override val aliases = listOf("mem")
    override val summary = "Muestra el uso de RAM del móvil y de la app"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val am = ctx.appContext.getSystemService(ActivityManager::class.java)
            ?: return CommandResult.error("free: no disponible")
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val used = mi.totalMem - mi.availMem
        val rt = Runtime.getRuntime()
        val appUsed = rt.totalMemory() - rt.freeMemory()
        return CommandResult.ok(
            String.format(Locale.ROOT, "%-6s %8s %8s %8s", "", "total", "used", "free"),
            String.format(Locale.ROOT, "%-6s %8s %8s %8s", "Mem:", human(mi.totalMem), human(used), human(mi.availMem)),
            String.format(Locale.ROOT, "%-6s %8s %8s %8s", "App:", human(rt.maxMemory()), human(appUsed), human(rt.maxMemory() - appUsed)),
            if (mi.lowMemory) "Aviso: al sistema le queda poca memoria." else "",
        ).let { r -> r.copy(lines = r.lines.filter { it.text.isNotEmpty() }) }
    }
}
