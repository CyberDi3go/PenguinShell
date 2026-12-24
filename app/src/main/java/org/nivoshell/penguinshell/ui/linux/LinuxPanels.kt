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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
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
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** confirmar instalar o cambiar de distro. Cancel es la opción segura (foco). */
@Composable
fun DistroActionConfirmDialog(theme: TerminalTheme, action: DistroAction, onCancel: () -> Unit, onConfirm: () -> Unit) {
    val name = action.item.name
    if (action.install) {
        SafeConfirmDialog(
            theme = theme,
            title = "¿Instalar $name?",
            body = "Se usará la imagen local. Deja 3 GiB libres y mantén la aplicación abierta.",
            confirmLabel = "Instalar",
            onCancel = onCancel,
            onConfirm = onConfirm,
        )
    } else {
        SafeConfirmDialog(
            theme = theme,
            title = "¿Cambiar a $name?",
            body = "Se cerrará la sesión actual de Linux y cambiará la distribución activa. Guarda el trabajo antes de continuar.",
            confirmLabel = "Cambiar",
            onCancel = onCancel,
            onConfirm = onConfirm,
        )
    }
}

/** confirmación de comando peligroso. La opción segura (Cancel) tiene el foco por defecto. */
@Composable
fun DangerConfirmDialog(theme: TerminalTheme, prompt: DangerPrompt, onCancel: () -> Unit, onConfirm: () -> Unit) {
    SafeConfirmDialog(
        theme = theme,
        title = "Orden potencialmente peligrosa",
        body = "${prompt.reason}\n\n${prompt.command}",
        confirmLabel = "Ejecutar de todos modos",
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}

/** confirmación antes de importar una copia (avisa que sobrescribe; Cancel por defecto). */
@Composable
fun BackupImportConfirmDialog(theme: TerminalTheme, fileName: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    SafeConfirmDialog(
        theme = theme,
        title = "¿Restaurar esta copia?",
        body = "Se sustituirán Debian, los archivos de tu carpeta personal y los ajustes del launcher. Cierra todas las sesiones antes de continuar.\n\n$fileName",
        confirmLabel = "Sustituir y restaurar",
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}

@Composable
private fun SafeConfirmDialog(
    theme: TerminalTheme,
    title: String,
    body: String,
    confirmLabel: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 15.sp)
    val cancelFocus = remember { FocusRequester() }
    Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .carried(rememberSheetMotion(hostAnimates = false, dismiss = onCancel))
                .themeSheet(theme.background)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(title, style = style.copy(color = theme.error, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            BasicText(body, style = style, modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetButton("Cancelar", theme.prompt, onCancel, Modifier.fillMaxWidth().focusRequester(cancelFocus), strong = true)
                SheetButton(confirmLabel, theme.error, onConfirm, Modifier.fillMaxWidth())
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }
}
