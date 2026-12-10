package io.github.cyberdi3go.penguinshell.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRulesTest {
    private val o = { s: String -> s.toLong(8) }

    @Test fun pathsRejected() {
        assertNull(BackupRules.entryParts("/etc/passwd"))
        assertNull(BackupRules.entryParts("rootfs/../x"))
        assertNull(BackupRules.entryParts("rootfs/a/../../x"))
        assertNull(BackupRules.entryParts(""))
        assertNull(BackupRules.entryParts("./"))
        assertNull(BackupRules.entryParts("rootfs/a\u0000b"))
        assertNull(BackupRules.entryParts("rootfs/" + "a/".repeat(2100)))
        assertNull(BackupRules.entryParts("rootfs/" + "x".repeat(256)))
        assertEquals(listOf("rootfs", "etc", "hosts"), BackupRules.entryParts("./rootfs//etc/./hosts"))
        assertEquals("etc/hosts", BackupRules.rootfsRel(listOf("rootfs", "etc", "hosts")))
        assertEquals("", BackupRules.rootfsRel(listOf("rootfs")))
        assertNull(BackupRules.rootfsRel(listOf("other", "x")))
    }

    @Test fun symlinksInside() {
        val none = emptyMap<String, String>()
        assertFalse(BackupRules.symlinkEscapes("bin", "usr/bin", none))
        assertFalse(BackupRules.symlinkEscapes("usr/lib/os-release", "../../etc/os-release", none))
        assertFalse(BackupRules.symlinkEscapes("etc/alternatives/x", "/usr/bin/x", none)) // absoluto = desde la raíz del rootfs
        assertFalse(BackupRules.symlinkEscapes("a/b", "/", none))
 // ".." por encima de "/" se queda en "/" (como el kernel con chroot/proot)
        assertFalse(BackupRules.symlinkEscapes("x", "../outside", none))
        assertFalse(BackupRules.symlinkEscapes("a/b/c", "../../../../etc", none))
        assertFalse(BackupRules.symlinkEscapes("x", "/../etc/passwd", none))
        assertFalse(BackupRules.symlinkEscapes("x", "/usr/../../data", none))
        assertFalse(BackupRules.symlinkEscapes("d/b", "a/..", mapOf("d/a" to "/", "d/b" to "a/..")))
    }

    @Test fun symlinksEscaping() {
        val none = emptyMap<String, String>()
        assertTrue(BackupRules.symlinkEscapes("x", "", none))
        assertTrue(BackupRules.symlinkEscapes("x", "a\u0000b", none))
 // Bucle
        val loop = mapOf("p" to "q", "q" to "p")
        assertTrue(BackupRules.symlinkEscapes("p", "q", loop))
    }

    @Test fun underSymlink() {
        val links = mapOf("lib" to "usr/lib")
        assertTrue(BackupRules.underSymlink("lib/x.so", links))
        assertFalse(BackupRules.underSymlink("lib", links))
        assertFalse(BackupRules.underSymlink("library/x", links))
    }

    @Test fun setuidRules() {
 // Conservado: fichero regular, uid 0, sin g+w ni o+w.
        assertEquals(o("4755").toInt(), BackupRules.sanitizeMode(o("4755"), regularFile = true, uid = 0))
        assertEquals(o("2755").toInt(), BackupRules.sanitizeMode(o("2755"), regularFile = true, uid = 0))
 // Quitado: uid distinto de 0, escritura de grupo/otros, carpetas, fuera del rootfs.
        assertEquals(o("755").toInt(), BackupRules.sanitizeMode(o("4755"), regularFile = true, uid = 1000))
        assertEquals(o("775").toInt(), BackupRules.sanitizeMode(o("4775"), regularFile = true, uid = 0))
        assertEquals(o("757").toInt(), BackupRules.sanitizeMode(o("6757"), regularFile = true, uid = 0))
        assertEquals(o("755").toInt(), BackupRules.sanitizeMode(o("2755"), regularFile = false, uid = 0))
        assertEquals(o("755").toInt(), BackupRules.sanitizeMode(o("4755"), regularFile = true, uid = 0, inRootfs = false))
 // Recorte a 07777 y sticky conservado.
        assertEquals(o("1777").toInt(), BackupRules.sanitizeMode(o("771777"), regularFile = false, uid = 0))
    }

    @Test fun manifest() {
        val m = BackupRules.parseManifest(BackupRules.formatManifest(BackupRules.Manifest(1, "debian", "user")).toByteArray(), setOf("debian"))
        assertEquals(BackupRules.Manifest(1, "debian", "user"), m)
        assertNull(BackupRules.parseManifest("format=1\ndistro=debian\n".toByteArray(), setOf("debian")).user)
 // Usuario: POSIX y nunca root. Distro: en la lista permitida y además montable.
        assertTrue(BackupRules.validUserName("_svc-1"))
        for (u in listOf("root", "User", "1abc", "a".repeat(33), "a b", "")) assertFalse(u, BackupRules.validUserName(u))
        assertEquals(setOf("debian"), BackupRules.ALLOWED_DISTROS) // solo Debian
        assertEquals(0L, BackupRules.uidOf("toor:x:0:0::/:/bin/sh\n", "toor"))
        assertNull(BackupRules.uidOf("a:x:1:1::/:/bin/sh\n", "b"))
        assertEquals("a:x:1:1::/:/bin/sh\nb:x:2:2::/:/bin/sh\n#c::", BackupRules.forceShadowField("a::1:1::/:/bin/sh\nb:hash:2:2::/:/bin/sh\n#c::"))
        for (bad in listOf("distro=debian\n", "format=2\ndistro=debian\n", "format=1\n", "format=1\ndistro=kali\n", "garbage",
            "format=1\ndistro=fedora\n", "format=1\ndistro=debian\nuser=root\n", "format=1\ndistro=debian\nuser=Bad\n")) {
            try { BackupRules.parseManifest(bad.toByteArray(), setOf("debian")); throw AssertionError(bad) }
            catch (_: BackupRules.Violation) { }
        }
    }

    @Test fun shadowExcludedAndRegenerated() {
        for (n in listOf("etc/shadow", "etc/shadow-", "etc/gshadow", "etc/gshadow-")) assertTrue(BackupRules.excludedFromExport(n))
        assertFalse(BackupRules.excludedFromExport("etc/passwd"))
        val sh = BackupRules.lockedShadow("root:x:0:0:root:/root:/bin/bash\nuser:x:1000:1000::/home/user:/bin/bash\n", 20000)
        assertEquals("root:!*:20000:0:99999:7:::\nuser:!*:20000:0:99999:7:::\n", sh)
        assertEquals("sudo:!*::user\nusers:!*::\n", BackupRules.lockedGshadow("sudo:x:27:user\nusers:x:100:\n"))
    }
}
