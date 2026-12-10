package io.github.cyberdi3go.penguinshell.full.linux

import android.os.ParcelFileDescriptor
import io.github.cyberdi3go.penguinshell.full.pty.TlPty
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/** PtyBackend real sobre libtlpty.so. */
object NativePty : PtyBackend {
    override fun spawn(spec: ProotCommand.Spec, rows: Int, cols: Int): PtyProcess {
        val r = TlPty.spawn(spec.path, spec.argv.toTypedArray(), spec.env.toTypedArray(), spec.cwd, rows, cols)
        val fd = r[0]
        val childPid = r[1]
        // Un solo dueño del descriptor: el PFD lo cierra; los flujos usan duplicados.
        val pfd = ParcelFileDescriptor.adoptFd(fd)
        val inPfd = pfd.dup()
        val outPfd = pfd.dup()
        return object : PtyProcess {
            override val pid: Int = childPid
            override val input: InputStream = FileInputStream(inPfd.fileDescriptor)
            override val output: OutputStream = FileOutputStream(outPfd.fileDescriptor)
            override fun resize(rows: Int, cols: Int) = TlPty.resize(fd, rows, cols)
            override fun waitFor(): Int = TlPty.waitFor(childPid)
            override fun signal(sig: Int) = TlPty.signal(childPid, sig)
            // Con una libtlpty.so antigua, echoOn no existe (UnsatisfiedLinkError): null.
            override fun echoEnabled(): Boolean? = try {
                when (TlPty.echoOn(fd)) { 1 -> true; 0 -> false; else -> null }
            } catch (_: Throwable) { null }
            override fun close() {
                runCatching { inPfd.close() }
                runCatching { outPfd.close() }
                runCatching { pfd.close() }
            }
        }
    }
}
