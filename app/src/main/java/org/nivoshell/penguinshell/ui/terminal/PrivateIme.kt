/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * la línea de órdenes y la búsqueda piden al teclado que no
 * aprenda ni sugiera (órdenes y contraseñas no acaban en su diccionario).
 */
object PrivateImeFlags {
    fun imeOptions(current: Int): Int = current or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING

 /** Sin sugerencias ni autocorrección; solo si es un campo de texto (no toca números ni contraseñas). */
    fun inputType(current: Int): Int {
        if (current and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return current
        return (current and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT.inv() and InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE.inv()) or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    }
}

// Android IMEs can convert the hardware keypad's Enter to a literal newline
// before Compose sees the key. Never infer an action from pasted text.
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.keypadEnter(enabled: Boolean = true, submit: () -> Unit): Modifier =
    onPreInterceptKeyBeforeSoftKeyboard { event ->
        if (!enabled || event.key != Key.NumPadEnter || (event.isCtrlPressed && event.isAltPressed)) {
            false
        } else {
            if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) submit()
            true
        }
    }

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PrivateIme(content: @Composable () -> Unit) {
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            val wrapped = object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val ic = request.createInputConnection(outAttributes)
                    outAttributes.imeOptions = PrivateImeFlags.imeOptions(outAttributes.imeOptions)
                    outAttributes.inputType = PrivateImeFlags.inputType(outAttributes.inputType)
                    return ic
                }
            }
            next.startInputMethod(wrapped)
        },
        content = content,
    )
}
