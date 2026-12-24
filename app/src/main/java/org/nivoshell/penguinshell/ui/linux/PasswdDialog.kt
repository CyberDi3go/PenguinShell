/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import androidx.compose.ui.semantics.paneTitle
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import org.nivoshell.penguinshell.ui.components.staysInView
import org.nivoshell.penguinshell.ui.components.clearOfKeyboard
import android.app.Activity
import android.app.KeyguardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nivoshell.penguinshell.api.DeviceLockResult
import org.nivoshell.penguinshell.api.LinuxProvider
import org.nivoshell.penguinshell.api.PasswdFlow
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

/** decisiones puras de la UI de `linux passwd` (con test). */
object PasswdUi {
    const val LOCK_TITLE = "Cambiar la contraseña de Linux"
    const val LOCK_BODY = "Confirma el bloqueo de pantalla para cambiar la contraseña del usuario de Linux."
    const val FORM_TITLE = "Contraseña nueva de Linux"
    const val FORM_HINT = "La usa sudo. La app nunca la guarda."
    const val RUNNING = "Cambiando la contraseña…"

 /** null = lanzar la confirmación del bloqueo; si no, la respuesta directa a LÓGICA. */
    fun lockDecision(deviceSecure: Boolean, intentAvailable: Boolean): DeviceLockResult? = when {
        !deviceSecure || !intentAvailable -> DeviceLockResult.NO_SECURE_LOCK
        else -> null
    }

    fun lockResult(resultCode: Int): DeviceLockResult =
        if (resultCode == Activity.RESULT_OK) DeviceLockResult.CONFIRMED else DeviceLockResult.CANCELLED

 /** Pasos con diálogo propio de la UI ([PasswdFlow.Done]/[PasswdFlow.Failed] los escribe LÓGICA). */
    fun showsForm(step: PasswdFlow): Boolean = step == PasswdFlow.AskNewPassword
    fun showsRunning(step: PasswdFlow): Boolean = step == PasswdFlow.Running

 /** Cancelar: vacía los dos campos antes de avisar a LÓGICA. */
    fun cancel(a: SecretSource?, b: SecretSource?, onCancel: () -> Unit) {
        a?.let(SecretFieldConfig::onClose); b?.let(SecretFieldConfig::onClose)
        onCancel()
    }

 /**
 * Lee los dos campos y se los da a [onNew] tal cual (sin recortar). Los campos se vacían siempre.
 * Si alguno pasa del tope no se envía nada (sin recorte silencioso). Devuelve el motivo o null.
 */
    fun submit(a: SecretSource, b: SecretSource, onNew: (CharArray, CharArray) -> String?): String? {
        if (SecretInput.tooLong(a) || SecretInput.tooLong(b)) {
            a.clear(); b.clear()
            return PasswordSetupRules.message(PasswordSetupRules.Result.TOO_LONG)
        }
        val pw = SecretInput.read(a)
        val again = SecretInput.read(b)
        a.clear(); b.clear()
        return try {
            runCatching { onNew(pw, again) }.getOrElse { "No se pudo cambiar la contraseña." }
        } finally {
 // LÓGICA ya los pone a cero; esto solo es por si acaso (después de la llamada).
            SecretInput.wipe(pw); SecretInput.wipe(again)
        }
    }
}

