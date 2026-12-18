package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** syscalls *at de arm64 en link2symlink/proot y reparación de paquetes «reinst-required». */
class R13L2sTest {
    private fun root(): File = listOf(File(".."), File(".")).first { File(it, "native/patches").isDirectory }
    private fun sha(f: File) = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { "%02x".format(it) }

 /** El guion de arranque es letra a letra el que prueba proot-l2s-dpkg-upgrade-test.sh con proot real. */
    @Test fun startupScriptIsTheOneTestedWithRealProot() {
        val line = File(root(), "native/tests/proot-l2s-dpkg-upgrade-test.sh").readLines().first { it.startsWith("STARTUP='") }
        val tested = line.removePrefix("STARTUP='").removeSuffix("'").replace("'\"'\"'", "'")
        assertEquals(tested, ShellScripts.EXTRAS_SCRIPT)
    }

    @Test fun reinstallsReinstRequiredBeforeFixBroken() {
        val s = ShellScripts.EXTRAS_SCRIPT
        val upd = s.indexOf("apt-get update -q")
        val rei = s.indexOf("install --reinstall")
        val fix = s.indexOf("--fix-broken install")
        assertTrue(upd in 0 until rei && rei < fix && fix < s.indexOf("--no-install-recommends"))
        assertTrue(s.contains("substr(\$1,3,1)==\"R\""))
        assertTrue(s.contains("xargs -r apt-get"))
    }

    @Test fun proot9PatchIsPinnedAndCoversAtCalls() {
        val p = File(root(), "native/patches/proot-link2symlink-at-calls.patch")
        val build = File(root(), "native/build-native.sh").readText()
        assertTrue(build.contains("PROOT_PATCH9_SHA256=" + sha(p)))
        assertTrue(Regex("for n in 4 5 6 7 8 9( 10)?; do").containsMatchIn(build))
        val t = p.readText()
        assertTrue(t.contains("AT_REMOVEDIR) != 0"))
        assertTrue(t.contains("+    [439] = PR_faccessat2,"))
        assertTrue(t.contains("PR_renameat2, FILTER_SYSEXIT"))
        assertTrue(t.contains("case PR_openat2:") && t.contains("-ENOSYS"))
    }
}
