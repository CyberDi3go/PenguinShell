package io.github.cyberdi3go.penguinshell.full.pty

/** API JNI de libtlpty.so (la implementa APK-BUILD en C). Propuesta de LÓGICA, 24-nov-2026. */
object TlPty {
    init { System.loadLibrary("tlpty") }

 /** fork + setsid + TIOCSCTTY + execve(path, argv, envp) en cwd. Devuelve [masterFd, pid]; lanza IOException si falla. */
    @JvmStatic external fun spawn(path: String, argv: Array<String>, envp: Array<String>, cwd: String, rows: Int, cols: Int): IntArray

 /** TIOCSWINSZ sobre el maestro. */
    @JvmStatic external fun resize(fd: Int, rows: Int, cols: Int)

 /** waitpid bloqueante. Código de salida, o 128 + señal. */
    @JvmStatic external fun waitFor(pid: Int): Int

 /** kill(-pid, sig): a todo el grupo de procesos. */
    @JvmStatic external fun signal(pid: Int, sig: Int)

    @JvmStatic external fun close(fd: Int)

 /** flag ECHO del pty (tcgetattr sobre el maestro). 1 sí, 0 no, -1 error. */
    @JvmStatic external fun echoOn(fd: Int): Int
}