/** diálogos de `linux passwd` (bloqueo del móvil, nueva contraseña dos veces, en curso). */
@Composable
fun PasswdFlowHost(theme: TerminalTheme, provider: LinuxProvider) {
    val step by provider.passwdFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
 // Que girar la pantalla no relance la confirmación del bloqueo.
    var lockLaunched by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        provider.onDeviceLockResult(PasswdUi.lockResult(r.resultCode))
    }
    LaunchedEffect(step) {
        if (step != PasswdFlow.ConfirmDeviceLock) {
            lockLaunched = false
            return@LaunchedEffect
        }
        if (lockLaunched) return@LaunchedEffect
        val km = context.getSystemService(KeyguardManager::class.java)
        val secure = km?.isDeviceSecure == true
        @Suppress("DEPRECATION")
        val intent = if (secure) km?.createConfirmDeviceCredentialIntent(PasswdUi.LOCK_TITLE, PasswdUi.LOCK_BODY) else null
        val direct = PasswdUi.lockDecision(secure, intent != null)
        if (direct != null || intent == null) {
            provider.onDeviceLockResult(direct ?: DeviceLockResult.NO_SECURE_LOCK)
        } else {
            lockLaunched = true
            runCatching { launcher.launch(intent) }.onFailure {
                lockLaunched = false
                provider.onDeviceLockResult(DeviceLockResult.CANCELLED)
            }
        }
    }
    when {
        PasswdUi.showsForm(step) -> PasswdForm(theme, provider)
        PasswdUi.showsRunning(step) -> PasswdRunning(theme)
    }
}

@Composable
private fun PasswdForm(theme: TerminalTheme, provider: LinuxProvider) {
    val pw = remember { mutableStateOf<SecretSource?>(null) }
    val again = remember { mutableStateOf<SecretSource?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 16.sp)
    val dim = style.copy(color = theme.dim, fontSize = 13.sp)
    val cancel = { PasswdUi.cancel(pw.value, again.value, provider::cancelPasswd) }
    val submit = {
        val a = pw.value
        val b = again.value
        if (a != null && b != null) message = PasswdUi.submit(a, b, provider::onNewPassword)
    }
    // Sin ventana aparte: así sube con el teclado igual que el resto de la app.
    org.nivoshell.penguinshell.ui.LauncherBackHandler(onBack = cancel)
    Box(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = .6f))
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false).consume() } }
            .clearOfKeyboard().padding(16.dp)
            .semantics { paneTitle = PasswdUi.FORM_TITLE },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp)
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.prompt, RoundedCornerShape(6.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText(PasswdUi.FORM_TITLE, style = style.copy(color = theme.prompt, fontSize = 17.sp))
            BasicText(PasswdUi.FORM_HINT, style = dim)
            Field(theme, "Contraseña", dim) {
                SecretField(
                    textColor = theme.foreground,
                    textSizeSp = 16f,
                    modifier = Modifier.fillMaxWidth(),
                    description = "Contraseña nueva",
                    requestFocus = true,
                    onReady = { pw.value = it },
                )
            }
            Field(theme, "Repite la contraseña", dim) {
                SecretField(
                    textColor = theme.foreground,
                    textSizeSp = 16f,
                    modifier = Modifier.fillMaxWidth(),
                    description = "Repite la contraseña nueva",
                    onReady = { again.value = it },
                    onDone = { submit() },
                )
            }
          }
            message?.let {
                BasicText(it, style = style.copy(color = theme.error, fontSize = 14.sp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Button(theme, "Cancelar", onClick = cancel)
                Button(theme, "Cambiar", onClick = submit)
            }
        }
    }
}

@Composable
private fun PasswdRunning(theme: TerminalTheme) {
    Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        BasicText(
            PasswdUi.RUNNING,
            style = TextStyle(color = theme.foreground, fontFamily = TermFont, fontSize = 16.sp),
            modifier = Modifier
                .background(theme.background, RoundedCornerShape(6.dp))
                .border(1.dp, theme.dim, RoundedCornerShape(6.dp))
                .padding(20.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@Composable
private fun Field(theme: TerminalTheme, label: String, labelStyle: TextStyle, content: @Composable () -> Unit) {
    Column(Modifier.staysInView(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(label, style = labelStyle)
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .border(1.dp, theme.dim, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) { content() }
    }
}

@Composable
private fun Button(theme: TerminalTheme, label: String, onClick: () -> Unit) {
    BasicText(
        label,
        style = TextStyle(color = theme.prompt, fontFamily = TermFont, fontSize = 16.sp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .border(1.dp, theme.prompt, RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
