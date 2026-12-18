/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** mismo tipo de entrada en los dos campos y bytes intactos de punta a punta. */
class R7SecretBytesTest {
    private class Src(text: String) : SecretSource {
        private val buf = StringBuilder(text)
        override val length get() = buf.length
        override fun getChars(start: Int, end: Int, dest: CharArray, destOff: Int) = buf.getChars(start, end, dest, destOff)
        override fun clear() { buf.setLength(0) }
    }

 // Espacios delante y detrás, minúscula inicial, mayúsculas, no ASCII y símbolos.
    private val samples = listOf(" abc ", "abc ", "aBc1!", "ñandú €uro", "x".repeat(256))

    @Test fun inputTypeIsPasswordWithoutCapsCorrectionOrSuggestions() {
        val t = SecretFieldConfig.INPUT_TYPE
        assertEquals(InputType.TYPE_CLASS_TEXT, t and InputType.TYPE_MASK_CLASS)
        assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD, t and InputType.TYPE_MASK_VARIATION)
        assertTrue(t and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        val forbidden = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or
            InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        assertEquals(0, t and forbidden)
        assertTrue(SecretFieldConfig.IME_OPTIONS and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
    }

    @Test fun wizardPathKeepsExactBytes() {
        for (s in samples) {
            val pw = SecretInput.read(Src(s))
            val again = SecretInput.read(Src(s))
            assertEquals(PasswordSetupRules.Result.OK, PasswordSetupRules.validate(java.nio.CharBuffer.wrap(pw), java.nio.CharBuffer.wrap(again)))
            assertArrayEquals(s.toByteArray(Charsets.UTF_8), SecretInput.utf8(pw, newline = false))
        }
    }

    @Test fun sudoPathSendsExactBytesPlusNewline() {
        for (s in samples) {
            var sent: ByteArray? = null
            val src = Src(s)
            assertTrue(SecretInput.submit(src) { chars -> sent = SecretInput.utf8(chars, newline = true).copyOf(); true })
            assertArrayEquals((s + "\n").toByteArray(Charsets.UTF_8), sent)
            assertEquals(0, src.length)
        }
    }

    @Test fun mismatchByOneSpaceOrCaseIsRejected() {
        assertEquals(PasswordSetupRules.Result.MISMATCH, PasswordSetupRules.validate("abc", "abc "))
        assertEquals(PasswordSetupRules.Result.MISMATCH, PasswordSetupRules.validate("abc", "Abc"))
    }

    @Test fun tooLongIsNeverTruncatedOrSent() {
        val src = Src("x".repeat(SecretInput.MAX_CHARS + 1))
        assertTrue(SecretInput.tooLong(src))
        var called = false
        assertFalse(SecretInput.submit(src) { called = true; true })
        assertFalse(called)
        assertEquals(0, src.length)
    }

    @Test fun controlCharactersAreRejectedInWizardAndNeverSent() {
        for (bad in listOf("a\nb", "a\rb", "a\u0000b", "a\tb", "a\u001Bb", "a\u007Fb")) {
            assertEquals(PasswordSetupRules.Result.EMPTY, PasswordSetupRules.validate(bad, bad))
            val src = Src(bad)
            assertTrue(SecretInput.hasControl(src))
            var called = false
            assertFalse(SecretInput.submit(src) { called = true; true })
            assertFalse(called)
            assertEquals(0, src.length)
        }
    }
}
