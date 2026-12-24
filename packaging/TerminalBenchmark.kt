/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.linux

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

/**
 * Microprueba en OpenJDK de la ruta del pty. No requiere Android, Gradle ni la versión anterior.
 * Para comparar revisiones usa el mismo archivo de prueba y cambia el directorio de las fuentes.
 *
 * Ejecuta packaging/benchmarks.sh desde la raíz para compilar ambas rutas de la terminal.
 * La firma final se calcula fuera de la zona medida y cubre texto, atributos y cursor.
 *
 * Se mide el tiempo de CPU y la asignación del hilo actual. Son operaciones aisladas de JVM.
 * El rendimiento de Compose y el consumo de memoria del proceso requieren medir en el teléfono.
 */
object TerminalBenchmark {
    private val counters = ManagementFactory.getThreadMXBean() as ThreadMXBean

    // El resultado debe escapar para que el compilador no elimine la operación.
    @Volatile private var result: Any? = null

    @JvmStatic
    fun main(args: Array<String>) {
        check(counters.isCurrentThreadCpuTimeSupported && counters.isThreadAllocatedMemorySupported)
        counters.isThreadCpuTimeEnabled = true
        counters.isThreadAllocatedMemoryEnabled = true

        val colors = "\u001b[31mred\u001b[0m\r\n".repeat(256)
        val splitter = AltScreenSplitter()
        val filter = AnsiStripper(markers = true)
        val lines = SessionLineAssembler()
        val screen = VtScreen(120, 42)

        measure("256 líneas ANSI", 96) {
            val part = splitter.feed(colors).single() as AltScreenSplitter.Part.Normal
            lines.feed(filter.feed(part.text))
        }
        val longLine = "x".repeat(4_000)
        measure("4.000 caracteres en 80 columnas", 400) { lines.feed(longLine) }
        measure("256 líneas ANSI en VT", 128) { screen.feed(colors) }
        measure("Captura de 120 × 42 celdas", 1_024) { screen.snapshot() }

        val previous = LineChunk(List(5_000) { "line$it" }, "")
        val progress = LineChunk(emptyList(), "progress")
        measure("Actualizar progreso tras 5.000 líneas", 1_024) {
            OutputBurst.merge(previous, progress, 5_000)
        }
        // Un resultado observable por componente, independiente del reloj y de la JVM.
        val frame = screen.snapshot()
        var checksum = lines.feed(filter.feed(colors)).hashCode()
        checksum = 31 * checksum + OutputBurst.merge(previous, progress, 5_000).hashCode()
        checksum = 31 * checksum + frame.cursorRow
        checksum = 31 * checksum + frame.cursorCol
        for (row in 0 until frame.rows) {
            for (col in 0 until frame.cols) {
                checksum = 31 * checksum + frame.charAt(row, col).code
                checksum = 31 * checksum + frame.attrAt(row, col)
            }
        }
        println("Terminal checksum=$checksum")
    }

    private fun measure(name: String, iterations: Int, block: () -> Any) {
        repeat(4) { repeat(iterations) { result = block() } }
        val times = LongArray(9)
        val allocations = LongArray(9)
        for (i in times.indices) {
            val startBytes = counters.currentThreadAllocatedBytes
            val startTime = counters.currentThreadCpuTime
            repeat(iterations) { result = block() }
            times[i] = (counters.currentThreadCpuTime - startTime) / iterations
            allocations[i] = (counters.currentThreadAllocatedBytes - startBytes) / iterations
        }
        times.sort()
        allocations.sort()
        println("$name   ${times[times.size / 2]} ns CPU   ${allocations[allocations.size / 2]} bytes/op")
    }
}
