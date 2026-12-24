/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Android no deja que las apps lean `/proc/stat`, `/proc/uptime`, `/proc/loadavg` ni `/proc/version`, y
 * sin ellos `htop`, `btop`, `top`, `ps` o `uptime` de Debian ni siquiera arrancan. Aquí se escriben esos
 * cuatro ficheros con medidas reales (ver [ProcMeter]) y proot los enseña en su sitio.
 *
 * No gasta nada en reposo: se actualizan al pulsar Intro y, mientras algún programa los esté leyendo
 * (lo avisa inotify), una vez por segundo.
 */
object GuestProc {
    val NAMES = listOf("stat", "uptime", "loadavg", "version")
    private const val TICK_MS = 1_000L
    private const val IDLE_MS = 8_000L

    private var dir: File? = null
    private var meter: ProcMeter? = null
    private var hidden: List<String> = emptyList()
    private var observer: android.os.FileObserver? = null
    private var ticker: ScheduledFuture<*>? = null
    @Volatile private var lastRead = 0L
    private val worker by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "guest-proc").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    }

    /** Lo que esta versión de Android no deja leer. Hay que intentarlo: los permisos del fichero no lo dicen. */
    fun hidden(proc: File = File("/proc")): List<String> = NAMES.filterNot { n ->
        runCatching { File(proc, n).inputStream().use { it.read() >= 0 } }.getOrDefault(false)
    }

    /** Prepara los ficheros (una vez) y devuelve los `-b` de proot. Lista vacía si no hacen falta. */
    @Synchronized
    fun binds(base: File, desktop: Boolean = false): List<String> {
        if (dir == null) runCatching { prepare(File(base, "guest-proc")) }
        val d = dir ?: return emptyList()
        touch()
        // El escritorio ya trae su propio /proc/version.
        return binds(d, if (desktop) hidden - "version" else hidden)
    }

    internal fun binds(dir: File, names: List<String>): List<String> =
        names.filter { File(dir, it).isFile && ':' !in dir.path }.flatMap { listOf("-b", "${File(dir, it).path}:/proc/$it") }

    private fun prepare(d: File) {
        val names = hidden()
        hidden = names
        if (names.isEmpty()) { dir = d; return }
        Bootstrap.privateDir(d)
        val m = ProcMeter(File("/proc"), File("/sys/devices/system/cpu"), Runtime.getRuntime().availableProcessors(),
            { android.os.SystemClock.elapsedRealtime() }, { System.currentTimeMillis() })
        m.write(d)
        meter = m
        dir = d
        if ("stat" !in names && "loadavg" !in names) return
        observer = object : android.os.FileObserver(d, ACCESS) {
            override fun onEvent(event: Int, path: String?) { read() }
        }.also { it.startWatching() }
    }

    private fun read() {
        lastRead = System.nanoTime()
        synchronized(this) {
            if (ticker == null) ticker = worker.scheduleWithFixedDelay({
                refresh()
                if (System.nanoTime() - lastRead > IDLE_MS * 1_000_000) stopTicker()
            }, 0, TICK_MS, TimeUnit.MILLISECONDS)
        }
    }

    @Synchronized private fun stopTicker() { ticker?.cancel(false); ticker = null }

    /** Se ha pulsado Intro en una terminal de Debian: `uptime` o `w` leen el fichero una sola vez. */
    fun touch() {
        if (meter != null) runCatching { worker.execute(::refresh) }
    }

    private fun refresh() { val d = dir ?: return; runCatching { meter?.write(d) } }
}

/**
 * Mide el uso de la CPU con lo que Android sí permite leer:
 * 1. El tiempo que cada núcleo pasa dormido (`cpuidle`): es el uso de TODO el móvil.
 * 2. Si el fabricante lo oculta, la CPU gastada por los procesos visibles: PenguinShell y Debian.
 * Todo en centésimas de segundo, siempre creciente, como en `/proc/stat`.
 */
