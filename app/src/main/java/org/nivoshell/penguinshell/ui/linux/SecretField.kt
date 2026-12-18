/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.DisposableEffect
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
    next: Boolean = false,
    enabled: Boolean = true,
) {
    val done by rememberUpdatedState(onDone)
    val interrupt by rememberUpdatedState(onInterrupt)
 // El estado visible nunca se guarda. También se oculta al cambiar de aplicación.
    val visible = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) visible.value = false
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val options = if (next) {
        (SecretFieldConfig.IME_OPTIONS and EditorInfo.IME_MASK_ACTION.inv()) or EditorInfo.IME_ACTION_NEXT
    } else SecretFieldConfig.IME_OPTIONS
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
                    imeOptions = options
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
                        if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT || enter) {
                            visible.value = false
                            done(source)
                            true
                        } else {
                            false
                        }
                    }
                    setOnKeyListener { _, keyCode, event ->
                        if (event.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                        when {
                            keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                if (event.repeatCount == 0) {
                                    visible.value = false
                                    done(source)
                                }
                                true
                            }
                            event.isCtrlPressed && keyCode == KeyEvent.KEYCODE_C -> {
                                visible.value = false
                                source.clear()
                                interrupt()
                                true
                            }
                            else -> false
                        }
                    }
                    onReady(source)
                    if (requestFocus) post { if (isAttachedToWindow && isEnabled) requestFocus() }
                }
            },
            update = { edit ->
                if (edit.isEnabled != enabled) edit.isEnabled = enabled
                SecretFieldConfig.apply(edit, enabled && visible.value, options)
                edit.setTextColor(textColor.toArgb())
                edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
                if (edit.contentDescription != description) edit.contentDescription = description
     // un toque nuevo en el terminal (tick distinto) enfoca el campo y pide el teclado.
                val last = edit.getTag(org.nivoshell.penguinshell.R.id.secret_focus_tick) as? Int ?: 0
                if (focusTick != last) {
                    edit.setTag(org.nivoshell.penguinshell.R.id.secret_focus_tick, focusTick)
                    if (enabled && focusTick > 0) edit.post {
                        if (!edit.isAttachedToWindow || !edit.isEnabled) return@post
                        edit.requestFocus()
                        edit.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                            ?.showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                    }
                }
            },
            onRelease = { edit -> SecretFieldConfig.onClose(EditTextSecretSource(edit)) },
        )
        if (showToggle) {
            val shown = enabled && visible.value
            Box(
                modifier = Modifier
                    .focusProperties { canFocus = false }
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = enabled, role = androidx.compose.ui.semantics.Role.Button) {
                        visible.value = !shown
                    }
                    .semantics { contentDescription = if (shown) "Ocultar contraseña" else "Mostrar contraseña" }
                    .padding(horizontal = 4.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                androidx.compose.foundation.text.BasicText(
                    if (shown) "Ocultar" else "Ver",
                    style = androidx.compose.ui.text.TextStyle(
                        color = textColor.copy(alpha = .85f),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        fontSize = androidx.compose.ui.unit.TextUnit(textSizeSp * .82f, androidx.compose.ui.unit.TextUnitType.Sp),
                    ),
                )
            }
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
    fun apply(edit: EditText, visible: Boolean) = apply(edit, visible, IME_OPTIONS)

    internal fun apply(edit: EditText, visible: Boolean, options: Int) {
        val want = inputType(visible)
        if (edit.inputType == want && edit.imeOptions == options) return
        val sel = edit.selectionEnd
        edit.inputType = want
        edit.imeOptions = options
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
