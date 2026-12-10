/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme

/**
 * asistente del primer arranque de Linux. Campo Username (por defecto `user`,
 * validado en vivo con [UsernameRule]) y dos campos de contraseña de la plataforma
 * ([SecretField]). La contraseña no pasa a String; el ViewModel lee, valida, entrega y borra
 * ([SecretInput], [PasswordSetupRules]). Al aceptar se envía el nombre junto a las contraseñas.
 */
@Composable
fun LinuxSetupWizard(
    theme: TerminalTheme,
    user: String,
    message: String?,
    busy: Boolean,
    onSubmit: (String, SecretSource, SecretSource) -> Unit,
    onCancel: () -> Unit,
) {
    val username = remember { mutableStateOf(if (UsernameRule.isValid(user)) user else UsernameRule.DEFAULT) }
    val pw = remember { mutableStateOf<SecretSource?>(null) }
    val again = remember { mutableStateOf<SecretSource?>(null) }
    val style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 16.sp)
    val dim = style.copy(color = theme.dim, fontSize = 13.sp)
    val nameOk = UsernameRule.isValid(username.value)
    val nameError = UsernameRule.message(username.value)
    val submit = {
        val a = pw.value
        val b = again.value
        val name = username.value
        if (a != null && b != null && !busy && UsernameRule.isValid(name)) onSubmit(name, a, b)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(theme.background.copy(alpha = 0.96f))
 // Tapa el terminal: los toques no pasan a lo de debajo.
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText("Linux first-time setup", style = style.copy(color = theme.prompt, fontSize = 18.sp))
            FieldBox(theme, "Username", dim) {
                BasicTextField(
                    value = username.value,
                    onValueChange = { username.value = it },
                    singleLine = true,
                    textStyle = style,
                    cursorBrush = SolidColor(theme.cursor),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Username" },
                )
            }
            if (nameError != null) {
                BasicText(
                    nameError,
                    style = style.copy(color = theme.error, fontSize = 13.sp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            BasicText("Choose a password for sudo. It is sent only to chpasswd and never stored.", style = dim)
            FieldBox(theme, "Password", dim) {
                SecretField(
                    textColor = theme.foreground,
                    textSizeSp = 16f,
                    modifier = Modifier.fillMaxWidth(),
                    description = "Password input",
                    requestFocus = io.github.cyberdi3go.penguinshell.ui.terminal.SoftKeyboardPolicy.passwordMayRequestFocus(
                        flowActive = true,
                        userTappedOrDialogRequires = true,
                    ),
                    onReady = { pw.value = it },
                )
            }
            FieldBox(theme, "Confirm password", dim) {
                SecretField(
                    textColor = theme.foreground,
                    textSizeSp = 16f,
                    modifier = Modifier.fillMaxWidth(),
                    description = "Confirm password input",
                    requestFocus = false,
                    onReady = { again.value = it },
                    onDone = { submit() },
                )
            }
            if (message != null) {
                BasicText(
                    message,
                    style = style.copy(color = theme.error, fontSize = 14.sp),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                WizardButton(theme, "Cancel", enabled = !busy, onClick = onCancel)
                WizardButton(theme, "Create user", enabled = !busy && nameOk, onClick = submit)
            }
        }
    }
}

@Composable
private fun FieldBox(theme: TerminalTheme, label: String, labelStyle: TextStyle, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(label, style = labelStyle)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(1.dp, theme.dim, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
    }
}

@Composable
private fun WizardButton(theme: TerminalTheme, label: String, enabled: Boolean, onClick: () -> Unit) {
    BasicText(
        label,
        style = TextStyle(color = if (enabled) theme.prompt else theme.dim, fontFamily = TermFont, fontSize = 16.sp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .border(1.dp, if (enabled) theme.prompt else theme.dim, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