internal class ProcMeter(
    private val proc: File,
    private val sysCpu: File,
    private val cores: Int,
    private val uptimeMs: () -> Long,
    private val nowMs: () -> Long,
) {
    private class Core { var user = 0L; var system = 0L; var idle = 0L; var sleepUs = -1L; var naps = -1L }
    private class Used(val user: Long, val system: Long, val core: Int)

    private val states: List<List<File>> = List(cores) { c ->
        File(sysCpu, "cpu$c/cpuidle").listFiles { f -> f.name.startsWith("state") }?.sortedBy { it.name }.orEmpty()
    }
    /** true: se ve el uso de todo el móvil; false: solo el de PenguinShell y Debian. */
    val wholePhone: Boolean = states.all { s -> s.isNotEmpty() && s.all { number(File(it, "time")) != null } }

    private val core = List(cores) { Core() }
    private var before: Map<Int, Used> = emptyMap()
    private var lastTicks = -1L
    private val load = DoubleArray(3)
    private var processes = 0
    private var running = 1
    private var lastPid = 1

    private fun number(f: File): Long? = runCatching { f.readText().trim().toLong() }.getOrNull()

    /** pid → CPU usada y núcleo donde estaba. Android solo enseña los procesos de la propia app. */
    private fun scan(): Map<Int, Used> {
        val out = HashMap<Int, Used>()
        var active = 0
        for (name in proc.list().orEmpty()) {
            val pid = name.toIntOrNull() ?: continue
            val text = runCatching { File(proc, "$name/stat").readText() }.getOrNull() ?: continue
            val f = text.substringAfterLast(')').trim().split(' ')
            if (f.size < 37) continue
            if (f[0] == "R") active++
            out[pid] = Used(f[11].toLongOrNull() ?: 0, f[12].toLongOrNull() ?: 0, f[36].toIntOrNull() ?: 0)
        }
        processes = out.size
        running = active.coerceAtLeast(1)
        lastPid = out.keys.maxOrNull() ?: 1
        return out
    }

    fun sample() {
        val ticks = uptimeMs() / 10
        val wall = if (lastTicks < 0) ticks else ticks - lastTicks
        if (lastTicks >= 0 && wall < 10) return // dos lecturas casi seguidas: no hay nada que medir
        val now = scan()
        val user = LongArray(cores); val system = LongArray(cores)
        for ((pid, u) in now) {
            val old = before[pid]
            val c = u.core.coerceIn(0, cores - 1)
            // Un proceso que ha nacido después de la última lectura cuenta entero.
            user[c] += (u.user - (old?.user ?: 0)).coerceAtLeast(0)
            system[c] += (u.system - (old?.system ?: 0)).coerceAtLeast(0)
        }
        var busyAll = 0L
        var spill = 0L
        for (c in 0 until cores) {
            val k = core[c]
            val own = user[c] + system[c]
            val busy: Long
            if (wholePhone) {
                val sleep = states[c].sumOf { number(File(it, "time")) ?: 0L }
                val naps = states[c].sumOf { number(File(it, "usage")) ?: 0L }
                val idle = when {
                    k.sleepUs < 0 -> sleep / 10_000
                    // Ni una siesta en todo el rato: o no ha parado, o sigue en la misma. Lo aclaran nuestros procesos.
                    naps == k.naps -> if (own * 2 >= wall) 0 else wall
                    else -> (sleep - k.sleepUs) / 10_000
                }
                k.sleepUs = sleep; k.naps = naps
                busy = (wall - idle.coerceIn(0, wall)).coerceAtLeast(minOf(own, wall))
            } else {
                // Un proceso con varios hilos puede gastar más de un núcleo: lo que sobra pasa al siguiente.
                busy = minOf(own + spill, wall)
                spill = own + spill - busy
            }
            val sys = minOf(system[c], busy)
            k.system += sys
            k.user += busy - sys
            k.idle += wall - busy
            busyAll += busy
        }
        if (lastTicks >= 0 && wall > 0) {
            // Media de núcleos ocupados, suavizada a 1, 5 y 15 minutos como hace Linux.
            val busyCores = busyAll.toDouble() / wall
            val first = load.all { it == 0.0 }
            for ((i, span) in SPANS.withIndex()) {
                val keep = if (first) 0.0 else Math.exp(-wall / 100.0 / span)
                load[i] = load[i] * keep + busyCores * (1 - keep)
            }
        }
        before = now
        lastTicks = ticks
    }

    fun stat(): String = buildString {
        fun line(name: String, u: Long, s: Long, i: Long) = append("$name $u 0 $s $i 0 0 0 0 0 0\n")
        line("cpu ", core.sumOf { it.user }, core.sumOf { it.system }, core.sumOf { it.idle })
        core.forEachIndexed { c, k -> line("cpu$c", k.user, k.system, k.idle) }
        append("intr 0\nctxt 0\nbtime ${(nowMs() - uptimeMs()) / 1000}\nprocesses $lastPid\nprocs_running $running\nprocs_blocked 0\n")
    }

    fun uptime(): String = "%.2f %.2f\n".format(java.util.Locale.ROOT, uptimeMs() / 1000.0, core.sumOf { it.idle } / 100.0)

    fun loadavg(): String = "%.2f %.2f %.2f %d/%d %d\n".format(java.util.Locale.ROOT, load[0], load[1], load[2], running, maxOf(processes, 1), lastPid)

    fun version(): String = "Linux version ${System.getProperty("os.version") ?: "android"} (Debian) #1 SMP\n"

    @Synchronized
    fun write(dir: File) {
        sample()
        put(File(dir, "stat"), stat())
        put(File(dir, "uptime"), uptime())
        put(File(dir, "loadavg"), loadavg())
        val v = File(dir, "version")
        if (!v.exists()) put(v, version())
    }

    /** Sobre el mismo fichero: `top` lo deja abierto y vuelve a leerlo desde el principio. */
    private fun put(f: File, text: String) = RandomAccessFile(f, "rw").use { r ->
        val b = text.toByteArray()
        r.write(b)
        if (r.length() > b.size) r.setLength(b.size.toLong())
    }

    private companion object { val SPANS = doubleArrayOf(60.0, 300.0, 900.0) }
}
