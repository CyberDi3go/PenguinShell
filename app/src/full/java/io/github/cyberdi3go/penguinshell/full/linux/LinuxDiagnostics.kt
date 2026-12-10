package io.github.cyberdi3go.penguinshell.full.linux

/** Diagnóstico del arranque de proot (sin Android, para tests JVM). */
object LinuxDiagnostics {
    const val STDERR_LINES = 20

 /**
 * Mensaje en pantalla al terminar; null si fue una salida normal (código 0, o bash que
 * termina con el código de su última orden tras un rato de uso).
 */
 /** Qué significa el código de salida de proot (proot-me 5.5.0 con el parche de BUILD). */
    fun meaning(code: Int): String? = when {
        code == 255 -> "the Debian program was killed by a signal"
        code == 182 -> "the proot loader failed"
        code in 129..192 -> "killed by " + signalName(code - 128)
        else -> null
    }

    fun exitMessage(code: Int, millis: Long, tail: String): String? {
        if (code == 0 || (millis >= 5_000 && code in 1..125)) return null
        val sb = StringBuilder("\n[Linux ended: exit code $code")
        meaning(code)?.let { sb.append(", ").append(it) }
        sb.append("]\n")
 // Si murió nada más arrancar, se repiten las últimas líneas (el stderr de proot).
        if (millis < 5_000) {
            val lines = tail.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.takeLast(STDERR_LINES)
            if (lines.isNotEmpty()) lines.forEach { sb.append("  ").append(it).append('\n') }
            else sb.append("  (proot printed nothing)\n")
        }
        sb.append("Type 'linux log' for details.\n")
        return sb.toString()
    }

 /**
 * fin de la pasada de paquetes tras el alta. Cualquier código ≠0 se enseña con las
 * últimas líneas, dure lo que dure; el usuario ya existe y no se deshace.
 */
    fun packagesMessage(user: String, distro: String, code: Int, millis: Long, tail: String): String {
        if (code == 0) return "[Linux user '$user' is ready, with sudo. Type 'linux' to open $distro.]\n"
        val sb = StringBuilder("\n[Linux user '$user' was created, but installing sudo and ca-certificates failed: exit code $code")
        meaning(code)?.let { sb.append(", ").append(it) }
        sb.append("]\n")
        val lines = tail.lines().map { it.trimEnd() }.filter { it.isNotEmpty() }.takeLast(STDERR_LINES)
        if (lines.isNotEmpty()) lines.forEach { sb.append("  ").append(it).append('\n') }
        else sb.append("  (no output)\n")
        sb.append("Your user works; retry later with 'apt-get install sudo' as root. Type 'linux log' for details.\n")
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
        appendLine("=== Linux start $whenText ===")
        device.forEach { appendLine(it) }
        appendLine("exit code: $code" + (meaning(code)?.let { " ($it)" } ?: ""))
        appendLine("running time: ${millis} ms")
        val host = spec.env.firstOrNull { it.startsWith("PROOT_HOSTNAME=") }?.substringAfter("=") ?: ""
        appendLine("host=$host")
        appendLine("files:")
        files.forEach { appendLine("  $it") }
        appendLine("command: " + spec.argv.joinToString(" "))
        appendLine("env: " + spec.env.joinToString(" "))
        appendLine("cwd: " + spec.cwd)
        appendLine("--- last output ---")
        append(tail.takeLast(4000))
        if (!tail.endsWith("\n")) appendLine()
    }
}
