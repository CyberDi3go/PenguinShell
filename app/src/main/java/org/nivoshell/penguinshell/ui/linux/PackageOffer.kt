/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.ui.settings.themeSheet
import org.nivoshell.penguinshell.ui.settings.carried
import org.nivoshell.penguinshell.ui.settings.rememberSheetMotion
import org.nivoshell.penguinshell.ui.settings.SheetButton
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
                .carried(rememberSheetMotion(hostAnimates = false, dismiss = gate::decline))
                .themeSheet(theme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(LinuxHelpTexts.OFFER_TITLE, style = style.copy(color = theme.prompt, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            BasicText(LinuxHelpTexts.OFFER_BODY, style = style, modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SheetButton(LinuxHelpTexts.OFFER_NO, theme.foreground, gate::decline, Modifier.weight(1f).focusRequester(noFocus))
                SheetButton(LinuxHelpTexts.OFFER_YES, theme.prompt, gate::accept, Modifier.weight(1f), strong = true)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { noFocus.requestFocus() } }
}
