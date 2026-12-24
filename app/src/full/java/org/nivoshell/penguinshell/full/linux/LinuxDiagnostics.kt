package org.nivoshell.penguinshell.full.linux

/** Diagnóstico del arranque de proot (sin Android, para tests JVM). */
object LinuxDiagnostics {
    const val STDERR_LINES = 20

 /**
 * Mensaje en pantalla al terminar; null si fue una salida normal (código 0, o bash que
 * termina con el código de su última orden tras un rato de uso).
 */
 /** Qué significa el código de salida de proot (proot-me 5.5.0 con el parche de BUILD). */
    fun meaning(code: Int): String? = when {
        code == 255 -> "una señal cerró el programa de Debian"
        code == 182 -> "falló el cargador de proot"
        code in 129..192 -> "cerrado por " + signalName(code - 128)
        else -> null
    }

    fun exitMessage(code: Int, millis: Long, tail: String): String? {
        if (code == 0 || (millis >= 5_000 && code in 1..125)) return null
        val sb = StringBuilder("\n[Linux ha terminado: código de salida $code")
        meaning(code)?.let { sb.append(", ").append(it) }
        sb.append("]\n")
 // Si murió nada más arrancar, se repiten las últimas líneas (el stderr de proot).
        if (millis < 5_000) {
            val lines = tail.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.takeLast(STDERR_LINES)
            if (lines.isNotEmpty()) lines.forEach { sb.append("  ").append(it).append('\n') }
            else sb.append("  (proot no escribió nada)\n")
        }
        sb.append("Escribe 'linux log' para ver los detalles.\n")
        return sb.toString()
    }

 /**
 * fin de la pasada de paquetes tras el alta. Cualquier código ≠0 se enseña con las
 * últimas líneas, dure lo que dure; el usuario ya existe y no se deshace.
 */
    fun packagesMessage(user: String, distro: String, code: Int, millis: Long, tail: String): String {
        if (code == 0) return "[El usuario de Linux '$user' está listo, con sudo. Escribe 'linux' para abrir $distro.]\n"
        val sb = StringBuilder("\n[El usuario de Linux '$user' se ha creado, pero falló la instalación de sudo y ca-certificates: código de salida $code")
        meaning(code)?.let { sb.append(", ").append(it) }
        sb.append("]\n")
        val lines = tail.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.takeLast(STDERR_LINES)
        if (lines.isNotEmpty()) lines.forEach { sb.append("  ").append(it).append('\n') }
        else sb.append("  (sin salida)\n")
        sb.append("Tu usuario funciona; prueba más tarde con 'apt-get install sudo' como root. Escribe 'linux log' para ver los detalles.\n")
        return sb.toString()
    }

    fun signalName(sig: Int): String = when (sig) {
        4 -> "SIGILL"; 6 -> "SIGABRT"; 7 -> "SIGBUS"; 9 -> "SIGKILL"; 11 -> "SIGSEGV"
        13 -> "SIGPIPE"; 15 -> "SIGTERM"; 31 -> "SIGSYS"; 1 -> "SIGHUP"
        else -> "#$sig"
    }

    fun logText(
        whenText: String,
        device: List<String>,
        spec: ProotCommand.Spec,
        files: List<String>,
        code: Int,
        millis: Long,
        tail: String,
    ): String = buildString {
        appendLine("=== Arranque de Linux $whenText ===")
        device.forEach { appendLine(it) }
        appendLine("código de salida: $code" + (meaning(code)?.let { " ($it)" } ?: ""))
        appendLine("duración: ${millis} ms")
        val host = spec.env.firstOrNull { it.startsWith("PROOT_HOSTNAME=") }?.substringAfter("=") ?: ""
        appendLine("host=$host")
        appendLine("files:")
        files.forEach { appendLine("  $it") }
        appendLine("command: " + spec.argv.joinToString(" "))
        appendLine("env: " + spec.env.joinToString(" "))
        appendLine("cwd: " + spec.cwd)
        appendLine("--- última salida ---")
        append(tail.takeLast(4000))
        if (!tail.endsWith("\n")) appendLine()
    }
}
