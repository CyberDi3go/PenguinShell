/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

/**
 * F4: avisa de órdenes peligrosas antes de mandarlas a Linux. Es una ayuda frente a errores,
 * no una barrera de seguridad. Devuelve el motivo (en inglés, como la UI) o null.
 */
object DangerDetector {
    private val rmRoot = Regex("""(^|[;&|]\s*|sudo\s+)rm\s+(-[a-zA-Z]*\s+)*-[a-zA-Z]*[rR][a-zA-Z]*\s+(-[a-zA-Z-]*\s+)*(/|/\*|~|~/|${"$"}HOME|/\s*--no-preserve-root|--no-preserve-root\s+/)(\s|$)""")
    private val pipeShell = Regex("""\b(curl|wget)\b[^|]*\|\s*(sudo\s+)?(ba|z|da)?sh\b""")
    private val ddDevice = Regex("""\bdd\b.*\bof=/dev/(sd|mmcblk|nvme|vd|hd|block|dm-)""")
    private val mkfs = Regex("""(^|[;&|]\s*|sudo\s+)mkfs(\.\w+)?\b""")
    private val forkBomb = Regex(""":\s*\(\s*\)\s*\{\s*:\s*\|\s*:\s*&\s*\}\s*;\s*:""")

    fun check(command: String): String? {
        val c = command.trim()
        return when {
            rmRoot.containsMatchIn(c) -> "Borra todo el sistema o tu carpeta personal."
            pipeShell.containsMatchIn(c) -> "Ejecuta un script descargado de internet sin revisarlo."
            ddDevice.containsMatchIn(c) -> "Escribe directamente encima de un disco."
            mkfs.containsMatchIn(c) -> "Formatea un sistema de ficheros."
            forkBomb.containsMatchIn(c) -> "Bomba fork: bloquea la sesión."
            else -> null
        }
    }
}
