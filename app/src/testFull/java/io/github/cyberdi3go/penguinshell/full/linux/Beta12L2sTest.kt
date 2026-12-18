package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** enlaces duros en arm64 (linkat → symlinkat) y reparación automática de apt. */
class R12L2sTest {
    private fun root(): File = listOf(File(".."), File(".")).first { File(it, "native/patches").isDirectory }

    @Test fun extrasRepairsBrokenAptFirst() {
        val s = ShellScripts.EXTRAS_SCRIPT
        val cfg = s.indexOf("dpkg --configure -a")
        val fix = s.indexOf("apt-get -y -q --fix-broken install")
        val inst = s.indexOf("apt-get install -y -q")
        assertTrue(cfg in 0 until fix && fix < inst)
 // configure puede fallar (falta perl) y se sigue; el resto va encadenado con &&.
        assertTrue(s.contains("dpkg --configure -a; "))
 // el único `$` es el de dpkg-query/awk (constante); nada del usuario, sin sudo ni ``.
        assertFalse(s.contains("sudo") || s.contains("`") || s.contains("\$("))
    }

    @Test fun proot8PatchIsPinnedAndUsesSymlinkat() {
        val p = File(root(), "native/patches/proot-link2symlink-symlinkat.patch")
        val sha = MessageDigest.getInstance("SHA-256").digest(p.readBytes()).joinToString("") { "%02x".format(it) }
        val build = File(root(), "native/build-native.sh").readText()
        assertTrue(build.contains("PROOT_PATCH8_SHA256=$sha"))
        assertTrue(Regex("for n in 4 5 6 7 8( 9)?( 10)?; do").containsMatchIn(build)) // + 9
        val t = p.readText()
        assertTrue(t.contains("+\t\tset_sysnum(tracee, PR_symlinkat);"))
        assertTrue(t.contains("-\t\tset_sysnum(tracee, PR_symlink);"))
        assertTrue(t.contains("AT_FDCWD"))
    }

    @Test fun launchKeepsLink2symlinkForRootAndUser() {
        for (u in listOf(null, "user")) {
            val s = ProotCommand.build(File("/n"), File("/r"), File("/t"), user = u)
            assertEquals("--link2symlink", s.argv[2])
        }
    }
}
