/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.fastfetch

import androidx.compose.ui.graphics.Color
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import kotlin.math.pow

/**
 * `fastfetch` propio: robot de Android de neofetch a la izquierda y líneas
 * `clave: valor` a la derecha, como neofetch en un terminal.
 * Lógica pura (sin Android): se puede probar en JVM.
 *
 * El arte ASCII del robot (logos «Android» y «android_small») es el de
 * neofetch, copyright (c) 2015-2021 Dylan Araps, licencia MIT, copiado tal
 * cual (ver THIRD_PARTY_NOTICES y recursos/ascii/). Se pinta entero en verde Android.
 *
 * Verde del robot: #3DDC84 sobre #000000 (11,77:1); #1C7A46 sobre #FAFAF7
 * (5,12:1). Todo lo demás va en el color del texto del tema.
 */
object FastfetchFormatter {
    private const val ESC = "\u001B["
    private const val RESET = "\u001B[0m"
    private const val GAP = 2
    private const val MIN_INFO_COLS = 20
    private const val MIN_INFO_COLS_SMALL = 18

    // Verde Android (0xRRGGBB). Ver KDoc de la clase.
    const val GREEN_DARK_THEME = 0x3DDC84
    const val GREEN_LIGHT_THEME = 0x1C7A46

    /** Logo «Android» de neofetch (MIT), tal cual: 18 líneas, 32 columnas. */
    val LOGO: List<String> = listOf(
        "         -o          o-",
        "          +hydNNNNdyh+",
        "        +mMMMMMMMMMMMMm+",
        "      `dMMm:NMMMMMMN:mMMd`",
        "      hMMMMMMMMMMMMMMMMMMh",
        "  ..  yyyyyyyyyyyyyyyyyyyy  ..",
        ".mMMm`MMMMMMMMMMMMMMMMMMMM`mMMm.",
        ":MMMM-MMMMMMMMMMMMMMMMMMMM-MMMM:",
        ":MMMM-MMMMMMMMMMMMMMMMMMMM-MMMM:",
        ":MMMM-MMMMMMMMMMMMMMMMMMMM-MMMM:",
        ":MMMM-MMMMMMMMMMMMMMMMMMMM-MMMM:",
        "-MMMM-MMMMMMMMMMMMMMMMMMMM-MMMM-",
        " +yy+ MMMMMMMMMMMMMMMMMMMM +yy+",
        "      mMMMMMMMMMMMMMMMMMMm",
        "      `/++MMMMh++hMMMM++/`",
        "          MMMMo  oMMMM",
        "          MMMMo  oMMMM",
        "          oNMm-  -mMNs",
    )
    val LOGO_WIDTH: Int = LOGO.maxOf { it.length }

    /** Logo «android_small» de neofetch (MIT), tal cual, para pantallas estrechas o letra grande. */
    val LOGO_SMALL: List<String> = listOf(
        "  ;,           ,;",
        "   ';,.-----.,;'",
        "  ,'           ',",
        " /    O     O    \\",
        "|                 |",
        "'-----------------'",
    )
    val LOGO_SMALL_WIDTH: Int = LOGO_SMALL.maxOf { it.length }

