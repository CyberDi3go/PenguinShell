package org.nivoshell.penguinshell.full.linux

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Descarga con lista cerrada de hosts, tamaño y SHA-256 fijados. Si algo no cuadra, borra y lanza error. */
class SecureDownloader(
    private val policy: HostPolicy,
    private val open: (String) -> HttpURLConnection = { url -> URL(url).openConnection() as HttpURLConnection },
) {

    fun interface Progress { fun onBytes(done: Long, total: Long) }

    class VerifyException(message: String) : IOException(message)

    @Volatile var cancelled = false

    fun download(url: String, expectedSize: Long, expectedSha256: String, dest: File, progress: Progress? = null) {
        val part = File(dest.parentFile, dest.name + ".part")
        part.delete()
        dest.delete()
        try {
            var current = url
            var hops = 0
            while (true) {
                if (!policy.isAllowed(current)) throw IOException("servidor bloqueado")
                val conn = open(current)
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 20_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("Accept-Encoding", "identity")
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val next = policy.resolveRedirect(current, conn.getHeaderField("Location"))
                            ?: throw IOException("redirección a un servidor no permitido")
                        if (++hops > MAX_REDIRECTS) throw IOException("demasiadas redirecciones")
                        current = next
                        continue
                    }
                    if (code != 200) throw IOException("HTTP $code")
                    val len = conn.contentLengthLong
                    if (len >= 0 && len != expectedSize) throw VerifyException("el tamaño no coincide")
                    conn.inputStream.use { input ->
                        part.outputStream().buffered().use { out ->
                            copyVerified(input, out, expectedSize, expectedSha256, progress)
                        }
                    }
                } finally {
                    conn.disconnect()
                }
                break
            }
            if (!part.renameTo(dest)) throw IOException("no se puede guardar la descarga")
        } catch (e: Exception) {
            part.delete()
            dest.delete()
            throw e
        }
    }

    /** Copia comprobando tamaño máximo, tamaño exacto y SHA-256. Pública para los tests. */
    fun copyVerified(input: InputStream, out: OutputStream, expectedSize: Long, expectedSha256: String, progress: Progress? = null) {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        var total = 0L
        var lastReport = 0L
        while (true) {
            if (cancelled) throw IOException("cancelled")
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > expectedSize) throw VerifyException("el tamaño no coincide")
            md.update(buf, 0, n)
            out.write(buf, 0, n)
            if (progress != null && (total - lastReport >= REPORT_STEP || total == expectedSize)) {
                lastReport = total
                progress.onBytes(total, expectedSize)
            }
        }
        if (total != expectedSize) throw VerifyException("el tamaño no coincide")
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (!hex.equals(expectedSha256, ignoreCase = true)) throw VerifyException("la suma de comprobación no coincide")
    }

    companion object {
        const val MAX_REDIRECTS = 3
        private const val REPORT_STEP = 512L * 1024
    }
}
