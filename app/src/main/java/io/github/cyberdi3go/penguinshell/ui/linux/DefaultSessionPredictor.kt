/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import io.github.cyberdi3go.penguinshell.api.SessionPredictor

/**
 * respaldo de `main` para la predicción en la sesión Linux: solo el historial en
 * memoria de la sesión actual (lo más reciente primero, por prefijo). Lógica pura y sincronizada
 * (se graba en el hilo principal y se consulta fuera de él).
 * El motor completo (PATH del rootfs, historial persistente, subcomandos, rutas) es de LÓGICA.
 */
class DefaultSessionPredictor(private val maxEntries: Int = MAX_ENTRIES) : SessionPredictor {
    private val history = ArrayDeque<String>()

 /** Copia del historial, de más antiguo a más reciente. */
    val entries: List<String> @Synchronized get() = history.toList()

 /** Añade una línea enviada con Intro. Las vacías se ignoran; una repetida pasa a ser la más reciente. */
    @Synchronized
    fun record(line: String) {
 // mismas reglas que el historial del launcher; una línea con espacio inicial
 // no se guarda (se mira la cruda, antes de recortar).
        if (!io.github.cyberdi3go.penguinshell.core.HistoryRules.storable(line)) return
        val l = line.trimEnd()
        if (l.isBlank() || l.length > MAX_LINE || l.contains('\n')) return
        history.remove(l)
        history.addLast(l)
        while (history.size > maxEntries) history.removeFirst()
    }

    @Synchronized
    fun clear() = history.clear()

    @Synchronized
    override fun predict(line: String, cwd: String?): String? {
        if (line.isBlank()) return null
        for (i in history.indices.reversed()) {
            val h = history[i]
            if (h.length > line.length && h.startsWith(line)) return h.substring(line.length)
        }
        return null
    }

    companion object {
        const val MAX_ENTRIES = 500
        const val MAX_LINE = 4000
    }
}

/**
 * prueba los predictores en orden (primero el de LÓGICA, si existe; luego el
 * historial en memoria) y devuelve el primer sufijo válido. Nunca lanza: un predictor que falla
 * cuenta como «sin predicción». Con la línea vacía no predice.
 */
class CompositeSessionPredictor(vararg predictors: SessionPredictor?) : SessionPredictor {
    private val chain: List<SessionPredictor> = predictors.filterNotNull()

    override fun predict(line: String, cwd: String?): String? {
        if (line.isBlank()) return null
        for (p in chain) {
            val s = try {
                p.predict(line, cwd)
            } catch (_: Exception) {
                null
            }
            if (isValidSuffix(s)) return s
        }
        return null
    }

    companion object {
 /** Un sufijo se pinta solo si no está vacío, es de una línea y no trae controles. */
        fun isValidSuffix(s: String?): Boolean =
            !s.isNullOrEmpty() && s.length <= DefaultSessionPredictor.MAX_LINE && s.none { it.code < 0x20 || it.code == 0x7F }
    }
}
