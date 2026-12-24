/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * `var/lib/dpkg/status` leído desde Kotlin (sin proot), sin seguir enlaces: cada
 * carpeta del camino tiene que ser una carpeta real y el fichero, un fichero normal.
 */
object DpkgStatus {
    const val MAX_BYTES = 64L * 1024 * 1024

    private fun realDir(f: File) = Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS)

 /** Paquetes de [names] con `Status: install ok installed`. Vacío si no se puede leer con seguridad. */
    fun installed(rootfs: File, names: Collection<String>): Set<String> {
        var d = rootfs
        if (!realDir(d)) return emptySet()
        for (part in listOf("var", "lib", "dpkg")) { d = File(d, part); if (!realDir(d)) return emptySet() }
        val f = File(d, "status")
        if (!Files.isRegularFile(f.toPath(), LinkOption.NOFOLLOW_LINKS) || f.length() > MAX_BYTES) return emptySet()
        val want = names.toSet()
        val found = HashSet<String>()
        var pkg: String? = null
        var ok = false
        fun end() { val p = pkg; if (p != null && ok && p in want) found += p; pkg = null; ok = false }
        runCatching {
            f.bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (l in lines) when {
                    l.isEmpty() -> end()
                    l.startsWith("Package: ") -> { end(); pkg = l.removePrefix("Package: ").trim() }
                    l.startsWith("Status: ") -> ok = l.removePrefix("Status: ").trim() == "install ok installed"
                }
            }
            end()
        }.onFailure { return emptySet() }
        return found
    }

    fun allInstalled(rootfs: File, names: Collection<String>) = installed(rootfs, names).containsAll(names)
}

/**
 * nunca dos proot sobre el mismo rootfs. Quien arranca uno (reparación +
 * instalación + shell, o la pasada de alta) lo toma y lo suelta al terminar el último proceso.
 */
object ProotGate {
    private val owners = HashMap<String, Any>()
 /**
 * pestañas. Varios proot interactivos sobre el mismo rootfs funcionan (proot no bloquea el
 * rootfs; es lo que hace proot-distro con varios `login`). El candado protege lo que MODIFICA el
 * rootfs (reparación/migración al arrancar, instalación de paquetes, contraseña, importar, reset,
 * borrar), no las sesiones: una pestaña convive con la sesión principal ya arrancada ([markShareable])
 * y con otras pestañas, pero nunca con una de esas operaciones.
 */
    private val tabs = HashMap<String, MutableSet<Any>>()
    private val shareable = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())

    private fun key(rootfs: File) = runCatching { rootfs.canonicalPath }.getOrDefault(rootfs.absolutePath)

 /**
 * Toma el rootfs en exclusiva. Con pestañas vivas falla, salvo [allowTabs] (solo el arranque de la
 * sesión principal, que entonces se salta reparación e instalación: [tabCount] > 0).
 */
    @Synchronized fun tryAcquire(rootfs: File, owner: Any, allowTabs: Boolean = false): Boolean {
        val k = key(rootfs)
        val cur = owners[k]
        if (cur != null && cur !== owner) return false
        if (!allowTabs && (tabs[k]?.isNotEmpty() == true)) return false
        owners[k] = owner
        return true
    }

    @Synchronized fun release(rootfs: File, owner: Any) {
        val k = key(rootfs)
        if (owners[k] === owner) owners.remove(k)
        shareable.remove(owner)
    }

 /** el dueño es una sesión interactiva ya arrancada: las pestañas pueden convivir con él. */
    @Synchronized fun markShareable(owner: Any) { if (owners.containsValue(owner)) shareable.add(owner) }

 /** una pestaña más; false si el rootfs está tomado por algo que lo modifica. */
    @Synchronized fun tryAcquireTab(rootfs: File, owner: Any): Boolean {
        val k = key(rootfs)
        val cur = owners[k]
        if (cur != null && cur !in shareable) return false
        tabs.getOrPut(k) { java.util.Collections.newSetFromMap(java.util.IdentityHashMap()) }.add(owner)
        return true
    }

    @Synchronized fun releaseTab(rootfs: File, owner: Any) {
        val k = key(rootfs)
        tabs[k]?.let { it.remove(owner); if (it.isEmpty()) tabs.remove(k) }
    }

    @Synchronized fun tabCount(rootfs: File): Int = tabs[key(rootfs)]?.size ?: 0

 /** Tomado en exclusiva (sesión principal, reparación, instalación…), sin contar pestañas. */
    @Synchronized fun exclusiveHeld(rootfs: File): Boolean = owners.containsKey(key(rootfs))

 /** Tomado por algo (exclusivo o pestañas). */
    @Synchronized fun isHeld(rootfs: File): Boolean = owners.containsKey(key(rootfs)) || tabCount(rootfs) > 0

 /** Solo tests. */
    @Synchronized internal fun resetForTest() { owners.clear(); tabs.clear(); shareable.clear() }
}

