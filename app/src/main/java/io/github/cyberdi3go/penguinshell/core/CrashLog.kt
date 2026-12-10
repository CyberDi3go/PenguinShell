/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * registro local de fallos para diagnosticar en el móvil sin adb (orden `crashlog`).
 *
 * - Solo en el almacenamiento privado de la app (`filesDir/crashlog.txt`), sin red ni permisos.
 * - Tamaño acotado ([MAX_BYTES]); al pasarse se quitan las entradas más antiguas.
 * - Sin datos personales: pila (clases y líneas), mensaje de la excepción solo si es corto y de
 * caracteres «técnicos», y contexto de la TUI (tamaños, entrar/salir/resize, último CSI). Nunca
 * el texto de la pantalla, órdenes, rutas ni la salida de los programas.
 * - Se apunta también una salida de proot/bash por señal (código ≥ 129 o negativo).
 */
object CrashLog {
    const val FILE = "crashlog.txt"
    const val MAX_BYTES = 32 * 1024
    private const val MAX_STACK_LINES = 40
    private const val MAX_EVENTS = 16
    private const val SEP = "=== "

    @Volatile private var dir: File? = null
    @Volatile var version: String = ""

 /** Contexto actual de la TUI (lo pone el controlador de la sesión). Debe ser barato y no lanzar. */
    @Volatile var tuiState: () -> String = { "" }

    private val events = ArrayDeque<String>()

 /** Últimos sucesos de la TUI (entrar, salir, volver a entrar, resize), sin contenido. */
    fun tuiEvent(e: String) {
        val line = "${clock()} ${e.take(80)}"
        synchronized(events) {
            events.addLast(line)
            while (events.size > MAX_EVENTS) events.removeFirst()
        }
    }

 /** Instala el manejador (idempotente) delante del que ya hubiera; nunca se traga el fallo. */
    fun install(filesDir: File, appVersion: String) {
        dir = filesDir
        version = appVersion
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        if (prev is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(prev))
    }

    private class Handler(val prev: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching { record(t.name, e) }
            prev?.uncaughtException(t, e)
        }
    }

 /** Apunta una excepción no capturada. */
    fun record(threadName: String, e: Throwable) {
        append(format("crash", threadName, e))
    }

 /** proot/bash terminó por una señal (o código anómalo). */
    fun linuxExit(code: Int, signalName: (Int) -> String) {
        if (code in 0..128) return
        val what = if (code > 128) "signal ${signalName(code - 128)} (exit $code)" else "exit $code"
        append(header("linux") + "proot/bash ended: $what\n" + tuiBlock())
    }

    fun read(): String? {
        val f = file() ?: return null
        return PrivateFile.read(f, MAX_BYTES + 4096L)?.toString(Charsets.UTF_8)?.takeIf { it.isNotBlank() }
    }

 /** La última entrada (la más reciente), o null. */
    fun last(): String? {
        val all = read() ?: return null
        val i = all.lastIndexOf("\n$SEP").let { if (it < 0) 0 else it + 1 }
        return all.substring(i).trimEnd()
    }

    fun clear(): Boolean = file()?.let { PrivateFile.delete(it) } ?: false

    private fun file(): File? = dir?.let { File(it, FILE) }

    @Synchronized private fun append(entry: String) {
        val f = file() ?: return
        val prev = PrivateFile.read(f, MAX_BYTES + 4096L)?.toString(Charsets.UTF_8).orEmpty()
        PrivateFile.writeAtomic(f, trimToLimit(prev, entry).toByteArray(Charsets.UTF_8))
    }

 /** Une [prev] y [entry]; si se pasa de [MAX_BYTES], quita entradas antiguas enteras. */
    internal fun trimToLimit(prev: String, entry: String): String {
        var all = (if (prev.isEmpty() || prev.endsWith("\n")) prev else prev + "\n") + entry
        while (all.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
            val next = all.indexOf("\n$SEP", 1)
            if (next < 0) { all = all.takeLast(MAX_BYTES / 2); break }
            all = all.substring(next + 1)
        }
        return all
    }

    internal fun format(kind: String, threadName: String, e: Throwable): String {
        val sb = StringBuilder(header(kind))
        sb.append("thread: ").append(safe(threadName, 40) ?: "?").append('\n')
        var cur: Throwable? = e
        var depth = 0
        var lines = 0
        while (cur != null && depth < 4) {
            sb.append(if (depth == 0) "" else "caused by: ").append(cur.javaClass.name)
            safeMessage(cur)?.let { sb.append(": ").append(it) }
            sb.append('\n')
            for (el in cur.stackTrace) {
                if (lines++ >= MAX_STACK_LINES) break
                sb.append("  at ").append(el.className).append('.').append(el.methodName)
                    .append('(').append(el.fileName ?: "?").append(':').append(el.lineNumber).append(")\n")
            }
            cur = cur.cause?.takeIf { it !== cur }
            depth++
        }
        sb.append(tuiBlock())
        return sb.toString()
    }

    private fun header(kind: String) = "$SEP$kind ${stamp()} v$version\n"

    private fun tuiBlock(): String {
        val sb = StringBuilder()
        runCatching { tuiState() }.getOrNull()?.takeIf { it.isNotBlank() }?.let { sb.append("tui: ").append(it.take(200)).append('\n') }
        val ev = synchronized(events) { events.toList() }
        if (ev.isNotEmpty()) { sb.append("tui events:\n"); ev.forEach { sb.append("  ").append(it).append('\n') } }
        return sb.toString()
    }

    private val SAFE = Regex("^[A-Za-z0-9 ,.:;=_()\\[\\]<>#+\\-]*$")

 /** Mensaje solo si es corto y de caracteres técnicos (índices, tamaños); si no, se omite. */
    internal fun safeMessage(e: Throwable): String? {
        val m = e.message ?: return null
        return safe(m, 160) ?: "<message omitted>"
    }

    private fun safe(s: String, max: Int): String? = s.take(max).takeIf { SAFE.matches(it) }

    private fun stamp(): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(Date())
    private fun clock(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT).format(Date())
}
