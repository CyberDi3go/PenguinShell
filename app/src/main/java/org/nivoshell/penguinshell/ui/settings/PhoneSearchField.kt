// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Color as AndroidColor
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/** The editor owns its composing region, selection and IME. Compose only observes edits. */
@Composable
internal fun PhoneSearchField(
    accent: Color, hasText: Boolean, onEdit: (String) -> Unit, onSubmit: (String) -> Unit,
    onMove: (String, Boolean) -> Unit, onClose: () -> Unit
) {
    val edited by rememberUpdatedState(onEdit)
    val submit by rememberUpdatedState(onSubmit)
    val move by rememberUpdatedState(onMove)
    val close by rememberUpdatedState(onClose)
    var editor by remember { mutableStateOf<EditText?>(null) }
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().background(accent.copy(alpha = .09f), shape)
            .border(1.dp, accent.copy(alpha = .46f), shape).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AndroidView(
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            factory = { context ->
                object : EditText(context) {
                    private var initialFocus = true
                    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                        super.onWindowFocusChanged(hasWindowFocus)
                        if (hasWindowFocus && initialFocus) {
                            initialFocus = false
                            post {
                                if (isAttachedToWindow && this.hasWindowFocus() && requestFocus()) {
                                    context.getSystemService(InputMethodManager::class.java)
                                        ?.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                                }
                            }
                        }
                    }
                }.apply {
                    hint = "Buscar apps y programas"
                    filters = arrayOf(android.text.InputFilter.LengthFilter(96))
                    setSingleLine(true)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                        EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
                    isSaveEnabled = false
                    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
                    }
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    setTextColor(AndroidColor.WHITE)
                    setHintTextColor(0xffbac9da.toInt())
                    textSize = 16f
                    setPadding(0, 0, 0, 0)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) { edited(s?.toString().orEmpty()) }
                    })
                    setOnKeyListener { _, key, event ->
                        val down = event.action == KeyEvent.ACTION_DOWN
                        when (key) {
                            KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                                if (down && event.repeatCount == 0) submit(text.toString())
                            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP ->
                                if (down) move(text.toString(), key == KeyEvent.KEYCODE_DPAD_DOWN)
                            KeyEvent.KEYCODE_ESCAPE -> if (event.action == KeyEvent.ACTION_UP) close()
                            else -> return@setOnKeyListener false
                        }
                        true
                    }
                    setOnEditorActionListener { _, action, event ->
                        val accepted = action == EditorInfo.IME_ACTION_SEARCH || action == EditorInfo.IME_ACTION_GO ||
                            action == EditorInfo.IME_ACTION_DONE || action == EditorInfo.IME_NULL
                        if (accepted && (event == null || (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0))) {
                            submit(text.toString())
                        }
                        accepted
                    }
                    editor = this
                }
            },
            update = { it.textCursorDrawable?.mutate()?.setTint(accent.toArgb()) }
        )
        if (hasText) ClearSearchButton(accent) {
            editor?.apply {
                text.clear()
                requestFocus()
            }
        }
    }
}

@Composable
internal fun ClearSearchButton(accent: Color, clear: () -> Unit) {
    Canvas(
        Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = "Borrar búsqueda" }
            .clickable(role = Role.Button, onClick = clear)
            .padding(17.dp)
    ) {
        val stroke = 2.dp.toPx()
        drawLine(accent, Offset.Zero, Offset(size.width, size.height), stroke, StrokeCap.Round)
        drawLine(accent, Offset(size.width, 0f), Offset(0f, size.height), stroke, StrokeCap.Round)
    }
}
