/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.full.linux

import org.nivoshell.penguinshell.api.LinuxEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.core.HostnameRule
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * estado compartido de la terminal única en `full` (sin Android, testeable): el
 * [ShellController] activo, su planificador, el estado para la UI, la caché del PATH, los ajustes
 * privados y la oferta única de paquetes opcionales.
 */
class ManagedLinux(private val linuxDir: File) {
    val prefs = LinuxPrefs(File(linuxDir, "prefs"))
    private val _state = MutableStateFlow(LinuxShellState(phase = LinuxPhase.NOT_INSTALLED))
    val state: StateFlow<LinuxShellState> = _state.asStateFlow()
    val events = MutableSharedFlow<LinuxEvent>(replay = 0, extraBufferCapacity = 32)

 /** Oferta pendiente (la UI la enseña). */
    val offerPending = MutableStateFlow(false)

    @Volatile var shell: ShellController? = null
        private set
    @Volatile private var ticker: ScheduledExecutorService? = null
    @Volatile private var tick: ScheduledFuture<*>? = null
    @Volatile private var cache: Pair<File, PathCache>? = null

 /** Lo pinta la UI con el estado (Compose) si está enganchada. */
    @Volatile var onStateChanged: (LinuxShellState) -> Unit = {}

    fun pathCache(rootfs: File, distroDir: File): PathCache =
        cache?.takeIf { it.first == rootfs }?.second ?: PathCache(rootfs, File(distroDir, "path-cache")).also { cache = rootfs to it }

    fun dropCache() { cache?.second?.invalidate(); cache = null }

    fun setState(s: LinuxShellState) { _state.value = s; runCatching { onStateChanged(s) } }

 /** Estado sin shell viva. */
 /** parado, el prompt lleva el cwd guardado (con `~`) o `~`; el mismo formato que arrancado. */
    fun idleState(installed: Boolean, user: String?, host: String) =
        setState(LinuxShellState(phase = if (installed) LinuxPhase.STOPPED else LinuxPhase.NOT_INSTALLED, user = user, host = host,
            cwd = if (installed) stoppedCwd(user) else null, packageInstall = install.value))

    fun stoppedCwd(user: String?): String {
        val saved = runCatching { prefs.cwd }.getOrNull() ?: return "~"
        val home = if (user != null && LinuxUser.isValid(user)) LinuxUser.home(user) else return "~"
        return org.nivoshell.penguinshell.core.PromptFormat.tildify(saved, home)
    }

