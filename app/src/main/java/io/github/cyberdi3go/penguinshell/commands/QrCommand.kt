/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult
import io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics

/**
 * Pinta un QR en la terminal con medios bloques. Los módulos claros se dibujan con el
 * color del texto sobre el fondo oscuro, así la polaridad queda como un QR normal.
 */
class QrCommand : Command {
    override val name = "qr"
    override val summary = "Render a QR code from text or clipboard"
    override val usage = "qr [text]"

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        val text = args.joinToString(" ").ifEmpty { ctx.android.clipboardGet() }.trim()
        if (text.isEmpty()) return CommandResult.error("Usage: qr <text>")
        if (text.length > 600) return CommandResult.error("qr: text is too long (max 600)")
        val m = try {
            Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
        } catch (e: Exception) {
            return CommandResult.error("qr: failed to generate QR code")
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
        if (size > cols) lines += "Warning: QR ($size cols) is wider than the screen ($cols). Rotate device or reduce font size."
        return CommandResult.ok(*lines.toTypedArray())
    }
}
