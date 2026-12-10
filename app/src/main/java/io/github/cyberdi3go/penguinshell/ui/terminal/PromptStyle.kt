/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes

/** Verde terminal por defecto para `user@host` en el tema `minimo` (1.2.2). */
val TERMINAL_GREEN = Color(0xFF3DDC84)

/**
 * Acento armónico por defecto para `user@host` cuando `promptColor == "default"`.
 * - En `minimo`: verde terminal (`#3DDC84`).
 * - En el resto de temas: matiz armónico dentro de la propia paleta de cada tema para
 * diferenciar suavemente `user@host` del texto del comando (`theme.foreground`) sin
 * romper la estética del tema (todos >= WCAG AA+ sobre su fondo).
 */
private fun defaultPromptAccent(theme: TerminalTheme): Color = when (theme.id) {
    TerminalThemes.DEFAULT_ID -> TERMINAL_GREEN
    TerminalThemes.Phosphor.id -> Color(0xFFA8FFBE) // fósforo verde luminoso (antes en «Classic Green»)
    TerminalThemes.Ambar.id -> Color(0xFFFFE699) // ámbar pálido luminoso de la paleta P3
    else -> theme.prompt // temas OLED: su propio acento de prompt
}

/**
 * Resuelve el color de `user@host` según `promptColor` y el tema activo:
 * - `"default"` en `minimo` → verde terminal.
 * - `"default"` en el resto de temas → acento armónico de su propia paleta.
 * - Color explícito (`green`, `white`, `cyan`, `amber`, `blue`, `magenta`, `red`) → ese color
 * (con variante legible en temas claros) en cualquier tema.
 */
fun resolvePromptColor(promptColor: String, theme: TerminalTheme): Color {
    val light = theme.background.luminance() > 0.5f
    return when (promptColor.trim().lowercase()) {
        "green" -> if (light) Color(0xFF147A42) else TERMINAL_GREEN
        "white" -> if (light) Color(0xFF1F2328) else Color(0xFFF5F5F5)
        "cyan" -> if (light) Color(0xFF007685) else Color(0xFF4DD0E1)
        "amber" -> if (light) Color(0xFF9A5B00) else Color(0xFFFFB74D)
        "blue" -> if (light) Color(0xFF1565C0) else Color(0xFF64B5F6)
        "magenta" -> if (light) Color(0xFF8E24AA) else Color(0xFFE07BE0)
        "red" -> if (light) Color(0xFFC62828) else Color(0xFFFF6B6B)
        else -> defaultPromptAccent(theme)
    }
}

/**
 * Pinta el prompt (`user@host:~$ ` o `~ › `).
 * Aplica el color resuelto a `user@host` (o al prompt corto completo) y deja `:~$ ` y el comando en
 * `theme.foreground`. `usuario@equipo` en un solo color (el acento) y carpeta, `$` y texto en el tono del tema;
 * con `prompt-color default` los OLED añaden un halo visible pero contenido.
 */
fun promptText(
    prompt: String,
    theme: TerminalTheme,
    promptColor: String = "default",
): AnnotatedString = buildAnnotatedString {
    val color = resolvePromptColor(promptColor, theme)
    val isDefault = promptColor.trim().lowercase() == "default"
    val glow = if (isDefault && theme.promptGlow) androidx.compose.ui.graphics.Shadow(color.copy(alpha = PROMPT_GLOW_ALPHA), blurRadius = PROMPT_GLOW_BLUR) else null
    val at = prompt.indexOf('@')
 // `user@host $ ` (sin cwd) colorea hasta el espacio; `user@host:~ $ ` hasta los dos puntos.
    val colon = if (at > 0) {
        val c = prompt.indexOf(':', at + 1)
        if (c > 0) c else prompt.indexOf(' ', at + 1)
    } else -1
    if (colon > 0) {
        withStyle(SpanStyle(color = color, shadow = glow)) { append(prompt.substring(0, colon)) }
        withStyle(SpanStyle(color = theme.foreground)) { append(prompt.substring(colon)) }
    } else {
        withStyle(SpanStyle(color = color, shadow = glow)) { append(prompt) }
    }
}

/** halo del acento del prompt (temas OLED): visible pero contenido, solo sobre negro. */
const val PROMPT_GLOW_ALPHA = 0.7f
const val PROMPT_GLOW_BLUR = 14f
