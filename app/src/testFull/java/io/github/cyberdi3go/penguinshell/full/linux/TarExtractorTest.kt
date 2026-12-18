package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class TarExtractorTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun extract(t: TarBuilder, gz: Boolean = true): Pair<File, TarExtractor.Stats> {
        val root = File(tmp.root, "root")
        val ex = TarExtractor(root)
        val stats = if (gz) ex.extractGzip(t.gzip().inputStream()) else ex.extract(t.tar().inputStream())
        return root to stats
    }

    @Test fun extraeFicherosCarpetasSymlinksYHardlinks() {
        val (root, s) = extract(TarBuilder()
            .dir("./")
            .dir("./usr/")
            .dir("./usr/bin/")
            .file("./usr/bin/perl", "#!perl", "755".toInt(8))
            .hardlink("./usr/bin/perl5", "./usr/bin/perl")
            .symlink("./bin", "usr/bin")
            .file("etc/os-release", "ID=debian\n"))
        assertEquals("#!perl", File(root, "usr/bin/perl").readText())
        assertTrue(File(root, "usr/bin/perl").canExecute())
        assertEquals("#!perl", File(root, "usr/bin/perl5").readText())
        assertTrue(File(root, "usr/bin/perl5").canExecute())
        assertTrue(Files.isSymbolicLink(File(root, "bin").toPath()))
        assertEquals("usr/bin", Files.readSymbolicLink(File(root, "bin").toPath()).toString())
        assertEquals("ID=debian\n", File(root, "etc/os-release").readText())
        assertEquals(2, s.files); assertEquals(1, s.hardlinks); assertEquals(1, s.symlinks)
    }

    @Test(expected = TarExtractor.TarException::class)
    fun rechazaRutaConPuntoPunto() { extract(TarBuilder().file("../evil", "x")) }

    @Test(expected = TarExtractor.TarException::class)
    fun rechazaRutaAbsoluta() { extract(TarBuilder().file("/etc/passwd", "x")) }

    @Test fun noEscribeAtravesDeUnSymlink() {
        val outside = tmp.newFolder("outside")
        try {
            extract(TarBuilder().symlink("etc", outside.absolutePath).file("etc/evil", "x"))
            throw AssertionError("should fail")
        } catch (_: TarExtractor.TarException) { }
        assertFalse(File(outside, "evil").exists())
    }

    @Test(expected = TarExtractor.TarException::class)
    fun rechazaHardlinkFuera() { extract(TarBuilder().hardlink("x", "../../etc/passwd")) }

    @Test(expected = TarExtractor.TarException::class)
    fun rechazaCabeceraCorrupta() {
        val t = TarBuilder().file("a", "hello").tar()
        t[0] = 'b'.code.toByte()
        TarExtractor(File(tmp.root, "r")).extract(t.inputStream())
    }

    @Test(expected = TarExtractor.TarException::class)
    fun rechazaArchivoTruncado() {
        val t = TarBuilder().file("a", "x".repeat(2000)).tar()
        TarExtractor(File(tmp.root, "r")).extract(t.copyOf(512 + 600).inputStream())
    }

    @Test fun nombreLargoGnuYPax() {
        val long = "d/" + "n".repeat(150)
        val pax = "p/" + "q".repeat(140)
        val rec = " path=$pax\n"
        var len = rec.length + 1
        while ((len.toString() + rec).length != len) len = (len.toString() + rec).length
        val (root, _) = extract(TarBuilder()
            .raw("././@LongLink", 'L', (long + "\u0000").toByteArray())
            .file("ignored", "L")
            .raw("pax", 'x', (len.toString() + rec).toByteArray())
            .file("ignored2", "P"))
        assertEquals("L", File(root, long).readText())
        assertEquals("P", File(root, pax).readText())
    }

    @Test fun sobrescribeEntradaRepetida() {
        val (root, _) = extract(TarBuilder().file("a", "1").symlink("a", "b").file("a", "2"))
        assertFalse(Files.isSymbolicLink(File(root, "a").toPath()))
        assertEquals("2", File(root, "a").readText())
    }

    @Test fun ignoraDispositivos() {
        val (_, s) = extract(TarBuilder().raw("dev/null", '3', ByteArray(0)))
        assertEquals(1, s.skipped)
    }

    @Test fun parseOctalYPax() {
        assertEquals(493L, TarExtractor.parseOctal("0000755\u0000".toByteArray(), 0, 8))
        assertEquals(8L, TarExtractor.parseOctal("     10 ".toByteArray(), 0, 8))
        assertEquals(mapOf("path" to "a b"), TarExtractor.parsePax("12 path=a b\n"))
    }
}