    fun attachShell(c: ShellController) {
        shell = c
        val t = ticker ?: Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "linux-idle").apply { isDaemon = true } }.also { ticker = it }
        tick?.cancel(false)
        tick = t.scheduleWithFixedDelay({ runCatching { c.tick() } }, TICK_MS, TICK_MS, TimeUnit.MILLISECONDS)
    }

    fun detachShell(c: ShellController) {
        if (shell === c) { shell = null; tick?.cancel(false); tick = null }
    }

 // ------------------------------------------------------------ oferta de paquetes

 /** estado de la instalación para la UI. */
    val install = MutableStateFlow<org.nivoshell.penguinshell.api.PackageInstall>(
        if (prefs.offer == LinuxPrefs.Offer.QUEUED) org.nivoshell.penguinshell.api.PackageInstall.Queued
        else org.nivoshell.penguinshell.api.PackageInstall.Idle)

    private fun offerOpen(o: LinuxPrefs.Offer) = o == LinuxPrefs.Offer.NONE || o == LinuxPrefs.Offer.ACCEPTED

 /** Primera vez libre en este arranque: se ofrece si no hay respuesta válida y faltan paquetes (solo APT). */
    fun maybeOffer(rootfs: File, setupPending: Boolean, family: RootfsSpec.Family = RootfsSpec.Family.APT): Boolean {
        if (setupPending || family != RootfsSpec.Family.APT || !offerOpen(prefs.offer) || offerShown) return false
        if (extrasInstalled(rootfs)) { runCatching { prefs.offer = LinuxPrefs.Offer.DONE }; return false }
        offerShown = true
        offerPending.value = true
        events.tryEmit(LinuxEvent.ExtrasOffer(ShellScripts.EXTRAS, "¿Instalar ${ShellScripts.EXTRAS.joinToString(", ")}?"))
        return true
    }

    @Volatile private var offerShown = false

 /**
 * Respuesta del usuario en el diálogo del launcher. Sí → QUEUED: se instala en el SIGUIENTE
 * arranque (nunca con una sesión viva ni en su PTY). No → DECLINED para siempre. true si cambió algo.
 */
    fun answerOffer(accept: Boolean): Boolean {
        if (!offerPending.value && !offerOpen(prefs.offer)) return false
        offerPending.value = false
        prefs.offer = if (accept) LinuxPrefs.Offer.QUEUED else LinuxPrefs.Offer.DECLINED
        install.value = if (accept) org.nivoshell.penguinshell.api.PackageInstall.Queued else org.nivoshell.penguinshell.api.PackageInstall.Idle
        if (accept) events.tryEmit(LinuxEvent.Notice(QUEUED_TEXT))
        return true
    }

 /** ¿Hay que instalar antes de la próxima shell? */
    fun installPending(): Boolean = prefs.offer == LinuxPrefs.Offer.QUEUED

 /**
 * Resultado del proot de instalación. Hecha SOLO si apt salió 0 y dpkg confirma los tres
 * paquetes; si no, la oferta vuelve a NONE (se ofrece otra vez) y se dice con el código.
 */
    fun finishInstall(code: Int, rootfs: File): org.nivoshell.penguinshell.api.PackageInstall {
        val ok = code == 0 && DpkgStatus.allInstalled(rootfs, ShellScripts.EXTRAS)
        val st = if (ok) {
            prefs.offer = LinuxPrefs.Offer.DONE
            org.nivoshell.penguinshell.api.PackageInstall.Done
        } else {
            prefs.offer = LinuxPrefs.Offer.NONE
            offerShown = false
            org.nivoshell.penguinshell.api.PackageInstall.Failed(failText(code))
        }
        install.value = st
        events.tryEmit(LinuxEvent.Notice(if (ok) DONE_TEXT else failText(code)))
        dropCache()
        return st
    }

    companion object {
        const val TICK_MS = 500L

        const val QUEUED_TEXT = "Los paquetes opcionales se instalarán la próxima vez que arranque Linux (tras 'exit' o al pararse por inactividad)."
        const val RUNNING_TEXT = "Instalando paquetes opcionales (bash-completion, procps, libterm-readline-gnu-perl)…"
        const val DONE_TEXT = "Paquetes opcionales instalados."
        fun failText(code: Int) = "No se han podido instalar los paquetes opcionales (apt terminó con el código $code; ¿hay conexión?). " +
            "Se volverán a ofrecer. Escribe 'linux log' para ver los detalles."

 /** los tres en dpkg con `install ok installed` (sin proot, sin seguir enlaces). */
        fun extrasInstalled(rootfs: File): Boolean = DpkgStatus.allInstalled(rootfs, ShellScripts.EXTRAS)

 /** se deja para diagnósticos. */
        fun extrasFilesPresent(rootfs: File): Boolean {
            fun has(rel: String) = Files.exists(File(rootfs, rel).toPath(), LinkOption.NOFOLLOW_LINKS)
            if (!has("usr/share/bash-completion/bash_completion") || !(has("usr/bin/ps") || has("bin/ps"))) return false
            val lib = File(rootfs, "usr/lib")
            val arches = lib.listFiles()?.filter { Files.isDirectory(it.toPath(), LinkOption.NOFOLLOW_LINKS) }.orEmpty()
            return arches.any { a ->
                File(a, "perl5").listFiles()?.any { v -> Files.exists(File(v, "Term/ReadLine/Gnu.pm").toPath(), LinkOption.NOFOLLOW_LINKS) } == true
            }
        }

        fun host(raw: String?) = HostnameRule.orDefault(raw)
    }
}
