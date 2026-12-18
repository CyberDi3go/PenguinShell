/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.settings

import io.github.cyberdi3go.penguinshell.ui.components.BackgroundGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.core.NameRules
import io.github.cyberdi3go.penguinshell.data.SettingsStoreImpl
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.components.TermLabel
import io.github.cyberdi3go.penguinshell.ui.terminal.promptText
import io.github.cyberdi3go.penguinshell.ui.terminal.resolvePromptColor
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes

/** Lo que enseñan los ajustes. Sin Android: se puede renderizar en tests. */
@Immutable
data class SettingsUi(
    val settings: TerminalSettings,
    val wrap: Boolean,
    val header: Boolean,
    val shortPrompt: Boolean = false,
 /** Resultado de la última copia o importación (null = nada). */
    val message: String? = null,
)

/**
 * Ajustes (filosofía terminal minimalista):
 * - Usuario, equipo y color del prompt se editan cómodamente aquí con vista previa en vivo.
 * - El resto de filas escriben la orden `set`/`config` en la línea de órdenes para aplicarla con Intro.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    theme: TerminalTheme,
    ui: SettingsUi,
    onWrite: (String) -> Unit,
    onEmergencyExit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectPromptColor: (String) -> Unit = {},
    onSaveIdentity: (String, String) -> Unit = { _, _ -> },
    onToggleHideNavBar: (Boolean) -> Unit = {},
    onToggleExtraKeys: (Boolean) -> Unit = {},
 /** velocidad de los gestos arriba/abajo y cómo cambiarla (slow → normal → fast). */
    swipeSpeed: io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed =
        io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed.DEFAULT,
    onCycleSwipeSpeed: () -> Unit = {},
 /** abrir panel de estado de Linux y selector de distros. */
    linuxSummary: String = "",
    onOpenLinuxStatus: () -> Unit = {},
    onOpenDistros: () -> Unit = {},
 /** minutos de inactividad antes de parar Linux (`set linux idle`, 1-30). */
    linuxIdleMinutes: Int = IdleMinutesRule.DEFAULT,
) {
    val s = ui.settings
    val on = stringResource(R.string.value_on)
    val off = stringResource(R.string.value_off)
    val backLabel = stringResource(R.string.back)

    var userDraft by remember(s.user) { mutableStateOf(s.user) }
    var hostDraft by remember(s.host) { mutableStateOf(s.host) }
    var savedFeedback by remember { mutableStateOf(false) }

    val uTrim = userDraft.trim()
 // el equipo es una etiqueta RFC 1123 (minúsculas, cifras y guion; 1-63).
    val hTrim = HostnameRule.normalize(hostDraft)
    val hostError: String? = if (hTrim.isEmpty()) null else HostnameRule.message(hTrim)
    val identityError: Int? = when {
        uTrim.isEmpty() || hTrim.isEmpty() -> R.string.settings_err_empty
        !NameRules.isValid(uTrim) || !NameRules.isValid(hTrim) -> R.string.settings_err_identity
        else -> null
    }
    val identityDirty = uTrim != s.user || hTrim != s.host
    val saveIdentity = {
        if (identityError == null && hostError == null) {
            onSaveIdentity(uTrim, hTrim)
            savedFeedback = true
        }
    }

    Box(modifier.fillMaxSize().background(theme.background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                TermLabel(
                    "←", theme, color = theme.dim, size = 18,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = backLabel }
                        .clickable(role = Role.Button) { onBack() }
                        .padding(end = 16.dp, top = 12.dp, bottom = 12.dp),
                )
                TermLabel(stringResource(R.string.settings_title), theme, color = theme.dim, size = 15, modifier = Modifier.semantics { heading() })
            }
            TermLabel(stringResource(R.string.settings_kiss_hint), theme, color = theme.dim.copy(alpha = 0.8f), size = 13, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))

            Group(stringResource(R.string.settings_group_look), theme)

 // Vista previa del prompt + edición directa de user y host
            val previewUser = uTrim.ifEmpty { s.user }
            val previewHost = hTrim.ifEmpty { s.host }
            val previewAnnotated = remember(previewUser, previewHost, theme, s.promptColor) {
                buildAnnotatedString {
                    append(promptText(
                        io.github.cyberdi3go.penguinshell.ui.terminal.UnifiedPrompt.format(
                            io.github.cyberdi3go.penguinshell.ui.terminal.UnifiedPrompt.Inputs(previewUser, previewHost, linuxOn = true, cwd = "~"),
                        ),
                        theme, s.promptColor,
                    ))
                    withStyle(SpanStyle(color = theme.foreground)) { append("ls") }
                }
            }
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                TermLabel(stringResource(R.string.settings_prompt), theme, color = theme.foreground, size = 16)
                TermLabel("set user · set hostname · set prompt", theme, color = theme.dim, size = 12)
                BasicText(
                    text = previewAnnotated,
                    style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 15.sp, lineHeight = 22.sp),
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                )
                IdentityField(
                    label = stringResource(R.string.settings_user),
                    value = userDraft,
                    onValueChange = { userDraft = it; savedFeedback = false },
                    onDone = saveIdentity,
                    theme = theme,
                )
                Spacer(Modifier.height(8.dp))
                IdentityField(
                    label = stringResource(R.string.settings_host),
                    value = hostDraft,
                    onValueChange = { hostDraft = it; savedFeedback = false },
                    onDone = saveIdentity,
                    theme = theme,
                )
                val shownError = identityError?.let { stringResource(it) } ?: hostError
                if (shownError != null) {
                    TermLabel(
                        shownError,
                        theme,
                        color = theme.error,
                        size = 12,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val canSave = identityError == null && hostError == null && identityDirty
                    val saveColor = if (canSave) resolvePromptColor(s.promptColor, theme) else theme.dim
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .border(1.dp, saveColor.copy(alpha = if (canSave) 0.9f else 0.4f), RoundedCornerShape(4.dp))
                            .clickable(enabled = canSave, role = Role.Button) { saveIdentity() }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TermLabel(stringResource(R.string.settings_save), theme, color = saveColor, size = 14)
                    }
                    if (savedFeedback && !identityDirty) {
                        TermLabel(stringResource(R.string.settings_saved), theme, color = theme.dim, size = 13)
                    }
                }
            }

 // Selector de color del prompt (`user@host`)
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TermLabel(stringResource(R.string.settings_prompt_color), theme, color = theme.foreground, size = 16, modifier = Modifier.weight(1f))
                    TermLabel(s.promptColor, theme, color = resolvePromptColor(s.promptColor, theme), size = 15)
                }
                TermLabel("set prompt-color", theme, color = theme.dim, size = 12)
            }
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                SettingsStoreImpl.PROMPT_COLORS.forEach { c ->
                    val selected = c == s.promptColor
                    val swatch = resolvePromptColor(c, theme)
                    val chipText = remember(c, selected, swatch, theme) {
                        buildAnnotatedString {
                            withStyle(SpanStyle(color = swatch, fontWeight = FontWeight.Bold)) { append("● ") }
                            withStyle(
                                SpanStyle(
                                    color = if (selected) theme.foreground else theme.dim,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                ),
                            ) {
                                append(if (selected) "[$c]" else c)
                            }
                        }
                    }
                    BasicText(
                        text = chipText,
                        style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 14.sp, lineHeight = 20.sp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button, onClickLabel = "set prompt-color $c") {
                                onSelectPromptColor(c)
                            }
                            .padding(end = 16.dp, top = 14.dp, bottom = 14.dp),
                    )
                }
            }

            SettingRow(stringResource(R.string.settings_theme), TerminalThemes.byId(s.themeId).id, "set theme", theme) { onWrite("set theme ") }
            FlowRow(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                TerminalThemes.all.forEach { t ->
                    val selected = t.id == TerminalThemes.byId(s.themeId).id
                    TermLabel(
                        t.id, theme,
                        color = if (selected) theme.prompt else theme.dim,
                        size = 14,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable(role = Role.Button) { onWrite("set theme ${t.id}") }
                            .padding(end = 18.dp, top = 14.dp, bottom = 14.dp),
                    )
                }
            }
            SettingRow(stringResource(R.string.settings_font), "${s.fontSizeSp.toInt()} sp", "set font", theme) { onWrite("set font ") }
            SettingRow(stringResource(R.string.settings_header), if (ui.header) on else off, "set header on|off", theme) { onWrite(if (ui.header) "set header off" else "set header on") }
            SettingRow(stringResource(R.string.settings_wrap), if (ui.wrap) on else off, "set wrap on|off", theme) { onWrite(if (ui.wrap) "set wrap off" else "set wrap on") }
 // Linux se para solo tras estos minutos sin uso (1-30, por defecto 5).
            SettingRow("Linux idle stop", "$linuxIdleMinutes min", "set linux idle 1-30", theme) {
                onWrite("set linux idle ${IdleMinutesRule.next(linuxIdleMinutes)}")
            }
            SettingRow("Swipe speed (history up/down)", swipeSpeed.label, "slow | normal | fast", theme) { onCycleSwipeSpeed() }
            SettingRow(stringResource(R.string.settings_app_sort), s.appSort, "set app-sort name|recent|frequent", theme) {
                val sorts = listOf("name", "recent", "frequent")
                onWrite("set app-sort ${sorts[(sorts.indexOf(s.appSort) + 1).mod(sorts.size)]}")
            }
            SettingRow(stringResource(R.string.settings_gesture_tap2), "none", "set gesture-tap2 none (reserved)", theme) {
                onWrite("set gesture-tap2 none")
            }
            SettingRow(stringResource(R.string.settings_gesture_hold), s.gestureLongPress, "set gesture-hold clear|palette|none", theme) {
                onWrite("set gesture-hold ${BackgroundGestures.next(s.gestureLongPress)}")
            }
            ToggleSettingRow(
                label = stringResource(R.string.settings_hide_nav_bar),
                checked = s.hideNavBar,
                onLabel = on,
                offLabel = off,
                command = "set hide-nav on|off",
                accentColor = resolvePromptColor(s.promptColor, theme),
                theme = theme,
                onToggle = onToggleHideNavBar,
            )
            ToggleSettingRow(
                label = stringResource(R.string.settings_extra_keys),
                checked = s.extraKeys,
                onLabel = on,
                offLabel = off,
                command = "set ctrl-hint on|off",
                accentColor = resolvePromptColor(s.promptColor, theme),
                theme = theme,
                onToggle = onToggleExtraKeys,
            )

            Group(stringResource(R.string.settings_group_favs), theme)
            SettingRow(
                stringResource(R.string.settings_favorites),
                if (s.favorites.isEmpty()) stringResource(R.string.fav_empty) else s.favorites.joinToString(", "),
                "fav add · fav rm",
                theme,
            ) { onWrite("fav add ") }

            Group(stringResource(R.string.settings_group_file), theme)
            SettingRow(stringResource(R.string.settings_export), stringResource(R.string.settings_export_value), "config export file", theme) { onWrite("config export file") }
            SettingRow(stringResource(R.string.settings_import), stringResource(R.string.settings_import_value), "config import", theme) { onWrite("config import") }
            if (ui.message != null) TermLabel(ui.message, theme, color = theme.dim, size = 13, modifier = Modifier.padding(vertical = 6.dp))

            Group("Linux", theme)
            SettingRow("Linux status", linuxSummary.ifEmpty { "Status & backups" }, "status · export/import", theme) { onOpenLinuxStatus() }
            SettingRow("Debian Linux", linuxSummary.ifEmpty { "Install or open" }, "debian linux", theme) { onOpenDistros() }

            Group(stringResource(R.string.settings_group_system), theme)
            SettingRow(stringResource(R.string.settings_default_launcher), "", "setdefault", theme) { onWrite("setdefault") }
 // La salida de emergencia SÍ actúa al tocar: nunca debe pedir nada más.
            SettingRow(stringResource(R.string.settings_emergency), stringResource(R.string.settings_emergency_value), "exit", theme, accent = true) { onEmergencyExit() }
            Spacer(Modifier.height(48.dp))
        }
    }
}