    /**
     * @param columns ancho disponible en caracteres. Si no caben logo + hueco +
     * 20 columnas de datos, el logo va encima y los datos debajo.
     */
    fun render(info: DeviceInfo, theme: TerminalTheme?, columns: Int = 80): String {
        val big = columns >= LOGO_WIDTH + GAP + MIN_INFO_COLS
        val logoLines = if (big || columns >= LOGO_WIDTH) LOGO else LOGO_SMALL
        val logoWidth = if (logoLines === LOGO) LOGO_WIDTH else LOGO_SMALL_WIDTH
        val sideBySide = columns >= logoWidth + GAP + MIN_INFO_COLS
        val infoCols = if (sideBySide) columns - logoWidth - GAP else columns
        val compact = !big || infoCols < 24
        val rows = if (compact) compactRows(info) else infoRows(info)
        val text = textRgb(theme)

        // 1.2.0: sin título usuario@equipo ni raya; robot y datos seguidos.
        val right = ArrayList<String>()
        for ((k, v) in rows) {
            if (v == null) continue
            val value = fit(v, (infoCols - k.length - 2).coerceAtLeast(1))
            right += bold(rgb(text, "$k:")) + " " + rgb(text, value)
        }

        val green = logoGreen(theme)
        val eyes = emptyMap<Int, List<IntRange>>() // robot entero en verde (PLAN §21)
        val logo = logoLines.mapIndexed { i, line -> colorLogoLine(line.padEnd(logoWidth), eyes[i].orEmpty(), green, text) }
        return if (sideBySide) {
            val height = maxOf(logo.size, right.size)
            // Columna de datos centrada en vertical frente al robot.
            val top = ((logo.size - right.size) / 2).coerceAtLeast(0)
            (0 until height).joinToString("\n") { i ->
                val l = logo.getOrNull(i) ?: " ".repeat(logoWidth)
                val r = right.getOrNull(i - top) ?: ""
                (l + " ".repeat(GAP) + r).trimEnd()
            }
        } else {
            (logo + right).joinToString("\n") { it.trimEnd() }
        }
    }

    /** Pares (clave, valor) en el orden de pintado. Valor null = se omite. */
    fun infoRows(info: DeviceInfo): List<Pair<String, String?>> = listOf(
        "OS" to "Android ${info.androidVersion} (API ${info.sdkInt})",
        "Host" to deviceName(info),
        "Kernel" to info.kernel,
        "Uptime" to info.uptimeMillis?.let { formatUptime(it) },
        "Packages" to info.packages?.toString(),
        "Shell" to info.shell,
        "Resolution" to info.resolution,
        "Theme" to info.themeName,
        "Terminal" to info.launcherVersion?.let { "PenguinShell $it" },
        "CPU" to info.cpu,
        "Memory" to usage(info.ramUsedBytes, info.ramTotalBytes),
        "Disk (/data)" to usage(info.storageUsedBytes, info.storageTotalBytes),
        "Battery" to battery(info),
    )

    /** Valores cortos para caber en ~20 columnas junto al robot. */
    fun compactRows(info: DeviceInfo): List<Pair<String, String?>> = listOf(
        "OS" to "Android ${info.androidVersion}",
        "Host" to info.model.trim().ifEmpty { deviceName(info) },
        "Kernel" to info.kernel?.substringBefore('-'),
        "Uptime" to info.uptimeMillis?.let { formatUptime(it, compact = true) },
        "Packages" to info.packages?.toString(),
        "Shell" to compactShell(info.shell),
        "CPU" to info.cpu,
        "Memory" to shortUsage(info.ramUsedBytes, info.ramTotalBytes),
        "Disk" to shortUsage(info.storageUsedBytes, info.storageTotalBytes),
        "Battery" to battery(info),
    )

    private fun battery(info: DeviceInfo): String? =
        info.batteryPercent?.takeIf { it in 0..100 }?.let { "$it %" + if (info.charging) " (charging)" else "" }

    private fun compactShell(shell: String?): String? {
        if (shell.isNullOrBlank()) return null
        return if (shell.equals(DeviceInfoCollector.SHELL_NAME, ignoreCase = true) ||
            shell.startsWith("Terminal", ignoreCase = true)
        ) "terminal" else shell
    }

    fun deviceName(info: DeviceInfo): String {
        val maker = info.manufacturer.trim().replaceFirstChar { it.uppercase() }
        val model = info.model.trim()
        val base = when {
            maker.isEmpty() -> model
            model.startsWith(maker, ignoreCase = true) -> model
            else -> "$maker $model".trim()
        }
        return if (info.device.isNullOrBlank()) base else "$base (${info.device})"
    }

