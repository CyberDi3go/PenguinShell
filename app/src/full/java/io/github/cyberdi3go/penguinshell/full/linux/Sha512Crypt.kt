/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import java.security.MessageDigest
import java.security.SecureRandom

/**
 * SHA-512 crypt (`$6$`, Ulrich Drepper, «Unix crypt using SHA-256 and SHA-512»), sin
 * herramientas del guest. La contraseña entra como bytes y los búferes intermedios se ponen a
 * cero; quien llama pone a cero la suya.
 */
object Sha512Crypt {
    private const val ITOA = "./0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    const val DEFAULT_ROUNDS = 5000

    fun newSalt(random: SecureRandom = SecureRandom()): String =
        String(CharArray(16) { ITOA[random.nextInt(64)] })

 /** Tope de rondas que [verify] acepta recalcular (un shadow raro no cuelga la app). */
    const val VERIFY_MAX_ROUNDS = 1_000_000

 /**
 * ¿[password] es la contraseña de [stored] (`$6$[rounds=N$]sal$hash`)? Recalcula con
 * la sal y las rondas leídas y compara en tiempo constante. false si [stored] no es SHA-512 crypt
 * válido. No toca [password].
 */
    fun verify(password: ByteArray, stored: String): Boolean {
        if (!stored.startsWith("\$6\$")) return false
        var rest = stored.substring(3)
        var rounds = DEFAULT_ROUNDS
        var explicit = false
        if (rest.startsWith("rounds=")) {
            val end = rest.indexOf('$')
            if (end < 0) return false
            rounds = rest.substring(7, end).toIntOrNull() ?: return false
            if (rounds !in 1000..VERIFY_MAX_ROUNDS) return false
            explicit = true
            rest = rest.substring(end + 1)
        }
        val d = rest.indexOf('$')
        if (d <= 0 || d > 16) return false
        val salt = rest.substring(0, d)
        if (salt.any { it !in ITOA }) return false
        val again = hash(password, salt, rounds, explicit)
        return MessageDigest.isEqual(again.toByteArray(Charsets.US_ASCII), stored.toByteArray(Charsets.US_ASCII))
    }

 /** [salt] sin `$6$`; si [rounds] ≠ 5000 se escribe `rounds=N$` como en glibc. */
    fun hash(password: ByteArray, salt: String, rounds: Int = DEFAULT_ROUNDS, explicitRounds: Boolean = rounds != DEFAULT_ROUNDS): String {
        val r = rounds.coerceIn(1000, 999_999_999)
        val s = salt.take(16).toByteArray(Charsets.US_ASCII)
        val p = password
        val md = MessageDigest.getInstance("SHA-512")
 // B
        md.update(p); md.update(s); md.update(p)
        val b = md.digest()
 // A
        md.update(p); md.update(s)
        var n = p.size
        while (n > 64) { md.update(b, 0, 64); n -= 64 }
        md.update(b, 0, n)
        n = p.size
        while (n > 0) { if (n and 1 != 0) md.update(b, 0, 64) else md.update(p); n = n ushr 1 }
        var a = md.digest()
 // DP
        for (i in p.indices) md.update(p)
        val dp = md.digest()
        val pBytes = ByteArray(p.size) { dp[it % 64] }
 // DS
        for (i in 0 until 16 + (a[0].toInt() and 0xff)) md.update(s)
        val ds = md.digest()
        val sBytes = ByteArray(s.size) { ds[it % 64] }
        for (i in 0 until r) {
            if (i and 1 != 0) md.update(pBytes) else md.update(a, 0, 64)
            if (i % 3 != 0) md.update(sBytes)
            if (i % 7 != 0) md.update(pBytes)
            if (i and 1 != 0) md.update(a, 0, 64) else md.update(pBytes)
            val next = md.digest(); a.fill(0); a = next
        }
        b.fill(0); dp.fill(0); pBytes.fill(0); ds.fill(0)
        val out = StringBuilder("\$6\$")
        if (explicitRounds) out.append("rounds=").append(r).append('$')
        out.append(String(s, Charsets.US_ASCII)).append('$')
        fun b64(b2: Int, b1: Int, b0: Int, len: Int) {
            var w = ((a[b2].toInt() and 0xff) shl 16) or ((a[b1].toInt() and 0xff) shl 8) or (a[b0].toInt() and 0xff)
            repeat(len) { out.append(ITOA[w and 0x3f]); w = w ushr 6 }
        }
        val order = intArrayOf(0, 21, 42, 22, 43, 1, 44, 2, 23, 3, 24, 45, 25, 46, 4, 47, 5, 26, 6, 27, 48, 28, 49, 7,
            50, 8, 29, 9, 30, 51, 31, 52, 10, 53, 11, 32, 12, 33, 54, 34, 55, 13, 56, 14, 35, 15, 36, 57, 37, 58, 16,
            59, 17, 38, 18, 39, 60, 40, 61, 19, 62, 20, 41)
        var i = 0
        while (i < 63) { b64(order[i], order[i + 1], order[i + 2], 4); i += 3 }
        var w = a[63].toInt() and 0xff
        repeat(2) { out.append(ITOA[w and 0x3f]); w = w ushr 6 }
        a.fill(0)
        return out.toString()
    }
}
