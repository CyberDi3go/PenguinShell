/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler

/**
 * ninguna excepción de Linux tumba el proceso. Todo se enseña como clase + mensaje
 * (nunca contraseñas: las excepciones del alta no las llevan y aquí no se registra nada más).
 */
object LinuxErrors {
    fun describe(t: Throwable): String = t.javaClass.simpleName + (t.message?.let { ": " + it.take(300) } ?: "")

 /** Ejecuta [block]; si lanza (salvo cancelación), llama a [report] con el texto y devuelve null. */
    inline fun <T> guard(report: (String) -> Unit, block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        runCatching { report("linux: " + describe(t)) }
        null
    }

 /** Para `viewModelScope.launch(handler)`: lo que escape de la corrutina va al terminal. */
    fun handler(report: (String) -> Unit): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, t -> runCatching { report("linux: " + describe(t)) } }

 /** Aviso cuando runInShell no da sesión. [error] = excepción real si la hubo. */
    fun noSession(error: Throwable?, available: Boolean, installed: Boolean, setupError: String? = null): String = when {
        error != null -> "linux: " + describe(error)
        installed -> "Linux está ocupado. Espera a que termine la operación y prueba otra vez."
        available -> "Linux no está instalado. Escribe 'linux install debian'."
        setupError != null -> "linux: $setupError"
        else -> "Linux no está disponible en esta versión."
    }
}
