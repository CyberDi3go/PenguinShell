/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.graphics.Typeface
import android.text.InputType
import android.util.TypedValue
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView

/** [SecretSource] sobre el `Editable` de un `EditText`: lee con `getChars` y vacía con `clear()`. */
class EditTextSecretSource(private val edit: EditText) : SecretSource {
    override val length: Int get() = edit.text?.length ?: 0
    override fun getChars(start: Int, end: Int, dest: CharArray, destOff: Int) {
        edit.text?.getChars(start, end, dest, destOff)
    }
    override fun clear() {
        edit.text?.clear()
    }
}

/**
 * campo de contraseña de la plataforma (`EditText`), no de Compose, para que
 * el texto no pase nunca a `String`. Teclado de contraseña sin sugerencias ni aprendizaje
 * (`IME_FLAG_NO_PERSONALIZED_LEARNING`), sin autofill, sin guardar estado, sin copiar ni pegar.
 * [onReady] da el [SecretSource] (para leerlo y vaciarlo); [onDone] = Intro / acción del teclado;
 * [onInterrupt] = Ctrl+C de un teclado físico (el campo ya se ha vaciado).
 */
@Composable
fun SecretField(
    textColor: Color,
    textSizeSp: Float,
    modifier: Modifier = Modifier,
    description: String = PASSWORD_DESCRIPTION,
    requestFocus: Boolean = false,
    focusTick: Int = 0,
    onReady: (SecretSource) -> Unit = {},
    onDone: (SecretSource) -> Unit = {},
    onInterrupt: () -> Unit = {},
    showToggle: Boolean = true,
) {
    val done by rememberUpdatedState(onDone)
    val interrupt by rememberUpdatedState(onInterrupt)
 // «show» para ver lo tecleado; apagado al empezar y se vuelve a ocultar al salir del campo.
    val visible = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
    AndroidView(
        modifier = Modifier.weight(1f),
        factory = { ctx ->
            EditText(ctx).apply {
 // una línea ANTES del tipo de entrada; setSingleLine() después cambiaba
 // la transformación de contraseña por la de una línea. Mismo tipo en sudo y en el asistente.
                isSingleLine = true
                maxLines = 1
                inputType = SecretFieldConfig.INPUT_TYPE
                imeOptions = SecretFieldConfig.IME_OPTIONS
                transformationMethod = android.text.method.PasswordTransformationMethod.getInstance()
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                isSaveEnabled = SecretFieldConfig.SAVE_STATE
                isSaveFromParentEnabled = SecretFieldConfig.SAVE_STATE
                isLongClickable = false
                setTextIsSelectable(false)
                typeface = Typeface.MONOSPACE
                background = null
                setPadding(0, 0, 0, 0)
                contentDescription = description
                val noMenu = object : ActionMode.Callback {
                    override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
                    override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
                    override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
                    override fun onDestroyActionMode(mode: ActionMode?) = Unit
                }
                customSelectionActionModeCallback = noMenu
                customInsertionActionModeCallback = noMenu
                setOnFocusChangeListener { _, has -> if (!has) visible.value = false }
                val source = EditTextSecretSource(this)
                setOnEditorActionListener { _, actionId, event ->
                    val enter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN
                    if (actionId == EditorInfo.IME_ACTION_DONE || enter) {
                        done(source)
                        true
                    } else {
                        false
                    }
                }
                setOnKeyListener { _, keyCode, event ->
                    if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                    when {
                        keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER -> { done(source); true }
                        event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_C -> { source.clear(); interrupt(); true }
                        else -> false
                    }
                }
                onReady(source)
                if (requestFocus) post { requestFocus() }
            }
        },
        update = { edit ->
            SecretFieldConfig.apply(edit, visible.value)
            edit.setTextColor(textColor.toArgb())
            edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
            if (edit.contentDescription != description) edit.contentDescription = description
 // un toque nuevo en el terminal (tick distinto) enfoca el campo y pide el teclado.
            val last = edit.getTag(io.github.cyberdi3go.penguinshell.R.id.secret_focus_tick) as? Int ?: 0
            if (focusTick != last) {
                edit.setTag(io.github.cyberdi3go.penguinshell.R.id.secret_focus_tick, focusTick)
                if (focusTick > 0) edit.post {
                    edit.requestFocus()
                    edit.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                        ?.showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                }
            }
        },
        onRelease = { edit -> SecretFieldConfig.onClose(EditTextSecretSource(edit)) },
    )
    if (showToggle) {
        val shown = visible.value
        androidx.compose.foundation.text.BasicText(
            if (shown) SecretFieldConfig.HIDE_LABEL else SecretFieldConfig.SHOW_LABEL,
            style = androidx.compose.ui.text.TextStyle(
                color = textColor.copy(alpha = 0.7f),
                fontFamily = io.github.cyberdi3go.penguinshell.ui.components.TermFont,
                fontSize = androidx.compose.ui.unit.TextUnit(textSizeSp * 0.8f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
            modifier = Modifier
 // No quita el foco al EditText (si lo quitara, se volvería a ocultar al momento).
                .focusProperties { canFocus = false }
                .heightIn(min = 48.dp)
                .clickable(
                    role = androidx.compose.ui.semantics.Role.Button,
                    onClickLabel = if (shown) "Hide password" else "Show password",
                ) { visible.value = !shown }
                .padding(horizontal = 8.dp),
        )
    }
    }
}

const val PASSWORD_DESCRIPTION = "Password input"

/**
 * tipo de entrada único de los campos de contraseña (sudo/su/read -s y asistente):
 * contraseña, sin mayúscula automática, sin autocorrección, sin sugerencias y sin aprendizaje.
 * Nada recorta ni cambia lo escrito: se entrega tal cual ([SecretInput]).
 */
object SecretFieldConfig {
 /** El texto no va nunca al estado guardado de la vista ni de Compose. */
    const val SAVE_STATE: Boolean = false

 /** Al cerrar el campo (sale de la composición) se vacía su texto. */
    fun onClose(src: SecretSource) = src.clear()

    const val INPUT_TYPE: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or
        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

 /** Visible («show»): contraseña visible, nunca texto normal; sigue sin sugerencias ni aprendizaje. */
    const val VISIBLE_INPUT_TYPE: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
        InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS

    const val SHOW_LABEL = "show"
    const val HIDE_LABEL = "hide"

    fun inputType(visible: Boolean): Int = if (visible) VISIBLE_INPUT_TYPE else INPUT_TYPE

 /** Aplica el estado oculto/visible sin tocar el texto ni mover el cursor. */
    fun apply(edit: EditText, visible: Boolean) {
        val want = inputType(visible)
        if (edit.inputType == want && edit.imeOptions == IME_OPTIONS) return
        val sel = edit.selectionEnd
        edit.inputType = want
        edit.imeOptions = IME_OPTIONS
        edit.transformationMethod = if (visible) {
            android.text.method.SingleLineTransformationMethod.getInstance()
        } else {
            android.text.method.PasswordTransformationMethod.getInstance()
        }
        edit.typeface = Typeface.MONOSPACE
        val len = edit.text?.length ?: 0
        if (sel in 0..len) edit.setSelection(sel)
    }
    const val IME_OPTIONS: Int = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
        EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
}
