/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupValidatorTest {
    private fun bytes(s: String) = s.toByteArray(Charsets.UTF_8)

    private fun okJson(theme: String = "verde", extra: String = "") = """
        {"format":"penguinshell-backup","version":1,"settings":{"themeId":"$theme"$extra}}
    """.trimIndent()

    @Test fun copiaValida() {
        val r = BackupValidator.validate(bytes(okJson("electric"))) as BackupValidator.Result.Ok
        assertEquals("electric", r.themeId)
    }

    @Test fun demasiadoGrande() {
        val big = ByteArray(BackupValidator.MAX_BYTES + 1) { '{'.code.toByte() }
        val r = BackupValidator.validate(big) as BackupValidator.Result.Fail
        assertEquals("la copia es demasiado grande", r.message)
 // Justo en el límite de bytes, el contenido no es JSON válido; el tamaño sí pasa.
        assertTrue(BackupValidator.MAX_BYTES == 512 * 1024)
    }

    @Test fun justoEnElLimiteDeTamanoSeAcepta() {
        val raw = okJson().toByteArray()
        val padded = raw + ByteArray(BackupValidator.MAX_BYTES - raw.size) { ' '.code.toByte() }
        val r = BackupValidator.validate(padded) as BackupValidator.Result.Ok
        assertEquals("verde", r.themeId) // raw value from file
    }

    @Test fun formatoIncorrecto() {
        val r = BackupValidator.validate(bytes("""{"format":"otro","version":1}""")) as BackupValidator.Result.Fail
        assertEquals("no es una copia de PenguinShell", r.message)
    }

    @Test fun versionIncorrecta() {
        val r = BackupValidator.validate(bytes("""{"format":"penguinshell-backup","version":2}""")) as BackupValidator.Result.Fail
        assertEquals("versión de la copia no compatible", r.message)
    }

    @Test fun jsonCorrupto() {
        val r = BackupValidator.validate(bytes("{esto no es json")) as BackupValidator.Result.Fail
        assertEquals("la copia está dañada o no se puede leer", r.message)
    }

    @Test fun temaInvalidoSeIgnora() {
 // 1.3.0: «cyberpunk» ya es un tema real; se prueba con uno que no existe.
        val r = BackupValidator.validate(bytes(okJson("vaporwave"))) as BackupValidator.Result.Ok
        assertEquals("vaporwave", r.themeId)
        assertEquals("green-crt", BackupValidator.sanitizeTheme(r.themeId, "green-crt"))
        assertEquals("toxic", BackupValidator.sanitizeTheme("toxic", "green-crt"))
        assertEquals("toxic", BackupValidator.sanitizeTheme("volt-oled", "green-crt")) // 
    }
}