/**
 * orden de cada arranque de Linux, siempre con Linux parado y con [ProotGate]
 * tomado por [owner]: 1) reparación l2s y migración, 2) si el «sí» está pendiente, el proot de
 * instalación (aparte, root falso, sin PTY del usuario), 3) la shell del usuario. Si algo falla
 * antes de la shell, [onFailed] (la shell no arranca y el candado se suelta).
 */
class StartSequence(
    private val rootfs: File,
    private val owner: Any,
    private val repair: () -> Unit,
    private val installPending: () -> Boolean,
 /** Ejecuta la instalación y devuelve el código de salida de apt (dentro del proot aparte). */
    private val install: () -> Int,
 /** Resultado de la instalación (lo guarda [ManagedLinux.finishInstall]). */
    private val onInstalled: (code: Int) -> Unit,
    private val startShell: () -> Unit,
    private val onFailed: (Throwable) -> Unit,
) {
 /** Bloquea: llamar fuera del hilo principal. false si otro proot tiene el rootfs. */
    fun run(): Boolean {
        if (!ProotGate.tryAcquire(rootfs, owner, allowTabs = true)) return false
        try {
 // con pestañas vivas, nada que modifique el rootfs (ni la limpieza de huérfanos, que
 // mataría sus procesos): reparación e instalación esperan al siguiente arranque sin pestañas.
            if (ProotGate.tabCount(rootfs) == 0) {
                repair()
                if (installPending()) {
                    val code = runCatching { install() }.getOrDefault(-1)
                    onInstalled(code)
                }
            }
            ProotGate.markShareable(owner)
            startShell()
            return true
        } catch (t: Throwable) {
            ProotGate.release(rootfs, owner)
            runCatching { onFailed(t) }
            return true
        }
    }
}

/**
 * el proot de instalación. `/bin/sh -c` con [ShellScripts.EXTRAS_SCRIPT], -0, stdin
 * cerrado (/dev/null: nada de lo que teclee el usuario puede llegarle), salida entera al [log] y
 * nunca a la pantalla. Tope de tiempo: después, SIGKILL y fallo.
 */
object ExtrasProcess {
    const val TIMEOUT_MIN = 20L
    const val TIMEOUT_MS = TIMEOUT_MIN * 60_000L

    fun run(spec: ProotCommand.Spec, log: (String) -> Unit, timeoutMs: Long = TIMEOUT_MS, stdin: ByteArray? = null): Int {
        val env = LinkedHashMap<String, String>()
        spec.env.forEach { e -> val i = e.indexOf('='); if (i > 0) env[e.substring(0, i)] = e.substring(i + 1) }
        return run(spec.argv, log, timeoutMs, env, stdin = stdin)
    }

