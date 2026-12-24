/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * punto de extensión de órdenes por flavor (PLAN-2.0 §7.1).
 * `main` no conoce los flavors: si el APK trae [EXTENSION_CLASS] (solo `full`), se carga por
 * reflexión y sus órdenes se añaden al registro. En `play` o sin flavor no hay nada que cargar.
 */
interface CommandExtension {
    fun commands(): List<Command>

 /** engancha el flavor (p. ej. Linux) al contexto de la app. Idempotente. */
    fun attach(appContext: android.content.Context) = Unit
}

object CommandExtensions {
    const val EXTENSION_CLASS = "org.nivoshell.penguinshell.flavor.FullExtension"

 /** Solo para tests: sustituye la carga por reflexión. */
    @Volatile
    internal var override: CommandExtension? = null

    private val loaded: CommandExtension? by lazy {
        runCatching {
            Class.forName(EXTENSION_CLASS).getDeclaredConstructor().newInstance() as CommandExtension
        }.getOrNull()
    }

 /**
 * lo llama la UI al arrancar y antes de cada orden Linux (red de seguridad, idempotente).
 * Devuelve el error (nunca lanza) para poder enseñarlo.
 */
    fun attach(appContext: android.content.Context): Throwable? =
        runCatching { (override ?: loaded)?.attach(appContext); null }.getOrElse { it }

    fun commands(): List<Command> =
        runCatching { (override ?: loaded)?.commands().orEmpty() }.getOrDefault(emptyList())
}

/** `linux` cuando el APK no trae Linux (play). */
class LinuxUnavailableCommand : Command {
    override val name = NAME
    override val summary = "Debian Linux (solo en la versión de GitHub)"
    override val manual = "linux - terminal de Debian Linux. No está disponible en esta versión."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.error("linux: no está disponible en esta versión")

    companion object {
        const val NAME = "linux"
    }
}
