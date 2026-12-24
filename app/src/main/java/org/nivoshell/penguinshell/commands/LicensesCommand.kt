/*
 * PenguinShell
 * Copyright (C) 2026 PenguinShell contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

/** Lista las licencias y avisos de terceros. Los textos completos van en assets/licenses/ (y licenses/ en el repo). */
class LicensesCommand : Command {
    override val name = "licenses"
    override val aliases = listOf("licence", "license")
    override val summary = "Muestra las licencias y los avisos de terceros"
    override val usage = "licenses"
    override val manual = TEXT

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(*TEXT.lines().toTypedArray())

    companion object {
        val TEXT = """
            |Penguin Shell is free software under the GNU General Public License v3 or later.
            |The full GPLv3 text is in the app (assets/licenses/GPLv3.txt) and at
            |https://www.gnu.org/licenses/gpl-3.0.html
            |
            |Third-party software included in this app:
            |  proot 5.5.0 (Cédric Vincent / proot-me) — GPLv2+
            |    https://github.com/proot-me/proot  commit 25dc6a3134891f98a79f57ce1c2c1b23ff15cad1
            |  talloc 2.5.0 (Samba / Andrew Tridgell and the Samba team) — LGPLv3+
            |    https://www.samba.org/ftp/talloc/
            |  virglrenderer 1.3.0 (Red Hat, Collabora and contributors) — MIT
            |    https://gitlab.freedesktop.org/virgl/virglrenderer
            |  libepoxy 1.5.10 (Intel) — MIT
            |    https://github.com/anholt/libepoxy
            |  AndroidX, Jetpack Compose, Kotlin, kotlinx.coroutines, ZXing core — Apache-2.0
            |  JetBrains Mono 2.304 (NL) — SIL OFL 1.1
            |  Android robot ASCII in fastfetch — from neofetch (MIT, Dylan Araps, 2015-2021;
            |    assets/licenses/MIT-neofetch.txt);
            |    character: "The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the Creative Commons 3.0 Attribution License."
            |
            |Debian 13 ARM64 and Xfce are bundled. Each package retains its own licence.
            |See /usr/share/doc/<package>/copyright and /usr/share/penguinshell/packages.tsv.
            |Source packages: https://sources.debian.org/
            |
            |Full texts: assets/licenses/ (GPLv3, GPLv2, LGPLv3, Apache-2.0, OFL, CC-BY-3.0, MIT-neofetch, MIT-virglrenderer, MIT-libepoxy)
            |and THIRD_PARTY_NOTICES.md in the source tree. Also: help licenses
        """.trimMargin()
    }
}