@Composable
private fun IdentityField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    theme: TerminalTheme,
) {
    val fieldStyle = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 15.sp, lineHeight = 20.sp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, theme.dim.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TermLabel(label, theme, color = theme.dim, size = 13, modifier = Modifier.widthIn(min = 68.dp))
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = fieldStyle,
            cursorBrush = SolidColor(theme.cursor),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label },
        )
    }
}

@Composable
private fun Group(title: String, theme: TerminalTheme) {
    TermLabel(title, theme, color = theme.dim.copy(alpha = 0.8f), size = 12, modifier = Modifier.padding(top = 20.dp, bottom = 2.dp).semantics { heading() })
}

@Composable
private fun SettingRow(label: String, value: String, command: String, theme: TerminalTheme, accent: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = command) { onClick() }
            .padding(vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TermLabel(label, theme, color = if (accent) theme.prompt else theme.foreground, size = 16, modifier = Modifier.weight(1f), maxLines = 2)
            if (value.isNotEmpty()) TermLabel(value, theme, color = theme.foreground.copy(alpha = 0.85f), size = 15, maxLines = 2, modifier = Modifier.widthIn(max = 220.dp).padding(start = 12.dp))
        }
        TermLabel(command, theme, color = theme.dim, size = 12, maxLines = 2)
    }
}

