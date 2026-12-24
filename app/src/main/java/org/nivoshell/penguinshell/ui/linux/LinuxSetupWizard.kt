/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import org.nivoshell.penguinshell.ui.components.staysInView
import org.nivoshell.penguinshell.ui.components.clearOfKeyboard
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.terminal.SoftKeyboardPolicy
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

private val setupInk = Color(0xfff3f6ff)
private val setupHint = Color(0xffc0cbde)
private val setupError = Color(0xffffb5b1)
private val setupField = Color(0xff0a1220)
private val setupMint = Color(0xff91ebd7)

// Passwords stay in the two native views. Neither the scroll state nor the
// layout used when the keyboard opens can save their contents.
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinuxSetupWizard(
    theme: TerminalTheme,
    user: String,
    message: String?,
    busy: Boolean,
    onSubmit: (String, SecretSource, SecretSource) -> Unit,
    onCancel: () -> Unit,
    accent: Color = setupMint,
) {
    var username by remember { mutableStateOf(if (UsernameRule.isValid(user)) user else UsernameRule.DEFAULT) }
    val pw = remember { mutableStateOf<SecretSource?>(null) }
    val again = remember { mutableStateOf<SecretSource?>(null) }
    var nextField by remember { mutableIntStateOf(0) }
    val action = if (accent.luminance() >= .35f) accent.copy(alpha = 1f) else setupMint
    val style = TextStyle(color = setupInk, fontFamily = TermFont, fontSize = 16.sp)
    val caption = TextStyle(color = setupHint, fontSize = 13.sp, lineHeight = 18.sp)
    val nameOk = UsernameRule.isValid(username)
    val submit = {
        val a = pw.value
        val b = again.value
        if (a != null && b != null && !busy && UsernameRule.isValid(username)) onSubmit(username, a, b)
    }
    LauncherBackHandler { if (!busy) onCancel() }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color(0xff050b16).copy(alpha = .94f))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
            .clearOfKeyboard()
            .semantics { paneTitle = "Cuenta de Debian" },
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth >= 640.dp
        val compact = maxHeight < 410.dp
        val inset = if (compact) 10.dp else 18.dp
        val gap = if (compact) 7.dp else 12.dp
        val shape = RoundedCornerShape(if (compact) 22.dp else 30.dp)
        val glass = remember(action, theme.background) {
            Brush.linearGradient(listOf(
                action.copy(alpha = .09f).compositeOver(Color(0xff132037)),
                Color(0xff121c2c),
                theme.background.copy(alpha = .06f).compositeOver(Color(0xff101929)),
            ))
        }
        Column(
            Modifier.widthIn(max = if (wide) 930.dp else 492.dp).fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 12.dp)
                .clip(shape).background(glass)
                .border(1.dp, action.copy(alpha = .24f), shape)
                .padding(inset),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
          // Solo se desplazan los campos: el aviso y los botones están siempre a la vista.
          Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(gap),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(
                    "Crear cuenta de Debian",
                    style = TextStyle(color = setupInk, fontSize = if (compact) 19.sp else 23.sp, fontWeight = FontWeight.Bold),
                    modifier = Modifier.semantics { heading() },
                )
                BasicText("La cuenta es local. Usa una contraseña exclusiva para sudo.", style = caption)
            }
            // Keep the same native editors alive when the available width changes.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = if (wide) 3 else 1,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                FieldBox(Modifier.weight(1f), "Usuario", caption, !nameOk) {
                    BasicTextField(
                        value = username,
                        onValueChange = { username = it },
                        singleLine = true,
                        enabled = !busy,
                        textStyle = style,
                        cursorBrush = SolidColor(action),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.None,
                            autoCorrectEnabled = false,
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Usuario" },
                    )
                }
                FieldBox(Modifier.weight(1f), "Contraseña", caption) {
                    SecretField(
                        textColor = setupInk,
                        textSizeSp = 16f,
                        modifier = Modifier.fillMaxWidth(),
                        description = "Contraseña",
                        requestFocus = SoftKeyboardPolicy.passwordMayRequestFocus(
                            flowActive = true, userTappedOrDialogRequires = true,
                        ),
                        onReady = { pw.value = it },
                        onDone = { if (!busy) nextField++ },
                        next = true,
                        enabled = !busy,
                    )
                }
                FieldBox(Modifier.weight(1f), "Repite la contraseña", caption) {
                    SecretField(
                        textColor = setupInk,
                        textSizeSp = 16f,
                        modifier = Modifier.fillMaxWidth(),
                        description = "Repite la contraseña",
                        focusTick = nextField,
                        onReady = { again.value = it },
                        onDone = { submit() },
                        enabled = !busy,
                    )
                }
            }
          }
            val hint = if (!nameOk) {
                "Elige un usuario válido, por ejemplo, user1."
            } else setupMessage(message)
            if (hint != null) {
                BasicText(
                    hint,
                    style = caption.copy(color = if (busy) action else setupError),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WizardButton(Modifier.weight(1f), "Cancelar", !busy, null, onCancel)
                WizardButton(Modifier.weight(1f), "Crear", !busy && nameOk, action, submit)
            }
        }
    }
}

private fun setupMessage(message: String?): String? = when (message) {
    null -> null
    PasswordSetupRules.message(PasswordSetupRules.Result.EMPTY) -> "Escribe una contraseña sin saltos de línea ni caracteres de control."
    PasswordSetupRules.message(PasswordSetupRules.Result.MISMATCH) -> "Las contraseñas no coinciden. Vuelve a escribirlas."
    PasswordSetupRules.message(PasswordSetupRules.Result.TOO_LONG) -> "La contraseña admite hasta ${PasswordSetupRules.MAX_LENGTH} caracteres."
    PasswordSetupRules.message(PasswordSetupRules.Result.INVALID) -> "La contraseña contiene un carácter no válido."
    else -> message
}

@Composable
private fun FieldBox(
    modifier: Modifier, label: String, labelStyle: TextStyle, error: Boolean = false, content: @Composable () -> Unit,
) {
    Column(modifier.staysInView(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BasicText(label, style = labelStyle.copy(fontWeight = FontWeight.Medium))
        val shape = RoundedCornerShape(16.dp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .background(setupField, shape)
                .border(1.dp, if (error) setupError else setupHint.copy(alpha = .25f), shape)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
    }
}

@Composable
private fun WizardButton(modifier: Modifier, label: String, enabled: Boolean, primary: Color?, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(17.dp))
            .background(if (enabled && primary != null) primary else Color.White.copy(alpha = .085f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            label,
            style = TextStyle(
                color = if (!enabled) setupHint else if (primary == null) setupInk else setupField,
                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            ),
        )
    }
}
