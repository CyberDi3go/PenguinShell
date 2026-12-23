// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import java.util.concurrent.atomic.AtomicLong
import org.nivoshell.penguinshell.core.AppMatcher.App

/**
 * Comparte la enumeración de Android entre el arranque, la terminal y Móvil.
 * Solo se almacena el catálogo instalado. Las apps ocultas y el orden de uso
 * se aplican después de cada lectura para respetar los cambios del usuario.
 *
 * Las llamadas a [read] pueden consultar Android y pertenecen a un trabajador.
 * [invalidate] también se llama desde el hilo de la interfaz y nunca espera
 * a que termine una consulta de paquetes.
 */
internal class InstalledApps(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val load: () -> List<App>,
) {
    private class Snapshot(val generation: Long, val at: Long, val apps: List<App>)

    private val generation = AtomicLong()
    @Volatile private var cached: Snapshot? = null

    fun invalidate() {
        generation.incrementAndGet()
    }

    private fun current(): List<App>? {
        val snapshot = cached ?: return null
        if (snapshot.generation != generation.get()) return null
        val ttl = if (snapshot.apps.isEmpty()) 2_000L else 30_000L
        return snapshot.apps.takeIf { nowMs() - snapshot.at in 0L..ttl }
    }

    fun read(): List<App> = current() ?: refresh()

    @Synchronized
    private fun refresh(): List<App> {
        // Otra lectura puede haber acabado mientras esperábamos el bloqueo.
        current()?.let { return it }
        val ticket = generation.get()
        val at = nowMs()
        val loaded = load()
        // Conservar también las claves de búsqueda si no ha cambiado el catálogo.
        val apps = cached?.apps?.takeIf { it == loaded } ?: loaded
        // Si Android avisó de un cambio durante load(), la siguiente lectura
        // ignorará esta generación aunque su marca de tiempo sea reciente.
        cached = Snapshot(ticket, at, apps)
        return apps
    }
}