@Composable
private fun ToggleSettingRow(
    label: String,
    checked: Boolean,
    onLabel: String,
    offLabel: String,
    command: String,
    accentColor: androidx.compose.ui.graphics.Color,
    theme: TerminalTheme,
    onToggle: (Boolean) -> Unit,
) {
    val badgeText = remember(checked, onLabel, offLabel, accentColor, theme) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = if (checked) accentColor else theme.dim, fontWeight = FontWeight.Bold)) {
                append(if (checked) "● " else "○ ")
            }
            withStyle(
                SpanStyle(
                    color = if (checked) theme.foreground else theme.dim,
                    fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                ),
            ) {
                append(if (checked) onLabel else offLabel)
            }
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle)
            .padding(vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TermLabel(label, theme, color = theme.foreground, size = 16, modifier = Modifier.weight(1f), maxLines = 2)
            Box(
                Modifier
                    .padding(start = 12.dp)
                    .border(
                        width = 1.dp,
                        color = (if (checked) accentColor else theme.dim).copy(alpha = if (checked) 0.8f else 0.45f),
                        shape = RoundedCornerShape(4.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                BasicText(
                    text = badgeText,
                    style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 14.sp, lineHeight = 18.sp),
                )
            }
        }
        TermLabel(command, theme, color = theme.dim, size = 12, maxLines = 2)
    }
}