    fun formatUptime(ms: Long, compact: Boolean = false): String {
        val totalMin = (ms / 60_000).coerceAtLeast(0)
        val d = totalMin / (60 * 24)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        return if (compact) {
            buildList {
                if (d > 0) add("${d}d")
                if (h > 0) add("${h}h")
                add("${m}m")
            }.joinToString(" ")
        } else {
            buildList {
                if (d > 0) add("${d}d")
                if (h > 0) add("${h}h")
                add("${m}min")
            }.joinToString(" ")
        }
    }

    /** Bytes en GiB/MiB con una cifra decimal y coma decimal (es-ES). */
    fun formatBytes(bytes: Long): String {
        val gib = 1L shl 30
        val mib = 1L shl 20
        val (unit, div) = if (bytes >= gib) "GiB" to gib else "MiB" to mib
        val tenths = (bytes * 10 + div / 2) / div
        return "${tenths / 10}.${tenths % 10} $unit"
    }

    private fun usage(used: Long?, total: Long?): String? {
        if (used == null || total == null || total <= 0) return null
        val pct = (used * 100 / total).coerceIn(0, 100)
        return "${formatBytes(used)} / ${formatBytes(total)} ($pct %)"
    }

    private fun shortUsage(used: Long?, total: Long?): String? {
        if (used == null || total == null || total <= 0) return null
        val gib = (1L shl 30).toDouble()
        fun f(b: Long): String {
            val v = b / gib
            return if (v >= 100) "%.0f".format(java.util.Locale.ROOT, v)
            else "%.1f".format(java.util.Locale.ROOT, v)
        }
        return "${f(used)}/${f(total)}GiB"
    }

    /** Recorta a [max] caracteres visibles (texto sin ANSI). */
    fun fit(s: String, max: Int): String =
        if (s.length <= max) s else if (max <= 1) s.take(max) else s.take(max - 1) + "…"

    /** Longitud visible, ignorando secuencias ANSI. */
    fun visibleLength(s: String): Int = s.replace(Regex("\u001B\\[[0-9;]*m"), "").length

    private fun bold(s: String) = "${ESC}1m$s$RESET"

    private fun textRgb(theme: TerminalTheme?): Int = theme?.let { argbToRgb(it.foreground) } ?: 0xD4D4D4

    private fun argbToRgb(c: Color): Int =
        ((c.red * 255 + 0.5f).toInt() shl 16) or ((c.green * 255 + 0.5f).toInt() shl 8) or (c.blue * 255 + 0.5f).toInt()

    fun logoGreen(theme: TerminalTheme?): Int =
        if (isLight(theme)) GREEN_LIGHT_THEME else GREEN_DARK_THEME

    /** Una línea del logo: verde, salvo los tramos [eyes], que van en el color del texto. */
    private fun colorLogoLine(line: String, eyes: List<IntRange>, green: Int, text: Int): String {
        val sb = StringBuilder()
        var i = 0
        while (i < line.length) {
            val inEye = eyes.any { i in it }
            var j = i
            while (j < line.length && eyes.any { j in it } == inEye) j++
            val chunk = line.substring(i, j)
            sb.append(if (chunk.isBlank()) chunk else rgb(if (inEye) text else green, chunk))
            i = j
        }
        return sb.toString().trimEnd()
    }

    private fun rgb(color: Int, s: Any): String {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return "${ESC}38;2;${r};${g};${b}m$s$RESET"
    }

    private fun isLight(theme: TerminalTheme?): Boolean {
        val c = theme?.background ?: return false
        return relativeLuminance(c) > 0.5f
    }

    private fun relativeLuminance(c: Color): Float {
        fun lin(x: Float): Float =
            if (x <= 0.04045f) x / 12.92f else ((x + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * lin(c.red) + 0.7152f * lin(c.green) + 0.0722f * lin(c.blue)
    }
}
