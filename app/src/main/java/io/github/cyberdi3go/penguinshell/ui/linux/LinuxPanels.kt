/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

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
import io.github.cyberdi3go.penguinshell.api.LinuxStatus
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.components.TermLabel
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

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
        PanelHeader(theme, "Linux status", onBack)
        StatusRow(theme, "Distro", summary.distroLabel)
        StatusRow(theme, "User", summary.userLabel)
        StatusRow(theme, "Network", summary.networkLabel)
        StatusRow(theme, "Storage used", summary.diskLabel)
        StatusRow(theme, "Session", summary.sessionLabel)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Distros", enabled = !backup.busy, onClick = onOpenDistros, modifier = Modifier.weight(1f))
            PanelButton(theme, "Refresh", enabled = !backup.busy, onClick = onRefresh, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Clear session", enabled = !backup.busy, onClick = onClearBuffer, modifier = Modifier.weight(1f))
            if (sessionRunning) {
                PanelButton(theme, "Restart", enabled = !backup.busy, onClick = onRestartSession, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(6.dp))
        TermLabel("Backups", theme, color = theme.prompt, size = 14, bold = true, modifier = Modifier.semantics { heading() })
        TermLabel(
            "Single archive with launcher settings, home, and distro. Chosen file only; no storage permissions.",
            theme, color = theme.dim, size = 13,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            PanelButton(theme, "Export backup", enabled = !backup.busy, onClick = onExportBackup, modifier = Modifier.weight(1f))
            PanelButton(theme, "Import backup", enabled = !backup.busy, onClick = onImportBackup, modifier = Modifier.weight(1f))
        }
        if (backup.busy) {
            TermLabel("Working on backup archive…", theme, color = theme.prompt, size = 13,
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
        PanelHeader(theme, "Linux distributions", onBack)
        Spacer(Modifier.height(6.dp))
        TermLabel(
            "Official verified images only. Install downloads the image; switching closes the current session.",
            theme, color = theme.dim, size = 13,
        )
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            TermLabel(message, theme, color = theme.prompt, size = 13,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) {
            TermLabel("No distributions available.", theme, color = theme.dim, size = 14)
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(items, key = { it.id }) { item ->
                val stateLabel = when {
                    item.active -> "Active"
                    item.installed -> "Installed"
                    else -> "Available"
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
            title = "Install $name?",
            body = "This downloads a verified official image and may take several minutes.",
            confirmLabel = "Install",
            onCancel = onCancel,
            onConfirm = onConfirm,
        )
    } else {
        SafeConfirmDialog(
            theme = theme,
            title = "Switch to $name?",
            body = "This closes the current Linux session and switches the active distribution.",
            confirmLabel = "Switch",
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
        title = "Potentially dangerous command",
        body = "${prompt.reason}\n\nCommand: ${prompt.command}",
        confirmLabel = "Run anyway",
        onCancel = onCancel,
        onConfirm = onConfirm,
    )
}

/** confirmación antes de importar una copia (avisa que sobrescribe; Cancel por defecto). */
@Composable
fun BackupImportConfirmDialog(theme: TerminalTheme, fileName: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    SafeConfirmDialog(
        theme = theme,
        title = "Import backup?",
        body = "This will overwrite your current launcher settings, home files, and Linux distro.\n\nFile: $fileName",
        confirmLabel = "Overwrite and import",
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
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.error, RoundedCornerShape(6.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(title, style = style.copy(color = theme.error, fontSize = 17.sp, fontWeight = FontWeight.Bold))
            BasicText(body, style = style)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ConfirmButton("Cancel", theme.prompt, primary = true, onClick = onCancel, modifier = Modifier.focusRequester(cancelFocus))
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
            .border(1.dp, color, RoundedCornerShape(4.dp))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun PanelHeader(theme: TerminalTheme, title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TermLabel(title, theme, color = theme.prompt, size = 18, bold = true, modifier = Modifier.weight(1f).semantics { heading() })
        PanelButton(theme, "Back", enabled = true, onClick = onBack)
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
