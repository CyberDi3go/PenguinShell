/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/**
 * Solo se registra en builds debug. Lanza a propósito para probar el modo seguro.
 * Nunca debe existir en release.
 */
class CrashTestCommand : Command {
    override val name = "crash-test"
    override val summary = "DEBUG: simulate an engine crash (safe mode)"
    override val usage = "crash-test"
    override val manual = "crash-test — debug only. Throws an exception to test safe mode."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        throw IllegalStateException("simulated engine failure")
    }
}
