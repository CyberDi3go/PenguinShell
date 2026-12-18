/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** reparación l2s en Kotlin = `l2s-repair.sh`, migración única e idempotente. */
class R6MigrationTest {
    @get:Rule val tmp = TemporaryFolder()

    private val script: File? = listOf("../native/tests/l2s-repair.sh", "native/tests/l2s-repair.sh").map(::File).firstOrNull { it.isFile }

    private fun runScript(rootfs: File): Pair<Int, String> {
        val p = ProcessBuilder("sh", script!!.absolutePath, rootfs.absolutePath).redirectErrorStream(true).start()
        val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
        assertTrue(p.waitFor(60, TimeUnit.SECONDS))
        return p.exitValue() to out
    }

 /** Estado de las carpetas que toca la reparación: tipo, destino del enlace (relativo al rootfs), modo y hash. */
    private fun snapshot(rootfs: File, vararg rels: String): Map<String, String> {
        val root = rootfs.toPath()
        val out = sortedMapOf<String, String>()
        for (rel in rels) {
            val base = root.resolve(rel)
            if (!Files.exists(base, LinkOption.NOFOLLOW_LINKS)) continue
            Files.walk(base).use { s ->
                s.forEach { p: Path ->
                    val k = root.relativize(p).toString()
                    out[k] = when {
                        Files.isSymbolicLink(p) -> "L " + Files.readSymbolicLink(p).toString().replace(rootfs.absolutePath, "<R>")
                        Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS) -> "D"
                        else -> "F " + Files.getPosixFilePermissions(p, LinkOption.NOFOLLOW_LINKS).sorted().joinToString(",") + " " +
                            MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)).joinToString("") { "%02x".format(it) }
                    }
                }
            }
        }
        return out
    }

    private fun statusText(packages: Int) = buildString {
        append("Package: dpkg\nStatus: install ok installed\n\n")
        for (i in 1 until packages) append("Package: p$i\nStatus: install ok installed\n\n")
    }

 /** El daño , con enlaces absolutos del host como los deja proot v5.5.0. */
    private fun damaged(r: File, withNew: Boolean = true, oldGood: Boolean = false) {
        val d = File(r, "var/lib/dpkg").apply { mkdirs() }
        val etc = File(r, "etc").apply { mkdirs() }
        fun ln(at: File, to: File) = Files.createSymbolicLink(at.toPath(), to.toPath())
        ln(File(d, ".l2s.status0001"), File(d, ".l2s.status0001.0002"))
        ln(File(d, "status"), File(d, ".l2s.status0001"))
        if (oldGood) File(d, "status-old").writeText(statusText(40)) else ln(File(d, "status-old"), File(d, ".l2s.status0001"))
        if (withNew) File(d, "status-new").writeText(statusText(40))
        File(etc, "passwd").writeText("root:x:0:0::/root:/bin/bash\n")
        File(etc, ".pwd.lock").writeText("")
        for (b in listOf("passwd", "group", "shadow")) {
            ln(File(etc, ".l2s.$b.2829910001"), File(etc, ".l2s.$b.2829910001.0002"))
            ln(File(etc, ".l2s.$b.2829910001.0002"), File(etc, ".l2s.$b.2829960001"))
            ln(File(etc, ".l2s.$b.2829960001"), File(etc, ".l2s.$b.2829960001.0002"))
            ln(File(etc, "$b.282991"), File(etc, ".l2s.$b.2829910001"))
            ln(File(etc, "$b.282996"), File(etc, ".l2s.$b.2829960001"))
            ln(File(etc, "$b.lock"), File(etc, ".l2s.$b.2829910001"))
        }
        ln(File(etc, "localtime"), File("/usr/share/zoneinfo/Etc/UTC")) // enlace legítimo: no se toca
        ln(File(etc, ".l2s.keep0001"), File(etc, ".l2s.keep0001.0002"))
        File(etc, ".l2s.keep0001.0002").writeText("vivo")
        ln(File(etc, "keep"), File(etc, ".l2s.keep0001"))
    }

    @Test fun reparacionKotlinIgualQueElScriptEIdempotente() {
        assumeTrue("sin l2s-repair.sh", script != null)
        for ((withNew, oldGood) in listOf(true to false, false to true)) {
            val a = tmp.newFolder(); val b = tmp.newFolder()
            damaged(a, withNew, oldGood); damaged(b, withNew, oldGood)
            assertEquals(0, runScript(a).first)
            assertEquals(L2sRepair.Result.REPAIRED, L2sRepair.repair(b))
            val sa = snapshot(a, "etc", "var/lib/dpkg"); val sb = snapshot(b, "etc", "var/lib/dpkg")
 // Los ficheros de prueba se crean en carpetas distintas: los hashes coinciden, los modos también.
            assertEquals(sa, sb)
            assertTrue(sb.toString(), sb["var/lib/dpkg/status"]!!.startsWith("F "))
            assertTrue(sb.containsKey("var/lib/dpkg/status-old"))
            assertTrue(sb.containsKey("etc/keep")); assertTrue(sb.containsKey("etc/.l2s.keep0001.0002"))
            assertTrue(sb.containsKey("etc/localtime"))
            assertFalse(sb.keys.any { it.endsWith(".lock") && it != "etc/.pwd.lock" })
            assertEquals(L2sRepair.Result.NOTHING, L2sRepair.repair(b))
            assertEquals(sb, snapshot(b, "etc", "var/lib/dpkg"))
            assertEquals("l2s-repair: nada que reparar", runScript(a).second.trim())
        }
    }

    @Test fun sinBaseDpkgValidaCodigo3SinBorrarNadaMas() {
        assumeTrue("sin l2s-repair.sh", script != null)
        val a = tmp.newFolder(); val b = tmp.newFolder()
        damaged(a, withNew = false); damaged(b, withNew = false)
        File(a, "var/lib/dpkg/status-new").writeText("Package: dpkg\n") // truncado: no vale
        File(b, "var/lib/dpkg/status-new").writeText("Package: dpkg\n")
        val (c3, o3) = runScript(a)
        assertEquals(o3 + snapshot(a, "var/lib/dpkg"), 3, c3)
        assertEquals(L2sRepair.Result.NO_DPKG_DB, L2sRepair.repair(b))
        assertEquals(snapshot(a, "etc", "var/lib/dpkg"), snapshot(b, "etc", "var/lib/dpkg"))
        assertTrue(File(b, "var/lib/dpkg/status-new").isFile)
        assertTrue(L2sRepair.NO_DB_MESSAGE.contains("linux reinstall"))
    }

    @Test fun rootfsSanoNadaQueReparar() {
        val r = tmp.newFolder()
        File(r, "var/lib/dpkg").mkdirs(); File(r, "var/lib/dpkg/status").writeText(statusText(40)); File(r, "var/lib/dpkg/status-old").writeText(statusText(40))
        File(r, "etc").mkdirs(); File(r, "etc/passwd").writeText("x")
        val before = snapshot(r, "etc", "var")
        assertEquals(L2sRepair.Result.NOTHING, L2sRepair.repair(r))
        assertEquals(before, snapshot(r, "etc", "var"))
    }

 /**
 * Rootfs dañada DE VERDAD con el proot (proot v5.5.0, apt install sudo + useradd/userdel),
 * preparada con /tmp/l2sfx/damage.sh: se restaura en el mismo sitio (enlaces absolutos), se repara con
 * el script y con Kotlin, y el resultado tiene que coincidir; la segunda pasada no cambia nada.
 */
    @Test fun rootfsRealDeR5IgualQueElScript() {
        val r = File(System.getenv("TL_L2S_ROOTFS") ?: "/tmp/l2sfx/rootfs")
        val tar = File(System.getenv("TL_L2S_DAMAGED") ?: "/tmp/l2sfx/damaged-sub.tar")
        assumeTrue("sin rootfs dañada ", script != null && r.isDirectory && tar.isFile)
        fun restore() {
            for (d in listOf("etc", "var/lib/dpkg", "var/cache/debconf")) File(r, d).deleteRecursively()
            val p = ProcessBuilder("tar", "-xpf", tar.absolutePath, "-C", r.absolutePath).redirectErrorStream(true).start()
            assertTrue(p.waitFor(60, TimeUnit.SECONDS)); assertEquals(0, p.exitValue())
        }
        restore()
        assertTrue("el daño no está", Files.isSymbolicLink(File(r, "var/lib/dpkg/status").toPath()) && !File(r, "var/lib/dpkg/status").exists())
        val (code, _) = runScript(r)
        assertEquals(0, code)
        val bySh = snapshot(r, "etc", "var/lib/dpkg")
        restore()
        assertEquals(L2sRepair.Result.REPAIRED, L2sRepair.repair(r))
        val byKt = snapshot(r, "etc", "var/lib/dpkg")
        assertEquals(bySh.keys, byKt.keys)
        assertEquals(bySh, byKt)
        assertEquals(1, File(r, "var/lib/dpkg/status").readLines().count { it == "Package: dpkg" })
        assertEquals(L2sRepair.Result.NOTHING, L2sRepair.repair(r))
        assertEquals(byKt, snapshot(r, "etc", "var/lib/dpkg"))
        assertEquals("l2s-repair: nada que reparar", runScript(r).second.trim())
 // Migración sobre esa rootfs: sudoers, su, debconf, hostname; segunda vez no hace nada.
        val prefs = LinuxPrefs(File(tmp.root, "prefs"))
        val o = LinuxMigration.beforeStart(r, prefs, "user", "pixel", RootfsSpec.Family.APT)
        assertTrue(o.migrated)
        assertTrue(File(r, "var/cache/debconf/config.dat").readText().contains("Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Teletype"))
        val snap = snapshot(r, "etc", "var/lib/dpkg", "var/cache/debconf", "usr/local/bin")
        assertEquals(LinuxMigration.Outcome(L2sRepair.Result.NOTHING, false), LinuxMigration.beforeStart(r, prefs, "user", "pixel", RootfsSpec.Family.APT))
        assertEquals(snap, snapshot(r, "etc", "var/lib/dpkg", "var/cache/debconf", "usr/local/bin"))
 // TL_L2S_KEEP=1: deja la rootfs reparada por Kotlin para la segunda mitad de proot-repair-test.sh (apt con el proot nuevo).
        if (System.getenv("TL_L2S_KEEP") == null) restore()
    }

    @Test fun migracionUnicaPorRootfs() {
        val r = tmp.newFolder("rootfs")
        File(r, "etc").mkdirs(); File(r, "usr").mkdirs(); File(r, "var/cache/debconf").mkdirs()
        File(r, "var/cache/debconf/config.dat").writeText(
            "Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Dialog\nOwners: debconf\n\nName: debconf/priority\nTemplate: debconf/priority\nValue: high\nOwners: debconf\n\n")
        val prefs = LinuxPrefs(File(tmp.root, "prefs"))
        val o = LinuxMigration.beforeStart(r, prefs, "user", "mi-movil", RootfsSpec.Family.APT)
        assertTrue(o.migrated)
        val sudoers = File(r, "etc/sudoers.d/90-tl-user")
        assertEquals("r--r-----", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(sudoers.toPath())))
        assertTrue(sudoers.readText().contains("user ALL=(ALL:ALL) ALL")); assertTrue(sudoers.readText().contains("Defaults !use_pty"))
        val su = File(r, "usr/local/bin/su")
        assertEquals("rwxr-xr-x", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(su.toPath())))
        assertTrue(su.readText().contains("exec sudo -i"))
        assertEquals("mi-movil\n", File(r, "etc/hostname").readText())
        assertTrue(File(r, "etc/hosts").readText().contains("mi-movil"))
        val cfg = File(r, "var/cache/debconf/config.dat").readText()
        assertTrue(cfg, cfg.contains("Name: debconf/frontend\nTemplate: debconf/frontend\nValue: Teletype\nOwners: debconf\nFlags: seen\n\n"))
        assertTrue(cfg.contains("Name: debconf/priority\nTemplate: debconf/priority\nValue: high"))
        assertFalse(cfg.contains("Dialog"))
        assertEquals(cfg, LinuxMigration.withTeletype(cfg))
 // Segunda vez: nada.
        assertFalse(LinuxMigration.beforeStart(r, prefs, "user", "mi-movil", RootfsSpec.Family.APT).migrated)
 // Un su que no es nuestro no se pisa.
        val r2 = tmp.newFolder("rootfs2"); File(r2, "etc").mkdirs(); File(r2, "usr/local/bin").mkdirs()
        File(r2, "usr/local/bin/su").writeText("#!/bin/sh\necho mío\n")
 // Otro rootfs (reinstalación: otra identidad) vuelve a migrar aunque las prefs digan v1.
        assertTrue(LinuxMigration.beforeStart(r2, prefs, "user", "android", RootfsSpec.Family.APT).migrated)
        assertEquals("#!/bin/sh\necho mío\n", File(r2, "usr/local/bin/su").readText())
    }

    @Test fun suRealRedirigeASudoI() {
        assumeTrue(File("/bin/sh").canExecute())
        val r = tmp.newFolder(); File(r, "etc").mkdirs()
        LinuxMigration.writeSu(r)
        val bin = tmp.newFolder("bin")
        File(bin, "sudo").apply { writeText("#!/bin/sh\necho SUDO \"\$@\"\n"); setExecutable(true) }
        fun run(vararg a: String): String {
            val pb = ProcessBuilder(listOf("/bin/sh", File(r, "usr/local/bin/su").path) + a).redirectErrorStream(true)
            pb.environment()["PATH"] = bin.path + ":/usr/bin:/bin"
            val p = pb.start(); val o = p.inputStream.readBytes().toString(Charsets.UTF_8); p.waitFor(); return o.trim()
        }
        for (a in listOf(arrayOf(), arrayOf("-"), arrayOf("-l"), arrayOf("--login"))) assertEquals("SUDO -i", run(*a))
    }

    @Test fun prootHostnameSoloEnElEntornoDeProot() {
        val s = ProotCommand.build(File("/n"), File("/r"), File("/t"), user = "user", host = "mi-movil")
        assertTrue(s.env.contains("PROOT_HOSTNAME=mi-movil"))
        assertFalse(s.argv.any { it.contains("PROOT_HOSTNAME") })
        val bad = ProotCommand.build(File("/n"), File("/r"), File("/t"), user = "user", host = "\$(id)")
        assertFalse(bad.env.any { it.startsWith("PROOT_HOSTNAME") })
    }


    private fun bare(name: String = "rf"): File = tmp.newFolder(name).also {
        File(it, "etc").mkdirs(); File(it, "usr").mkdirs(); File(it, "var/lib/dpkg").mkdirs()
    }

 /** SHA-256 de los ficheros regulares, como `find -type f | sha256sum` en proot-repair-test.sh. */
    private fun shaTree(dir: File): String {
        val files = dir.walkTopDown().filter { it.isFile && !Files.isSymbolicLink(it.toPath()) }
            .sortedBy { it.relativeTo(dir).invariantSeparatorsPath }
        return files.joinToString("\n") { f ->
            val hash = MessageDigest.getInstance("SHA-256").digest(f.readBytes()).joinToString("") { b -> "%02x".format(b) }
            "$hash  ${f.relativeTo(dir).invariantSeparatorsPath}"
        }
    }

 /**
 * Espejo de `native/tests/proot-repair-test.sh`: escapes con var/lib/dpkg, etc y status-new
 * apuntando fuera (código 3, SHA del centinela sin cambios), más var y status-old como enlace.
 * Script y Kotlin sobre gemelos idénticos.
 */
    @Test fun escapesComoElScriptDeBuild() {
        assumeTrue("sin l2s-repair.sh", script != null)

        fun fillDir(t: File, out: File, rel: String) {
            File(t, "var/lib/dpkg").mkdirs(); File(t, "etc").mkdirs()
            File(out, "marker").writeText("MARK-${rel.replace('/', '-')}")
            File(out, "status-new").writeText("secret-$rel")
            File(out, "passwd.lock").writeText("x\n")
            File(t, rel).deleteRecursively()
            Files.createSymbolicLink(File(t, rel).toPath(), out.toPath())
        }

        fun escapeDir(name: String, rel: String) {
            val a = tmp.newFolder("esc-sh-$name"); val outA = tmp.newFolder("out-sh-$name")
            val b = tmp.newFolder("esc-kt-$name"); val outB = tmp.newFolder("out-kt-$name")
            fillDir(a, outA, rel); fillDir(b, outB, rel)
            val before = shaTree(outA)
            assertEquals(before, shaTree(outB))
            val (rc, msg) = runScript(a)
            assertEquals("$name script: $msg", 3, rc)
            assertEquals(L2sRepair.Result.NO_DPKG_DB, L2sRepair.repair(b))
            assertEquals("$name script SHA", before, shaTree(outA))
            assertEquals("$name kotlin SHA", before, shaTree(outB))
            assertTrue(Files.isSymbolicLink(File(a, rel).toPath()))
            assertTrue(Files.isSymbolicLink(File(b, rel).toPath()))
            assertEquals(outA.path, Files.readSymbolicLink(File(a, rel).toPath()).toString())
            assertEquals(outB.path, Files.readSymbolicLink(File(b, rel).toPath()).toString())
        }

        escapeDir("dpkg", "var/lib/dpkg")
        escapeDir("etc", "etc")
        escapeDir("var", "var")

        fun fillLink(t: File, out: File, name: String) {
            File(t, "var/lib/dpkg").mkdirs(); File(t, "etc").mkdirs()
            File(out, "evil-status").writeText(statusText(40))
            Files.createSymbolicLink(File(t, "var/lib/dpkg/$name").toPath(), File(out, "evil-status").toPath())
        }
        fun escapeSrc(name: String) {
            val a = tmp.newFolder("esc-sh-$name"); val outA = tmp.newFolder("out-sh-$name")
            val b = tmp.newFolder("esc-kt-$name"); val outB = tmp.newFolder("out-kt-$name")
            fillLink(a, outA, name); fillLink(b, outB, name)
            val before = shaTree(outA)
            assertEquals(3, runScript(a).first)
            assertEquals(L2sRepair.Result.NO_DPKG_DB, L2sRepair.repair(b))
            assertEquals(before, shaTree(outA))
            assertEquals(before, shaTree(outB))
            if (name != "status") {
                assertFalse(Files.exists(File(a, "var/lib/dpkg/status").toPath()))
                assertFalse(Files.exists(File(b, "var/lib/dpkg/status").toPath()))
            } else {
                assertTrue(Files.isSymbolicLink(File(a, "var/lib/dpkg/status").toPath()))
                assertTrue(Files.isSymbolicLink(File(b, "var/lib/dpkg/status").toPath()))
            }
            assertTrue(Files.isSymbolicLink(File(a, "var/lib/dpkg/$name").toPath()))
            assertTrue(Files.isSymbolicLink(File(b, "var/lib/dpkg/$name").toPath()))
        }
        escapeSrc("status-new")
        escapeSrc("status-old")
 // status vivo apuntando a una base válida de fuera: código 3, no se sigue.
        escapeSrc("status")

 // Hay un status válido y status-old es un enlace: no se usa ni se pisa el destino.
        val out4 = tmp.newFolder("out-old2")
        File(out4, "sentinel").writeText("INTOCADO")
        val r4 = bare("r-old2")
        File(r4, "var/lib/dpkg/status").writeText(statusText(40))
        Files.createSymbolicLink(File(r4, "var/lib/dpkg/status-old").toPath(), File(out4, "sentinel").toPath())
        val sha4 = shaTree(out4)
        assertEquals(L2sRepair.Result.NOTHING, L2sRepair.repair(r4))
        assertEquals(sha4, shaTree(out4))
        assertTrue(Files.isSymbolicLink(File(r4, "var/lib/dpkg/status-old").toPath()))
    }

    @Test fun migracionNoEscribeSiElCaminoOElDestinoEsUnEnlace() {
        fun assertNothingWritten(r: File, outside: File, prefs: LinuxPrefs, o: LinuxMigration.Outcome) {
            assertFalse(o.migrated)
            assertNotNull(o.warning)
            assertTrue(o.warning, o.warning!!.contains(LinuxMigration.SKIP_MESSAGE))
            assertFalse(o.warning!!.contains("linux reinstall"))
            assertNull(prefs.migration)
            assertEquals("INTOCADO", File(outside, "sentinel").readText())
            assertFalse(File(outside, "90-tl-user").exists())
            assertFalse(File(r, "etc/hostname").exists())
            assertFalse(File(r, "usr/local/bin/su").exists())
        }

 // etc/sudoers.d apunta a un dir de fuera.
        val outS = tmp.newFolder("out-sudoers")
        File(outS, "sentinel").writeText("INTOCADO")
        val rS = bare("r-sudoers")
        Files.createSymbolicLink(File(rS, "etc/sudoers.d").toPath(), outS.toPath())
        val prefsS = LinuxPrefs(File(tmp.root, "prefs-sudoers"))
        val oS = LinuxMigration.beforeStart(rS, prefsS, "user", "pixel", RootfsSpec.Family.APT)
        assertNothingWritten(rS, outS, prefsS, oS)
        assertTrue(oS.detail, oS.detail!!.contains("etc/sudoers.d"))

 // /etc/hosts es un enlace a un fichero de fuera.
        val outH = tmp.newFolder("out-hosts")
        File(outH, "sentinel").writeText("INTOCADO")
        val rH = bare("r-hosts")
        Files.createSymbolicLink(File(rH, "etc/hosts").toPath(), File(outH, "sentinel").toPath())
        val prefsH = LinuxPrefs(File(tmp.root, "prefs-hosts"))
        val oH = LinuxMigration.beforeStart(rH, prefsH, "user", "pixel", RootfsSpec.Family.APT)
        assertNothingWritten(rH, outH, prefsH, oH)
        assertTrue(oH.detail, oH.detail!!.contains("etc/hosts"))
        assertTrue(Files.isSymbolicLink(File(rH, "etc/hosts").toPath()))
    }

    @Test fun linuxReinstallEsSubordenYLaAppNoEjecutaElScript() {
        assertTrue("reinstall" in io.github.cyberdi3go.penguinshell.core.LineRouter.LINUX_SUBCOMMANDS)
        val r = io.github.cyberdi3go.penguinshell.core.LineRouter.decide(
            "linux reinstall",
            io.github.cyberdi3go.penguinshell.core.LineRouter.Context({ it == "linux" }, { false }),
        )
        assertEquals(io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER, r.target)
        val roots = listOf("src/main/java", "src/full/java", "app/src/main/java", "app/src/full/java").map(::File).filter { it.isDirectory }
        assertTrue(roots.isNotEmpty())
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                f.readLines().forEachIndexed { i, line ->
                    val t = line.trim()
                    if (t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) return@forEachIndexed
                    assertFalse("${f.path}:${i + 1}: $t", t.contains("l2s-repair.sh"))
                }
            }
        }
    }
}
