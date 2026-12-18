/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import io.github.cyberdi3go.penguinshell.core.IdlePolicy
import java.io.File

/**
 * marca de «en marcha» y recuperación con VARIAS sesiones (principal + pestañas).
 * - La marca existe mientras haya alguna sesión viva; se borra solo cuando ya no queda ninguna.
 * - Al abrir la primera sesión (principal o pestaña) tras un cierre sucio (marca puesta, proceso en frío):
 * huérfanos fuera y temporales vacías (la de la principal y las de todas las pestañas).
 */
class SessionLife(
    private val linuxDir: File,
    private val tmpDirs: () -> List<File>,
    private val uid: Int,
    private val selfPid: Int,
    private val scan: ProcScan = ProcScan(),
    private val kill: (Int, Int) -> Unit = { p, s -> android.system.Os.kill(p, s) },
) {
 /** [othersLive]: ya hay otra sesión viva (no es un arranque en frío). Devuelve el aviso o null. */
    @Synchronized fun begin(othersLive: Boolean): String? {
        if (othersLive) { LinuxRecovery.markRunning(linuxDir); return null }
        val unclean = LinuxRecovery.wasUnclean(linuxDir)
        if (unclean) {
            LinuxRecovery.killOrphans(uid, selfPid, scan, kill)
            tmpDirs().forEach { LinuxRecovery.cleanTmp(it) }
        }
        LinuxRecovery.markRunning(linuxDir)
        return if (unclean) LinuxRecovery.NOTICE else null
    }

 /** Una sesión terminó: la marca solo se borra si ya no queda ninguna ([anyLive] = tras quitar esta). */
    @Synchronized fun end(anyLive: Boolean) {
        if (!anyLive) LinuxRecovery.markStopped(linuxDir)
    }
}

/** inactividad de una pestaña (mismos minutos que la sesión principal). */
object TabIdle {
 /**
 * [shellIdle]: bash en su sitio y sin ningún proceso bajo proot ([ProcScan.tabIdle]).
 * Cuenta como actividad lo último que se escribió o se vio en la pestaña.
 */
    fun shouldClose(now: Long, lastInput: Long, lastOutput: Long, minutes: Int, shellIdle: Boolean): Boolean =
        IdlePolicy.shouldStop(IdlePolicy.Snapshot(now, maxOf(lastInput, lastOutput), lastInput, minutes, shellIdle, 0))

 /**
 * qué pestaña se está mirando y si la app está en primer plano.
 * [visibleSlot] es el hueco de la pestaña extra a la vista; null = pestaña 1 (la principal).
 * [backgroundedAt] es cuándo pasó a segundo plano (null si está en primer plano).
 */
    data class Watch(val foreground: Boolean, val visibleSlot: Int?, val backgroundedAt: Long?)

 /**
 * una pestaña visible NUNCA se cierra mientras la app está en primer plano (leer un man o un log
 * no es estar ocioso). Solo las que no se están mirando, o todas si la app lleva ya el plazo en segundo plano.
 */
    fun mayClose(
        now: Long, lastInput: Long, lastOutput: Long, minutes: Int, shellIdle: Boolean,
        slot: Int, watch: Watch,
    ): Boolean {
        if (!shouldClose(now, lastInput, lastOutput, minutes, shellIdle)) return false
        if (watch.foreground) return watch.visibleSlot != slot
        val bgAt = watch.backgroundedAt ?: return false
        return now - bgAt >= IdlePolicy.clamp(minutes) * 60_000L
    }

    const val CHECK_MS = 30_000L
}
