/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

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
