/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.OutputLine
import org.nivoshell.penguinshell.core.RealLinux

/**
 * Las órdenes de Android, también dentro de Debian: `open maps`, `lsapps | grep correo` o
 * `battery` funcionan en cualquier pestaña, guion o tubería.
 *
 * El programa de Debian deja la petición en una carpeta privada del propio Debian y espera la
 * respuesta. No hay puertos ni sockets que otra app pueda alcanzar. Solo se atiende la lista cerrada
 * [RealLinux.BRIDGED]: nada de portapapeles, notas, notificaciones, llamadas ni ajustes de PenguinShell.
 */
object AndroidBridge {
    const val DIR = "var/lib/penguinshell"
    const val SCRIPT_NAME = "tl-android"
    private const val MAX_BYTES = 8_192
    private const val MAX_ARGS = 64
    /** Peticiones internas de los guiones: la app de nombre exacto y las direcciones del móvil. */
    private val INTERNAL = setOf("app", "red")

    private var watched: Any? = null
    private var observer: android.os.FileObserver? = null
    private val worker by lazy {
        ThreadPoolExecutor(1, 1, 30, TimeUnit.SECONDS, ArrayBlockingQueue(32), { r -> Thread(r, "android-bridge").apply { isDaemon = true } },
            ThreadPoolExecutor.DiscardPolicy()).apply { allowCoreThreadTimeOut(true) }
    }

    /** Prepara la carpeta de [rootfs] y empieza a escuchar. Idempotente. */
    @Synchronized
    fun watch(rootfs: File) {
        val dir = File(rootfs, DIR)
        // Tras reinstalar Debian la ruta es la misma, pero la carpeta es otra.
        fun key() = runCatching { Files.readAttributes(dir.toPath(), java.nio.file.attribute.BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS).fileKey() }.getOrNull()
        if (watched != null && watched == key()) return
        observer?.stopWatching()
        prepare(rootfs)
        observer = object : android.os.FileObserver(dir, MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                if (path != null) worker.execute { serve(dir, path) { a -> org.nivoshell.penguinshell.ui.AppDependencies.androidCommands?.invoke(a) } }
            }
        }.also { it.startWatching() }
        watched = key()
    }

    internal fun prepare(rootfs: File): File {
        val dir = Bootstrap.dir(rootfs, DIR)
        Bootstrap.privateDir(dir)
        // Restos de una sesión que se cerró a medias.
        dir.listFiles()?.forEach { runCatching { Files.deleteIfExists(it.toPath()) } }
        return dir
    }

    private val REQUEST = Regex("([0-9]{1,10}-[0-9]{1,12})\\.req")

    /** Atiende una petición. Nunca sigue enlaces ni escribe fuera de [dir]. */
    internal fun serve(dir: File, name: String, run: (List<String>) -> CommandResult?) {
        val id = REQUEST.matchEntire(name)?.groupValues?.get(1) ?: return
        val req = File(dir, name).toPath()
        val args = runCatching {
            if (!Files.isRegularFile(req, LinkOption.NOFOLLOW_LINKS) || Files.size(req) > MAX_BYTES) null
            else String(Files.readAllBytes(req), Charsets.UTF_8).removeSuffix("\u0000").split('\u0000')
        }.getOrNull()
        runCatching { Files.deleteIfExists(req) }
        val r = answer(args, run)
        fun text(kind: (OutputLine.Kind) -> Boolean) = r.lines.filter { kind(it.kind) }.joinToString("") { it.text + "\n" }
        put(dir, "$id.out", text { it != OutputLine.Kind.STDERR })
        put(dir, "$id.err", text { it == OutputLine.Kind.STDERR })
        put(dir, "$id.end", "${r.exitCode}\n")
    }

    internal fun answer(args: List<String>?, run: (List<String>) -> CommandResult?): CommandResult {
        val name = args?.firstOrNull()?.takeIf { it.isNotEmpty() } ?: return CommandResult.error("petición no válida", 2)
        if (args.size > MAX_ARGS || (name !in RealLinux.BRIDGED && name !in INTERNAL)) return CommandResult.error("$name: no se puede usar desde Debian", 126)
        if (name == "red" && args != listOf("red", "ip")) return CommandResult.error("red: no se puede usar desde Debian", 126)
        val r = runCatching { run(args) }.getOrElse { CommandResult.error("$name: no se ha podido hacer") }
            ?: return CommandResult.error("$name: abre antes la pantalla de Penguin Shell")
        // Lo que abre una pantalla del launcher solo tiene sentido escrito en él.
        if (r.action != CommandResult.Action.NONE) return CommandResult.error("$name: escríbelo así en la terminal principal")
        return r
    }

    private fun put(dir: File, name: String, text: String) = runCatching {
        val tmp = File(dir, ".$name").toPath()
        Files.deleteIfExists(tmp)
        Files.write(tmp, text.toByteArray(), java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)
        Files.move(tmp, File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    val SCRIPT: String = """#!/bin/bash
# PenguinShell: órdenes de Android dentro de Debian (open, lsapps, battery…). Se reescribe al arrancar Linux.
me=¤{0##*/}
if [ "¤me" = tl-android ]; then me=¤1; shift; fi
# Un fichero de Debian se abre con el escritorio, no con una app.
if [ "¤me" = open ] && [ ¤# -eq 1 ] && [ -e "¤1" ] && [ -n "¤DISPLAY" ] && [ -x /usr/bin/xdg-open ]; then exec /usr/bin/xdg-open "¤1"; fi
d=/$DIR
if ! [ -w "¤d" ]; then echo "¤me: solo funciona dentro de Penguin Shell" >&2; exit 1; fi
umask 077
id=¤¤-¤RANDOM¤RANDOM
trap 'rm -f -- "¤d/¤id.tmp" "¤d/¤id.req" "¤d/¤id.out" "¤d/¤id.err" "¤d/¤id.end"' EXIT
printf '%s\0' "¤me" "¤@" >"¤d/¤id.tmp" && mv -f -- "¤d/¤id.tmp" "¤d/¤id.req" || exit 1
exec {pause}<> <(:)
for ((i = 0; i < 400; i++)); do
  [ -e "¤d/¤id.end" ] && break
  read -rt 0.025 -u "¤pause"
done
if ! [ -e "¤d/¤id.end" ]; then echo "¤me: Android no contesta" >&2; exit 1; fi
cat -- "¤d/¤id.out"
cat -- "¤d/¤id.err" >&2
read -r code <"¤d/¤id.end"
exit "¤{code:-1}"
""".replace('¤', '$')
}
