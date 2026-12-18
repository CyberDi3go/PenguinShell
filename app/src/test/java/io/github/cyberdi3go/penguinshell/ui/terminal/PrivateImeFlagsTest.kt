/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** la línea y la búsqueda no dejan que el teclado aprenda ni sugiera. */
class PrivateImeFlagsTest {

    @Test fun addsNoPersonalizedLearning() {
        val o = PrivateImeFlags.imeOptions(EditorInfo.IME_ACTION_SEND)
        assertTrue(o and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
        assertEquals(EditorInfo.IME_ACTION_SEND, o and EditorInfo.IME_MASK_ACTION)
    }

    @Test fun textGetsNoSuggestionsAndNoAutocorrect() {
        val t = PrivateImeFlags.inputType(
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
        )
        assertTrue(t and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        assertEquals(0, t and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        assertEquals(0, t and InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE)
        assertTrue(t and InputType.TYPE_TEXT_FLAG_MULTI_LINE != 0)
    }

    @Test fun nonTextClassesAreUntouched() {
        assertEquals(InputType.TYPE_CLASS_NUMBER, PrivateImeFlags.inputType(InputType.TYPE_CLASS_NUMBER))
    }
}
