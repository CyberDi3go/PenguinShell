// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.core

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

/**
 * Coste por pulsación con un catálogo ya cargado. Usa solo nombres sintéticos.
 * El catálogo y las consultas se preparan antes de cronometrar el hilo de trabajo.
 */
object SearchBenchmark {
    private val meter = ManagementFactory.getThreadMXBean() as ThreadMXBean
    private val queries = listOf("c", "ca", "cama", "camara", "cmara", "go", "go ma", "mapas",
        "fotos", "fots", "calen", "reloj", "músi", "correo", "mail", "org.demo.2")

    @Volatile private var sink: Any? = null

    @JvmStatic
    fun main(args: Array<String>) {
        check(meter.isCurrentThreadCpuTimeSupported && meter.isThreadAllocatedMemorySupported)
        meter.isThreadCpuTimeEnabled = true
        meter.isThreadAllocatedMemoryEnabled = true
        val names = listOf("Cámara", "Google Maps", "Fotos", "Calendario", "Reloj", "Música",
            "Correo", "Navegador", "Ajustes", "Contactos", "Archivos", "Conversaciones")
        val apps = List(300) { i ->
            AppMatcher.App(names[i % names.size] + " " + i / names.size, "org.demo.$i")
        }
        measure("Ordenar coincidencias") { AppMatcher.rank(it, apps) }
        measure("Resolver nombre") { AppMatcher.resolve(it, apps) }
        measure("Completar prefijo") { AppGhost.predict(it, apps, emptyMap(), { false }) }
    }

    private fun measure(name: String, query: (String) -> Any?) {
        val cpu = LongArray(9)
        val allocated = LongArray(9)
        val perRun = 4 * queries.size
        for (run in -5 until cpu.size) {
            val start = meter.currentThreadCpuTime
            val bytes = meter.currentThreadAllocatedBytes
            repeat(4) { for (input in queries) sink = query(input) }
            if (run >= 0) {
                cpu[run] = (meter.currentThreadCpuTime - start) / perRun
                allocated[run] = (meter.currentThreadAllocatedBytes - bytes) / perRun
            }
        }
        cpu.sort()
        allocated.sort()
        val signature = queries.map { query(it).toString() }.hashCode()
        println("$name   ${cpu[4]} ns CPU   ${allocated[4]} bytes/op   resultados=$signature")
    }
}
