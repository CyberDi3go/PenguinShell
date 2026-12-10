package io.github.cyberdi3go.penguinshell.full.pty;

/** Gemela en Java de TlPty.kt (full/.../pty/): mismas funciones nativas, para probar libtlpty.so de x86_64 con una JVM de PC. Solo tests. */
public final class TlPty {
    static { System.loadLibrary("tlpty"); }
    public static native int[] spawn(String path, String[] argv, String[] envp, String cwd, int rows, int cols);
    public static native void resize(int fd, int rows, int cols);
    public static native int waitFor(int pid);
    public static native void signal(int pid, int sig);
    public static native void close(int fd);
    public static native int echoOn(int fd);
}
