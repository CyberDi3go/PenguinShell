/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics

/**
 * Pinta un QR en la terminal con medios bloques. Los módulos claros se dibujan con el
 * color del texto sobre el fondo oscuro, así la polaridad queda como un QR normal.
 */
class QrCommand : Command {
    override val name = "qr"
    override val summary = "Dibuja un código QR con un texto o con el portapapeles"
    override val usage = "qr [texto]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").ifEmpty { ctx.android.clipboardGet() }.trim()
        if (text.isEmpty()) return CommandResult.error("Uso: qr <texto>")
        if (text.length > 600) return CommandResult.error("qr: el texto es demasiado largo (máximo 600)")
        val m = try {
            Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
        } catch (e: Exception) {
            return CommandResult.error("qr: no se pudo crear el código QR")
        }
        val q = 2 // zona de silencio (módulos)
        val size = m.width + 2 * q
        val cols = TerminalMetrics.columns.value
        fun dark(x: Int, y: Int): Boolean {
            val xx = x - q; val yy = y - q
            return xx in 0 until m.width && yy in 0 until m.height && m.get(xx, yy).toInt() == 1
        }
        val lines = ArrayList<String>()
        var y = 0
        while (y < size) {
            val sb = StringBuilder(size)
            for (x in 0 until size) {
                val top = !dark(x, y)
                val bottom = y + 1 < size && !dark(x, y + 1)
                sb.append(
                    when {
                        top && bottom -> '█'
                        top -> '▀'
                        bottom -> '▄'
                        else -> ' '
                    },
                )
            }
            lines += sb.toString()
            y += 2
        }
        if (size > cols) lines += "Aviso: el QR ($size columnas) es más ancho que la pantalla ($cols). Gira el móvil o reduce la letra."
        return CommandResult.ok(*lines.toTypedArray())
    }
}
