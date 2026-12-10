/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.content.Context
import android.text.InputType
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * la parte pura de la entrada cruda (sin vistas, comprobable en JVM). Lo que el teclado
 * confirma (commitText), borra (deleteSurroundingText / DEL) o teclea (KeyEvent) sale como bytes
 * hacia [onInput]. Es lo que hace Termux: no depende de comparar el contenido de un campo.
 */
/**
 * [restartInput] (y el [RawInputEngine.reset] que conlleva) solo en el primer
 * intento de mostrar el teclado, o en un reintento si aún no ha habido entrada. Si el usuario ya
 * ha tecleado, un reinicio perdería lo escrito.
 */
object KeyboardShowPolicy {
    fun restartInput(attempt: Int, receivedInput: Boolean): Boolean = !receivedInput
}

class RawInputEngine(
    private val onInput: (String) -> Unit,
    private val appCursor: () -> Boolean = { false },
) {
    private var composing = ""
    var received = false
        private set

    fun reset() { composing = ""; received = false }
    fun commitText(t: String) { send(RawKeys.composeDiff(composing, t)); composing = "" }
    fun setComposingText(t: String) { send(RawKeys.composeDiff(composing, t)); composing = t }
    fun finishComposingText() { composing = "" }
    fun deleteSurrounding(before: Int) { composing = ""; send(RawKeys.DEL.repeat(before.coerceIn(0, 64))) }
    fun enter() = send(RawKeys.ENTER)

 /** true si la tecla se tradujo a bytes (y por tanto se consume). */
    fun key(keyCode: Int, unicode: Int, ctrl: Boolean, alt: Boolean, shift: Boolean): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return false
        val seq = RawKeys.key(keyCode, unicode and KeyCharacterMap.COMBINING_ACCENT_MASK, ctrl, alt, shift, appCursor())
            ?: return false
        send(seq)
        return true
    }

    private fun send(s: String) { if (s.isNotEmpty()) { received = true; onInput(s) } }

    companion object {
 /** Editor de texto «crudo»: sin sugerencias ni autocorrección (como Termux). Nunca TYPE_NULL. */
        const val INPUT_TYPE = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        const val IME_OPTIONS = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_ACTION_NONE
    }
}

/**
 * vista de entrada CRUDA para la pantalla completa. Sin texto ni composición propios.
 * al engancharse a la ventana toma el foco y pide el
 * teclado ella sola (con reintentos, `restartInput` y el controlador de insets), y si algo le
 * quita el foco mientras sigue en pantalla lo recupera. Así no depende de efectos de Compose.
 */
class RawInputView(context: Context) : View(context) {
    var onInput: (String) -> Unit = {}
        set(v) { field = v }
    var appCursor: () -> Boolean = { false }
    private val engine = RawInputEngine({ onInput(it) }, { appCursor() })
    private var refocusTries = 0

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO
    }

    override fun onCheckIsTextEditor(): Boolean = true

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = RawInputEngine.INPUT_TYPE
        outAttrs.imeOptions = RawInputEngine.IME_OPTIONS
        engine.reset()
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                engine.commitText(text?.toString().orEmpty()); return true
            }
            override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean {
                engine.setComposingText(text?.toString().orEmpty()); return true
            }
            override fun finishComposingText(): Boolean { engine.finishComposingText(); return true }
            override fun setComposingRegion(start: Int, end: Int): Boolean = true
            override fun setSelection(start: Int, end: Int): Boolean = true
            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                engine.deleteSurrounding(beforeLength); return true
            }
            override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean =
                deleteSurroundingText(beforeLength, afterLength)
            override fun performEditorAction(editorAction: Int): Boolean { engine.enter(); return true }
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) handle(event)
                return true
            }
            override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence = ""
            override fun getTextAfterCursor(n: Int, flags: Int): CharSequence = ""
            override fun getSelectedText(flags: Int): CharSequence? = null
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = handle(event) || super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        keyCode != KeyEvent.KEYCODE_BACK && RawKeys.key(keyCode, 0, event.isCtrlPressed) != null || super.onKeyUp(keyCode, event)

    private fun handle(event: KeyEvent): Boolean =
        engine.key(event.keyCode, event.unicodeChar, event.isCtrlPressed, event.isAltPressed, event.isShiftPressed)

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refocusTries = 0
 // Entrar en pantalla completa = teclado ya, sin esperar a ningún efecto de Compose.
        post { showKeyboard() }
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && isAttachedToWindow) post { showKeyboard() }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (!gainFocus && isAttachedToWindow && refocusTries < MAX_REFOCUS) {
            refocusTries++
            postDelayed({ if (isAttachedToWindow && !isFocused) showKeyboard() }, 100)
        }
    }

 /** Enfoca la vista y pide el teclado, con reintentos (el IME aún puede no tener sesión). */
    fun showKeyboard() {
        if (!isAttachedToWindow) return
        requestFocus()
        requestShow(attempt = 0)
        for ((i, d) in RETRY_MS.withIndex()) postDelayed({
            if (isAttachedToWindow) { if (!isFocused) requestFocus(); requestShow(attempt = i + 1) }
        }, d)
    }

    private fun requestShow(attempt: Int) {
        val imm = context.getSystemService(InputMethodManager::class.java) ?: return
        if (!isFocused) return
 // Reiniciar la sesión solo si aún no ha habido entrada: un reinicio llama a onCreateInputConnection
 // y [RawInputEngine.reset], y perdería lo que el usuario ya haya tecleado.
        if (KeyboardShowPolicy.restartInput(attempt, engine.received)) {
            runCatching { imm.restartInput(this) }
        }
 // Flag 0 = petición explícita (SHOW_IMPLICIT se ignora en varios casos).
        runCatching { imm.showSoftInput(this, 0) }
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            runCatching { windowInsetsController?.show(android.view.WindowInsets.Type.ime()) }
        }
    }

    companion object {
        private val RETRY_MS = longArrayOf(120, 400, 900)
        private const val MAX_REFOCUS = 5
    }
}

/** Referencia a la vista cruda para abrir el teclado desde fuera (toque a la izquierda). */
class RawInputHandle {
 /** si se pide el teclado antes de que exista la vista, se abre en cuanto se enganche. */
    var pendingShow = false
    var view: RawInputView? = null
        set(v) {
            field = v
            if (v != null && pendingShow) { pendingShow = false; v.post { v.showKeyboard() } }
        }
    fun show() {
        val v = view
        if (v == null) pendingShow = true else v.showKeyboard()
    }
}

/** La vista cruda, de 1 dp, en el sitio de la línea de órdenes mientras dura la pantalla completa. */
@Composable
fun RawTerminalInput(
    handle: RawInputHandle,
    onInput: (String) -> Unit,
    appCursor: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier.fillMaxWidth().height(1.dp),
        factory = { ctx -> RawInputView(ctx).also { handle.view = it } },
        update = { v ->
            handle.view = v
            v.onInput = onInput
            v.appCursor = appCursor
        },
        onRelease = { v -> if (handle.view === v) handle.view = null },
    )
}
