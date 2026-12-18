/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.util.concurrent.ConcurrentHashMap

/**
 * `history clear` borra todo lo que la app guarda de lo que el usuario escribió.
 * Cada almacén registra aquí su borrado ([set], una clave por almacén: registrar otra vez la misma
 * clave sustituye, no acumula): historial del launcher, predictor de Linux, sesión guardada
 * (scrollback + cwd), cwd de Linux… [clearAll] los ejecuta todos; un fallo no impide los demás.
 */
object HistoryClear {
    private val hooks = ConcurrentHashMap<String, () -> Unit>()

    fun set(key: String, hook: () -> Unit) { hooks[key] = hook }
    fun remove(key: String) { hooks.remove(key) }

 /** Claves registradas (para los tests y para `history clear` informativo). */
    fun keys(): Set<String> = hooks.keys.toSet()

 /** Ejecuta todos los borrados. Devuelve las claves que fallaron (vacío = todo bien). */
    fun clearAll(): List<String> =
        hooks.entries.toList().mapNotNull { (k, h) -> if (runCatching { h() }.isSuccess) null else k }
}
