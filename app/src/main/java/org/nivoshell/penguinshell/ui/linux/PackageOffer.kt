/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import kotlinx.coroutines.flow.StateFlow

/**
 * ofrecimiento único de `bash-completion`, `procps` y `libterm-readline-gnu-perl`
 * la primera vez que arranca Linux tras la actualización. Nunca se instala sin confirmar.
 * LÓGICA implementa la fuente (cuándo toca, guardar el «no» para siempre y la instalación);
 * la UI solo pinta el diálogo y llama a [accept] o [decline].
 */
interface PackageOfferSource {
 /** true mientras haya que enseñar el ofrecimiento. */
    val pending: StateFlow<Boolean>
 /** El usuario confirma: LÓGICA lanza la instalación visible en la terminal. */
    fun accept()
 /** El usuario dice que no: no se vuelve a preguntar (la ayuda conserva la orden apt). */
    fun decline()
}

/** Estado puro del diálogo (testeable sin Android): una sola respuesta por ofrecimiento. */
class PackageOfferGate(private val source: PackageOfferSource) {
    private var answered = false
    fun accept() { if (!answered) { answered = true; source.accept() } }
    fun decline() { if (!answered) { answered = true; source.decline() } }
}

@Composable
fun PackageOfferDialog(theme: TerminalTheme, source: PackageOfferSource) {
    val gate = remember(source) { PackageOfferGate(source) }
    val style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 15.sp)
    val noFocus = remember { FocusRequester() }
 // Atrás = «No, thanks» (respuesta explícita); tocar fuera no hace nada.
    Dialog(onDismissRequest = gate::decline, properties = DialogProperties(dismissOnClickOutside = false)) {
        Column(
            Modifier
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.prompt, RoundedCornerShape(6.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(LinuxHelpTexts.OFFER_TITLE, style = style.copy(color = theme.prompt, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            BasicText(LinuxHelpTexts.OFFER_BODY, style = style, modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OfferButton(LinuxHelpTexts.OFFER_NO, theme.dim, bold = false, onClick = gate::decline, modifier = Modifier.focusRequester(noFocus))
                OfferButton(LinuxHelpTexts.OFFER_YES, theme.prompt, bold = true, onClick = gate::accept)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { noFocus.requestFocus() } }
}

@Composable
private fun OfferButton(label: String, color: androidx.compose.ui.graphics.Color, bold: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        label,
        style = TextStyle(color = color, fontFamily = TermFont, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else null),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
    )
}
