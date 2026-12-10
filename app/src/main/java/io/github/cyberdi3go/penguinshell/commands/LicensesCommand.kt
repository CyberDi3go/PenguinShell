/*
 * PenguinShell
 * Copyright (C) 2026 PenguinShell contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** Lista las licencias y avisos de terceros. Los textos completos van en assets/licenses/ (y licenses/ en el repo). */
class LicensesCommand : Command {
    override val name = "licenses"
    override val aliases = listOf("licence", "license")
    override val summary = "Show licenses and third-party notices"
    override val usage = "licenses"
    override val manual = TEXT

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        CommandResult.ok(*TEXT.lines().toTypedArray())

    companion object {
        val TEXT = """
            |PenguinShell is free software under the GNU General Public License v3 or later.
            |The full GPLv3 text is in the app (assets/licenses/GPLv3.txt) and at
            |https://www.gnu.org/licenses/gpl-3.0.html
            |
            |Third-party software included in this app:
            |  proot 5.5.0 (Cédric Vincent / proot-me) — GPLv2+
            |    https://github.com/proot-me/proot  commit 25dc6a3134891f98a79f57ce1c2c1b23ff15cad1
            |  talloc 2.5.0 (Samba / Andrew Tridgell and the Samba team) — LGPLv3+
            |    https://www.samba.org/ftp/talloc/
            |  AndroidX, Jetpack Compose, Kotlin, kotlinx.coroutines, ZXing core — Apache-2.0
            |  JetBrains Mono 2.304 (NL) — SIL OFL 1.1
            |  Android robot ASCII in fastfetch — from neofetch (MIT, Dylan Araps, 2015-2021;
            |    assets/licenses/MIT-neofetch.txt);
            |    character: "The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the Creative Commons 3.0 Attribution License."
            |
            |Debian is not shipped in the APK. The rootfs is downloaded when you run
            |linux install, from:
            |  https://raw.githubusercontent.com/debuerreotype/docker-debian-artifacts/657d5664bd8e7d6833fa48225b8110774cc17666/stable/oci/blobs/rootfs.tar.gz
            |Debian packages keep their own licenses.
            |
            |Full texts: assets/licenses/ (GPLv3, GPLv2, LGPLv3, Apache-2.0, OFL, CC-BY-3.0, MIT-neofetch)
            |and THIRD_PARTY_NOTICES.md in the source tree. Also: help licenses
        """.trimMargin()
    }
}
