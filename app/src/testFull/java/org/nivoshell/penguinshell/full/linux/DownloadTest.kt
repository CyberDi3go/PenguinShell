package org.nivoshell.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class DownloadTest {
    @get:Rule val tmp = TemporaryFolder()
    private val policy = HostPolicy(RootfsSpec.ALLOWED_HOSTS)

    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Test fun politicaDeHosts() {
        assertTrue(policy.isAllowed(RootfsSpec.URL))
        assertFalse(policy.isAllowed(RootfsSpec.URL.replace("https://", "http://")))
        assertFalse(policy.isAllowed("https://evil.example/rootfs.tar.gz"))
        assertFalse(policy.isAllowed("https://raw.githubusercontent.com.evil.example/x"))
        assertFalse(policy.isAllowed("https://user@raw.githubusercontent.com/x"))
        assertFalse(policy.isAllowed("https://raw.githubusercontent.com:8443/x"))
        assertFalse(policy.isAllowed("ftp://raw.githubusercontent.com/x"))
        assertFalse(policy.isAllowed("not a url"))
    }

    @Test fun redireccionesSoloDentroDeLaLista() {
        val cur = "https://raw.githubusercontent.com/a/b"
        assertEquals("https://raw.githubusercontent.com/c", policy.resolveRedirect(cur, "/c"))
        assertNull(policy.resolveRedirect(cur, "https://objects.example.com/x"))
        assertNull(policy.resolveRedirect(cur, "http://raw.githubusercontent.com/c"))
        assertNull(policy.resolveRedirect(cur, null))
    }

    @Test fun specFijada() {
        assertTrue(RootfsSpec.SHA256.matches(Regex("[0-9a-f]{64}")))
        assertTrue(RootfsSpec.COMMIT.matches(Regex("[0-9a-f]{40}")))
        assertTrue(RootfsSpec.URL.contains(RootfsSpec.COMMIT))
        assertTrue(RootfsSpec.SIZE_BYTES > 10_000_000)
    }

    @Test fun copiaVerificadaOk() {
        val data = ByteArray(300_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        SecureDownloader(policy).copyVerified(ByteArrayInputStream(data), out, data.size.toLong(), sha(data))
        assertTrue(out.toByteArray().contentEquals(data))
    }

    @Test(expected = SecureDownloader.VerifyException::class)
    fun hashAlteradoFalla() {
        val data = "hello".toByteArray()
        SecureDownloader(policy).copyVerified(ByteArrayInputStream(data), ByteArrayOutputStream(), 5, sha("hellp".toByteArray()))
    }

    @Test(expected = SecureDownloader.VerifyException::class)
    fun tamanoDeMasFalla() {
        val data = "hello!".toByteArray()
        SecureDownloader(policy).copyVerified(ByteArrayInputStream(data), ByteArrayOutputStream(), 5, sha(data))
    }

    private class FakeConn(url: String, private val code: Int, private val body: ByteArray, private val location: String? = null) :
        HttpURLConnection(URL(url)) {
        override fun getResponseCode() = code
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getContentLengthLong() = body.size.toLong()
        override fun getInputStream(): InputStream = ByteArrayInputStream(body)
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
    }

    @Test fun descargaAlteradaSeBorra() {
        val data = "rootfs".toByteArray()
        val dl = SecureDownloader(policy) { u -> FakeConn(u, 200, "rootfX".toByteArray()) }
        val dest = File(tmp.root, "r.tar.gz")
        try { dl.download(RootfsSpec.URL, 6, sha(data), dest); throw AssertionError() } catch (_: SecureDownloader.VerifyException) { }
        assertFalse(dest.exists())
        assertFalse(File(tmp.root, "r.tar.gz.part").exists())
    }

    @Test fun descargaBuenaYRedireccionPermitida() {
        val data = "rootfs".toByteArray()
        val seen = mutableListOf<String>()
        val dl = SecureDownloader(policy) { u ->
            seen += u
            if (seen.size == 1) FakeConn(u, 302, ByteArray(0), "/moved") else FakeConn(u, 200, data)
        }
        val dest = File(tmp.root, "r.tar.gz")
        dl.download(RootfsSpec.URL, 6, sha(data), dest)
        assertEquals("rootfs", dest.readText())
        assertEquals("https://raw.githubusercontent.com/moved", seen[1])
    }

    @Test fun redireccionFueraSeBloquea() {
        val dl = SecureDownloader(policy) { u -> FakeConn(u, 302, ByteArray(0), "https://evil.example/x") }
        val dest = File(tmp.root, "r")
        try { dl.download(RootfsSpec.URL, 1, "00", dest); throw AssertionError() } catch (e: java.io.IOException) {
            assertEquals("redirección a un servidor no permitido", e.message)
        }
        assertFalse(dest.exists())
    }

    @Test fun urlNoPermitidaNiSeAbre() {
        var opened = false
        val dl = SecureDownloader(policy) { u -> opened = true; FakeConn(u, 200, ByteArray(0)) }
        try { dl.download("https://evil.example/x", 1, "00", File(tmp.root, "r")); throw AssertionError() } catch (_: java.io.IOException) { }
        assertFalse(opened)
    }
}
