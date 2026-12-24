/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import org.nivoshell.penguinshell.api.LinuxStatus
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.components.TermLabel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/**
 * panel de estado de Linux desde [LinuxStatus], acceso a distros y botones de
 * copia de seguridad única («Export backup» / «Import backup» por el selector del sistema).
 */
@Composable
fun LinuxStatusPanel(
    theme: TerminalTheme,
    status: LinuxStatus?,
    sessionRunning: Boolean,
    backup: FullBackupState,
    onRefresh: () -> Unit,
    onOpenDistros: () -> Unit,
    onRestartSession: () -> Unit,
    onClearBuffer: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onBack: () -> Unit,
) {
    val summary = remember(status, sessionRunning) { LinuxStatusSummary.from(status, sessionRunning) }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PanelHeader(theme, "Estado de Linux", onBack)
        StatusRow(theme, "Distro", summary.distroLabel)
        StatusRow(theme, "Usuario", summary.userLabel)
        StatusRow(theme, "Red", summary.networkLabel)
        StatusRow(theme, "Espacio usado", summary.diskLabel)
        StatusRow(theme, "Session", summary.sessionLabel)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Distros", enabled = !backup.busy, onClick = onOpenDistros, modifier = Modifier.weight(1f))
            PanelButton(theme, "Refresh", enabled = !backup.busy, onClick = onRefresh, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Cerrar sesión", enabled = !backup.busy, onClick = onClearBuffer, modifier = Modifier.weight(1f))
            if (sessionRunning) {
                PanelButton(theme, "Reiniciar", enabled = !backup.busy, onClick = onRestartSession, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(6.dp))
        TermLabel("Backups", theme, color = theme.prompt, size = 14, bold = true, modifier = Modifier.semantics { heading() })
        TermLabel(
            "Un solo fichero con los ajustes del launcher, tu carpeta personal y la distribución. Solo el fichero que elijas; sin permisos de almacenamiento.",
            theme, color = theme.dim, size = 13,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Exportar copia", enabled = !backup.busy, onClick = onExportBackup, modifier = Modifier.weight(1f))
            PanelButton(theme, "Importar copia", enabled = !backup.busy, onClick = onImportBackup, modifier = Modifier.weight(1f))
        }
        if (backup.busy) {
            TermLabel("Preparando la copia…", theme, color = theme.prompt, size = 13,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        backup.message?.let { msg ->
            TermLabel(msg, theme, color = theme.foreground, size = 13,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
 // ayuda corta de root, TAB y ajustes de Linux.
        Spacer(Modifier.height(12.dp))
        (LinuxHelpTexts.ROOT + LinuxHelpTexts.TAB + LinuxHelpTexts.SETTINGS).forEach { line ->
            TermLabel(line, theme, color = theme.dim, size = 13)
        }
        Spacer(Modifier.height(36.dp))
    }
}

/** selector de distros según [LinuxProvider.distros] (la lista la fija el backend). */
@Composable
fun DistroSelectorScreen(
    theme: TerminalTheme,
    items: List<DistroItem>,
    message: String?,
    onSelect: (DistroItem) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        PanelHeader(theme, "Distribuciones de Linux", onBack)
        Spacer(Modifier.height(6.dp))
        TermLabel(
            "La imagen incluida se verifica antes de instalar. Cambiar de sistema cierra la sesión actual.",
            theme, color = theme.dim, size = 13,
        )
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            TermLabel(message, theme, color = theme.prompt, size = 13,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) {
            TermLabel("No hay distribuciones disponibles.", theme, color = theme.dim, size = 14)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { item ->
                val stateLabel = when {
                    item.active -> "Active"
                    item.installed -> "Instalado"
                    else -> "Disponible"
                }
                val detail = listOfNotNull(item.id, item.sizeLabel.takeIf { it.isNotEmpty() }).joinToString(" · ")
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .border(1.dp, if (item.active) theme.prompt else theme.dim, RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button) { onSelect(item) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        TermLabel(
                            item.name,
                            theme, color = if (item.active) theme.prompt else theme.foreground, size = 15, bold = item.active,
                        )
                        TermLabel(detail, theme, color = theme.dim, size = 12)
                    }
                    TermLabel(stateLabel, theme, color = if (item.active) theme.prompt else theme.dim, size = 13)
                }
            }
        }
    }
}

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
                .background(theme.background, RoundedCornerShape(22.dp))
                .border(1.dp, theme.error, RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(title, style = style.copy(color = theme.error, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            BasicText(body, style = style, modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ConfirmButton("Cancelar", theme.prompt, primary = true, onClick = onCancel, modifier = Modifier.focusRequester(cancelFocus))
                ConfirmButton(confirmLabel, theme.error, primary = false, onClick = onConfirm)
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { cancelFocus.requestFocus() } }
}

@Composable
private fun ConfirmButton(label: String, color: androidx.compose.ui.graphics.Color, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        label,
        style = TextStyle(color = color, fontFamily = TermFont, fontSize = 15.sp, fontWeight = if (primary) FontWeight.Bold else null),
        modifier = modifier
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .border(1.dp, color, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun PanelHeader(theme: TerminalTheme, title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TermLabel(title, theme, color = theme.prompt, size = 18, bold = true, modifier = Modifier.weight(1f).semantics { heading() })
        PanelButton(theme, "Atrás", enabled = true, onClick = onBack)
    }
}

@Composable
private fun StatusRow(theme: TerminalTheme, label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, theme.dim.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermLabel(label, theme, color = theme.dim, size = 14, modifier = Modifier.weight(1f))
        TermLabel(value, theme, color = theme.foreground, size = 14, bold = true)
    }
}

@Composable
private fun PanelButton(theme: TerminalTheme, label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    BasicText(
        label,
        style = TextStyle(color = if (enabled) theme.prompt else theme.dim, fontFamily = TermFont, fontSize = 14.sp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .border(1.dp, if (enabled) theme.prompt else theme.dim, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    )
}
