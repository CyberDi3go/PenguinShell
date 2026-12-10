/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenizerTest {
    @Test fun simple() {
        assertEquals(listOf("echo", "hola"), Tokenizer.tokenize("echo hola"))
    }

    @Test fun variosEspacios() {
        assertEquals(listOf("echo", "hola"), Tokenizer.tokenize("  echo    hola  "))
    }

    @Test fun comillasDobles() {
        assertEquals(listOf("echo", "hola mundo"), Tokenizer.tokenize("echo \"hola mundo\""))
    }

    @Test fun comillasSimples() {
        assertEquals(listOf("notify", "té listo"), Tokenizer.tokenize("notify 'té listo'"))
    }

    @Test fun comillasSinCerrar() {
        val r = Tokenizer.parse("echo \"hola")
        assertTrue(r.unclosedQuote)
        assertEquals(listOf("echo", "hola"), r.tokens)
    }

    @Test fun comillasCerradas() {
        assertFalse(Tokenizer.parse("echo \"hola\"").unclosedQuote)
    }

    @Test fun lineaVacia() {
        val r = Tokenizer.parse("   ")
        assertFalse(r.unclosedQuote)
        assertTrue(r.tokens.isEmpty())
        assertTrue(Tokenizer.tokenize("").isEmpty())
    }

    @Test fun escape() {
        assertEquals(listOf("a b"), Tokenizer.tokenize("a\\ b"))
    }
}