 /**
 * Lanza [argv] (stdin /dev/null salvo que se pase [stdin], stderr mezclado, salida solo al [log]).
 * Si vence [timeoutMs], mata el árbol entero (descendientes y, si hay, el grupo de procesos) y
 * devuelve -1. [timeoutMs] es inyectable en tests (por defecto 20 min).
 *
 * [stdin] (§24.8: `linux passwd`): esos bytes, y solo esos, se escriben en el stdin del
 * proceso y luego se cierra; el array lo pone a cero quien llama. Nunca va en argv ni en el entorno.
 */
    fun run(
        argv: List<String>,
        log: (String) -> Unit,
        timeoutMs: Long = TIMEOUT_MS,
        env: Map<String, String> = emptyMap(),
        dir: File? = null,
        stdin: ByteArray? = null,
    ): Int {
        val p = start(argv, env, dir, stdin != null)
        if (stdin != null) {
 // Pocos bytes (< búfer del pipe): no bloquea. Si el hijo ya murió, el error de pipe roto no importa.
            runCatching { p.outputStream.use { it.write(stdin); it.flush() } }
        }
        val out = StringBuilder()
        val reader = Thread({
            runCatching {
                p.inputStream.bufferedReader(Charsets.UTF_8).useLines { ls ->
                    ls.forEach { l -> if (out.length < 256 * 1024) out.append(l.take(2000)).append('\n') }
                }
            }
        }, "linux-extras-read").apply { isDaemon = true; start() }
        val done = try {
            p.waitFor(timeoutMs.coerceAtLeast(1L), java.util.concurrent.TimeUnit.MILLISECONDS)
        } finally {
            if (p.isAlive) destroyTree(p)
        }
        if (!done) {
            destroyTree(p)
            p.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
        }
        reader.join(2_000)
        runCatching { log(out.toString()) }
        return if (done && !p.isAlive) runCatching { p.exitValue() }.getOrDefault(-1) else -1
    }

    private fun start(argv: List<String>, env: Map<String, String>, dir: File?, stdinPipe: Boolean = false): Process {
        fun pb(cmd: List<String>): ProcessBuilder {
            val b = ProcessBuilder(cmd)
            b.environment().apply { clear(); putAll(env) }
            if (!stdinPipe) b.redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
            b.redirectErrorStream(true)
            if (dir != null) b.directory(dir)
            return b
        }
        return try {
            pb(listOf("setsid") + argv).start()
        } catch (_: Exception) {
            pb(argv).start()
        }
    }

 /** SIGKILL del proceso y de todos sus descendientes; luego el grupo (`kill -9 -- -pid`) si sigue alguno. */
    internal fun destroyTree(p: Process) {
        val pid = processId(p)
        if (pid != null) {
            descendantsOf(pid).asReversed().forEach { killPid(it) }
            killPid(pid)
            // Without "--", some versions of kill read a group such as -1234 as -1, every process.
            runCatching {
                ProcessBuilder("kill", "-9", "--", "-$pid").redirectErrorStream(true).start()
                    .waitFor(2, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
        p.destroyForcibly()
    }

    private fun processId(p: Process): Long? {
        runCatching {
            val m = Process::class.java.getMethod("pid")
            return (m.invoke(p) as Number).toLong()
        }
        runCatching {
            val f = p.javaClass.getDeclaredField("pid").apply { isAccessible = true }
            return (f.get(p) as Number).toLong()
        }
        return null
    }

    private fun descendantsOf(root: Long): List<Long> {
        val children = HashMap<Long, MutableList<Long>>()
        val proc = File("/proc")
        for (d in proc.listFiles() ?: return emptyList()) {
            val pid = d.name.toLongOrNull() ?: continue
            val ppid = runCatching {
                File(d, "status").useLines { ls ->
                    ls.firstOrNull { it.startsWith("PPid:") }?.substringAfter(':')?.trim()?.toLongOrNull()
                }
            }.getOrNull() ?: continue
            children.getOrPut(ppid) { ArrayList() }.add(pid)
        }
        val out = ArrayList<Long>()
        fun walk(p: Long) { children[p]?.forEach { out += it; walk(it) } }
        walk(root)
        return out
    }

    private fun killPid(pid: Long) {
        runCatching {
            ProcessBuilder("kill", "-9", pid.toString()).redirectErrorStream(true).start()
                .waitFor(1, java.util.concurrent.TimeUnit.SECONDS)
        }
    }
}
