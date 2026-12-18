/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.app.Activity
import android.text.InputType
import io.github.cyberdi3go.penguinshell.api.DeviceLockResult
import io.github.cyberdi3go.penguinshell.api.PasswdFlow
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class R7PasswdUiTest {
    private class Src(text: String) : SecretSource {
        private val buf = StringBuilder(text)
        override val length get() = buf.length
        override fun getChars(start: Int, end: Int, dest: CharArray, destOff: Int) = buf.getChars(start, end, dest, destOff)
        override fun clear() { buf.setLength(0) }
    }

    @Test fun visibleStateIsVisiblePasswordStillWithoutSuggestionsOrLearning() {
        val v = SecretFieldConfig.inputType(true)
        assertEquals(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, v and InputType.TYPE_MASK_VARIATION)
        assertEquals(InputType.TYPE_CLASS_TEXT, v and InputType.TYPE_MASK_CLASS)
        assertTrue(v and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        val forbidden = InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or InputType.TYPE_TEXT_FLAG_AUTO_COMPLETE
        assertEquals(0, v and forbidden)
        assertEquals(SecretFieldConfig.INPUT_TYPE, SecretFieldConfig.inputType(false))
 // Las dos variantes solo difieren en la variación (el aprendizaje va en imeOptions, que no cambia).
        assertEquals(v and InputType.TYPE_MASK_VARIATION.inv(), SecretFieldConfig.INPUT_TYPE and InputType.TYPE_MASK_VARIATION.inv())
    }

    @Test fun deviceLockDecisions() {
        assertEquals(DeviceLockResult.NO_SECURE_LOCK, PasswdUi.lockDecision(deviceSecure = false, intentAvailable = false))
        assertEquals(DeviceLockResult.NO_SECURE_LOCK, PasswdUi.lockDecision(deviceSecure = true, intentAvailable = false))
        assertNull(PasswdUi.lockDecision(deviceSecure = true, intentAvailable = true))
        assertEquals(DeviceLockResult.CONFIRMED, PasswdUi.lockResult(Activity.RESULT_OK))
        assertEquals(DeviceLockResult.CANCELLED, PasswdUi.lockResult(Activity.RESULT_CANCELED))
    }

    @Test fun onlyFormAndRunningHaveDialogs() {
        assertTrue(PasswdUi.showsForm(PasswdFlow.AskNewPassword))
        assertTrue(PasswdUi.showsRunning(PasswdFlow.Running))
        for (s in listOf(PasswdFlow.Idle, PasswdFlow.ConfirmDeviceLock, PasswdFlow.Done, PasswdFlow.Failed("x"))) {
            assertFalse(PasswdUi.showsForm(s) || PasswdUi.showsRunning(s))
        }
    }

    @Test fun submitPassesExactCharsAndClearsFields() {
        val a = Src(" Ñandú é \uD83D\uDE00 ")
        val b = Src(" Ñandú é \uD83D\uDE00 ")
        var got: Pair<String, String>? = null
        assertNull(PasswdUi.submit(a, b) { p, c -> got = String(p) to String(c); null })
        assertEquals(" Ñandú é \uD83D\uDE00 " to " Ñandú é \uD83D\uDE00 ", got)
        assertEquals(0, a.length + b.length)
    }

    @Test fun submitReturnsLogicReasonAndNeverSendsTooLong() {
        assertEquals("Passwords do not match.", PasswdUi.submit(Src("a"), Src("b")) { _, _ -> "Passwords do not match." })
        var called = false
        val r = PasswdUi.submit(Src("x".repeat(257)), Src("x")) { _, _ -> called = true; null }
        assertFalse(called)
        assertTrue(r!!.contains("too long"))
    }

    @Test fun wizardUsesCoreRule() {
        assertEquals(PasswordSetupRules.Result.EMPTY, PasswordSetupRules.validate("a\u0085b", "a\u0085b"))
        assertEquals(PasswordSetupRules.Result.INVALID, PasswordSetupRules.validate("a\uD83Db", "a\uD83Db"))
        assertEquals(PasswordSetupRules.Result.OK, PasswordSetupRules.validate("a\uD83D\uDE00", "a\uD83D\uDE00"))
        assertArrayEquals(" A".toByteArray(), SecretInput.utf8(" A".toCharArray(), newline = false))
    }

    @Test fun confirmedOnlyWithRealResultOk() {
 // Solo RESULT_OK (-1) confirma; atrás (RESULT_CANCELED), códigos propios o raros: CANCELLED.
        for (code in listOf(Activity.RESULT_CANCELED, Activity.RESULT_FIRST_USER, 2, -2, Int.MIN_VALUE, Int.MAX_VALUE)) {
            assertEquals(DeviceLockResult.CANCELLED, PasswdUi.lockResult(code))
        }
        assertEquals(DeviceLockResult.CONFIRMED, PasswdUi.lockResult(-1))
        val src = file("PasswdDialog.kt")
 // El único sitio que responde CONFIRMED es lockResult; el resto solo NO_SECURE_LOCK o CANCELLED.
        assertEquals(1, Regex("DeviceLockResult\\.CONFIRMED").findAll(src).count())
        assertTrue(src.contains("provider.onDeviceLockResult(PasswdUi.lockResult(r.resultCode))"))
    }

    @Test fun secretTextClearedOnCloseAndNeverSaved() {
        assertFalse(SecretFieldConfig.SAVE_STATE)
        val a = Src("secreto"); val b = Src("secreto")
        SecretFieldConfig.onClose(a)
        assertEquals(0, a.length)
        var cancelled = false
        PasswdUi.cancel(a, b) { cancelled = true }
        assertTrue(cancelled)
        assertEquals(0, b.length)
        val field = file("SecretField.kt")
        assertTrue(field.contains("isSaveEnabled = SecretFieldConfig.SAVE_STATE"))
        assertTrue(field.contains("isSaveFromParentEnabled = SecretFieldConfig.SAVE_STATE"))
        assertTrue(field.contains("onRelease = { edit -> SecretFieldConfig.onClose(EditTextSecretSource(edit)) }"))
        assertFalse(field.contains("import androidx.compose.runtime.saveable"))
 // En el diálogo solo se guarda el booleano del bloqueo, nunca texto ni fuentes.
        val saved = Regex("(\\w+) by rememberSaveable").findAll(file("PasswdDialog.kt")).map { it.groupValues[1] }.toList()
        assertEquals(listOf("lockLaunched"), saved)
    }

    private fun file(name: String): String {
        val rel = "java/io/github/cyberdi3go/penguinshell/ui/linux/$name"
        return listOf(File("src/main/$rel"), File("app/src/main/$rel")).first { it.exists() }.readText()
    }
}
