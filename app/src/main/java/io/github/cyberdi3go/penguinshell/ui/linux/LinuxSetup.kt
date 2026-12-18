/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

/** nombre de usuario de Linux a partir del ajuste del launcher. Lógica pura. */
object LinuxUserName {
    const val FALLBACK = UsernameRule.DEFAULT

 /** Minúsculas, solo `[a-z0-9_-]`, máx. 32; si no cumple [UsernameRule], `user`. */
    fun sanitize(launcherUser: String?): String {
        val s = (launcherUser ?: "").trim().lowercase()
            .filter { it in 'a'..'z' || it in '0'..'9' || it == '_' || it == '-' }
            .take(32)
        return if (UsernameRule.isValid(s)) s else FALLBACK
    }
}

/** validación del asistente de primer arranque. Lógica pura, sin copiar nada. */
object PasswordSetupRules {
    enum class Result { OK, EMPTY, MISMATCH, TOO_LONG, INVALID }

    const val MAX_LENGTH = 256

    fun validate(password: CharSequence, confirm: CharSequence): Result = when {
        password.isEmpty() || password.all { it.isWhitespace() } -> Result.EMPTY
        password.length > MAX_LENGTH -> Result.TOO_LONG
 // la misma regla que el alta y `linux passwd` (core.PasswordRules): control, C1, sustitutos sueltos.
        else -> when (coreProblem(password)) {
            io.github.cyberdi3go.penguinshell.core.PasswordRules.Problem.CONTROL -> Result.EMPTY
            io.github.cyberdi3go.penguinshell.core.PasswordRules.Problem.INVALID_TEXT -> Result.INVALID
            io.github.cyberdi3go.penguinshell.core.PasswordRules.Problem.EMPTY -> Result.EMPTY
            io.github.cyberdi3go.penguinshell.core.PasswordRules.Problem.TOO_LONG -> Result.TOO_LONG
            null -> if (!sameChars(password, confirm)) Result.MISMATCH else Result.OK
        }
    }

    private fun coreProblem(pw: CharSequence): io.github.cyberdi3go.penguinshell.core.PasswordRules.Problem? {
        val c = toChars(pw)
        return try { io.github.cyberdi3go.penguinshell.core.PasswordRules.problem(c) } finally { wipe(c) }
    }

 /** Mensaje visible (inglés). Nunca incluye la contraseña. */
    fun message(r: Result): String? = when (r) {
        Result.OK -> null
        Result.EMPTY -> "Enter a password (no line breaks or control characters)."
        Result.MISMATCH -> "Passwords do not match."
        Result.TOO_LONG -> "Password is too long (max $MAX_LENGTH)."
        Result.INVALID -> "Password contains an invalid character."
    }

 /** Comparación en tiempo constante respecto al contenido (sin crear Strings). */
    fun sameChars(a: CharSequence, b: CharSequence): Boolean {
        var diff = a.length xor b.length
        val n = maxOf(a.length, b.length)
        for (i in 0 until n) {
            val x = if (i < a.length) a[i].code else 0
            val y = if (i < b.length) b[i].code else 0
            diff = diff or (x xor y)
        }
        return diff == 0
    }

 /** Copia a un CharArray nuevo (lo que se entrega a LÓGICA); quien llama lo borra con [wipe]. */
    fun toChars(s: CharSequence): CharArray = CharArray(s.length) { s[it] }

    fun wipe(chars: CharArray) = chars.fill('\u0000')
}
