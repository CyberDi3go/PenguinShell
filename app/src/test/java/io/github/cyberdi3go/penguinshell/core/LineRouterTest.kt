/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

import io.github.cyberdi3go.penguinshell.core.LineRouter.Route
import io.github.cyberdi3go.penguinshell.core.LineRouter.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class LineRouterTest {
    private val launcher = setOf("ls", "help", "linux", "open")
    private val guest = setOf("ls", "apt", "nano", "grep")
    private fun r(l: String) = LineRouter.route(l, { it.lowercase() in launcher }, { it in guest })

    @Test fun ganaElLauncherYBangFuerzaLinux() {
        assertEquals(Route(Target.LAUNCHER, "ls -l"), r("ls -l"))
        assertEquals(Route(Target.LINUX, "ls -l"), r("!ls -l"))
        assertEquals(Route(Target.LINUX, "ls"), r("  ! ls"))
        assertEquals(Route(Target.LINUX, ""), r("!"))
    }

    @Test fun linuxYDesconocido() {
        assertEquals(Route(Target.LINUX, "apt update"), r("apt update"))
        assertEquals(Route(Target.LINUX, "./run.sh"), r("./run.sh"))
        assertEquals(Route(Target.UNKNOWN, "foo bar"), r("foo bar"))
        assertEquals(Route(Target.LAUNCHER, ""), r("   "))
    }

    @Test fun linuxDelanteFuerzaSalvoSubordenes() {
        assertEquals(Route(Target.LINUX, "ls /tmp"), r("linux ls /tmp"))
        assertEquals(Route(Target.LAUNCHER, "linux red off"), r("linux red off"))
        assertEquals(Route(Target.LAUNCHER, "linux install"), r("linux install"))
        assertEquals(Route(Target.LAUNCHER, "linux"), r("linux"))
    }

    @Test fun linuxComunSinDistroVaALinux() {
        val none = { _: String -> false }
        assertEquals(Route(Target.LINUX, "apt update"), LineRouter.route("apt update", none, none))
        assertEquals(Route(Target.LINUX, "sudo dnf install x"), LineRouter.route("sudo dnf install x", none, none))
        // si el launcher tiene ese nombre, gana el launcher
        assertEquals(Target.LAUNCHER, LineRouter.route("cat x", { it == "cat" }, none).target)
        assertEquals(Target.UNKNOWN, LineRouter.route("youtube", none, none).target)
    }
}
