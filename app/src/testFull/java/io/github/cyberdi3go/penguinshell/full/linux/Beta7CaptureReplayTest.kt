/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * -d (§24.9): los bytes REALES de readline que capturó BUILD (`$TL_PTY_CAPTURAS` o recursos de test, 40x20 y
 * 97x31, con `ESC[?2004h/l`, `\r`, ` \r` de readline al pasar del ancho…) pasan por ShellController +
 * LinuxSessionController + VmScreen, en trozos de 7 bytes (cortes en mitad de las secuencias). La referencia de
 * salida sale de los propios bytes (entre `ESC[?2004l\r` y la marca), sin pasar por el código de producción.
 */
class R7CaptureReplayTest {
    private val dir = ptyCapturasDir()

    companion object {
 /** Directorio de capturas: `$TL_PTY_CAPTURAS` o `src/test/resources/pty-capturas` (ruta relativa al módulo o al repo). */
        fun ptyCapturasDir(): File {
            System.getenv("TL_PTY_CAPTURAS")?.let { File(it) }?.takeIf { it.isDirectory }?.let { return it }
            val candidates = listOf(
                File("src/test/resources/pty-capturas"),
                File("app/src/test/resources/pty-capturas"),
                File("../src/test/resources/pty-capturas"),
            )
            return candidates.firstOrNull { it.isDirectory } ?: candidates.first()
        }
    }

    private val sgr = Regex("\u001b\\[[0-9;?]*[ -/]*[@-~]")

    private fun cmdOf(name: String, size: String, mode: String, header: String): String = when {
        name.startsWith("larga") -> "echo " + reference(File(dir, "$name-$size-$mode.bin").readBytes()).single()
        name.startsWith("previo") -> "grok"
        name == "root-cd-noexiste" -> "cd /noexiste"
        name.startsWith("root-") -> Regex("\\): `(.+?)`").find(header)!!.groupValues[1]
        else -> Regex("«(.+?)»").find(header)!!.groupValues[1]
    }

    private fun reference(bin: ByteArray): List<String> {
        val t = String(bin, Charsets.UTF_8)
        val body = t.substringAfter("\u001b[?2004l\r").substringBefore("\u001b]6973;")
        return sgr.replace(body, "").split("\r\n").let { if (it.last().isEmpty()) it.dropLast(1) else it }
    }

    private val names = listOf("ls", "false", "cd-noexiste", "grok", "echo-ls", "ls-noexiste", "larga", "root-ls", "root-grok", "root-cd-noexiste",
        "previo-flecha-ctrlU-luego-grok", "previo-flecha-ctrlAK-luego-grok", "previo-tab-luego-grok")

    @Test fun everyBuildCaptureLeavesExactlyPromptCommandOutputAndNewPrompt() {
        assumeTrue("faltan las capturas de BUILD", dir.isDirectory)
        var checked = 0
        for (size in listOf("40x20", "97x31")) {
            val (cols, rows) = size.split("x").map { it.toInt() }
            for (n in names) for (mode in listOf("char", "linea", "appnl")) {
                val f = File(dir, "$n-$size-$mode.bin")
                val txt = File(dir, "$n-$size-$mode.txt")
                if (!f.isFile || !txt.isFile) continue
                val cmd = cmdOf(n, size, mode, txt.readLines().take(3).joinToString("\n"))
                val r = ReplayStack(cols, rows)
                try {
                    val bin = f.readBytes()
                    r.submit(cmd)
                    r.feedCapture(bin)
                    val p = "prueba@pixel-dev:~ \$ "
 // Las capturas de root marcan cwd=/root (L3Jvb3Q=): el prompt nuevo lleva esa ruta.
                    val expected = listOf(p + cmd) + reference(bin) + (if (n.startsWith("root-")) "prueba@pixel-dev:/root \$ " else p)
                    assertEquals("$n-$size-$mode", expected.joinToString("\n"), r.screen.screen().joinToString("\n").let { sgr.replace(it, "") })
                    assertEquals("$n-$size-$mode: nada suelto en la línea viva de bash", "", r.screen.linuxPrompt)
                    checked++
                } finally { r.close() }
            }
        }
        assumeTrue("faltan las capturas completas (.bin + .txt)", checked > 0)
        assertTrue("capturas comprobadas: $checked", checked >= 40)
    }

    @Test fun lookalikeOutputIsNeverRemoved() {
 // `echo ls` (salida `ls`) y una salida que repite la orden entera: no se borra ninguna.
        val r = ReplayStack(40, 20)
        try {
            r.submit("echo ls")
            r.feed("echo ls\r\n\u001b[?2004l\rls\r\n" + r.mark("p;0") + "\u001b[?2004h")
            r.submit("printf 'printf x\\n'")
            r.feed("printf 'printf x\\n'\r\n\u001b[?2004l\rprintf x\r\n" + r.mark("p;0") + "\u001b[?2004h")
            val p = "prueba@pixel-dev:~ \$ "
            assertEquals(listOf(p + "echo ls", "ls", p + "printf 'printf x\\n'", "printf x", p), r.screen.screen())
 // Si el eco NO es la orden (p. ej. `lsgrok` por teclas crudas), se deja tal cual: nunca se adivina.
            r.submit("grok")
            r.feed("lsgrok\r\n\u001b[?2004l\rbash: lsgrok: command not found\r\n" + r.mark("p;127") + "\u001b[?2004h")
            assertTrue(r.screen.screen().contains("lsgrok"))
        } finally { r.close() }
    }

    @Test fun rootSudoIAndExitFromBuildCapturesShowNoBashPromptAndExitIsClean() {
        val sudo = File(dir, "sudo-i-97x31.bin"); val exit = File(dir, "root-exit-97x31-linea.bin")
        assumeTrue("faltan las capturas de BUILD", sudo.isFile && exit.isFile)
        val r = ReplayStack(97, 31)
        try {
            r.submit("sudo -i", rootSwitch = true)
            val t = String(sudo.readBytes(), Charsets.UTF_8)
            val cut = t.indexOf(" __tl_n=")
 // La shell de root pinta su prompt propio (`-bash-5.2# `); luego la app escribe la línea de arranque.
            r.feed(t.substring(0, cut))
            assertTrue(r.screen.linuxPrompt, r.screen.linuxPrompt.contains("bash-"))
            r.ctrl.tick()
            val rootNonce = Regex("__tl_n=([0-9a-f]+)").find(r.writes.last { "__tl_n=" in it })!!.groupValues[1]
            r.feed(t.substring(cut).replace(Regex("\u001b\\]6973;[0-9a-f]{16};"), "\u001b]6973;$rootNonce;"))
            assertTrue(r.ctrl.isRoot)
            val up = "prueba@pixel-dev:~ \$ "
            val rp = r.screen.promptString()
            assertTrue(rp, rp.startsWith("root@"))
            assertEquals(listOf(up + "sudo -i", "[sudo] password for prueba: ", rp), r.screen.screen())
            assertEquals("", r.screen.linuxPrompt)
 // exit: la marca `x` es del root, la `p` del usuario.
            r.submit("exit")
            val e = String(exit.readBytes(), Charsets.UTF_8)
            val ns = Regex("\u001b\\]6973;([0-9a-f]{16});").findAll(e).map { it.groupValues[1] }.distinct().toList()
            var out = e.replace(ns[0], rootNonce)
            if (ns.size > 1) out = out.replace(ns[1], r.nonce)
            r.feed(out)
            assertFalse(r.ctrl.isRoot)
            assertEquals(listOf(up + "sudo -i", "[sudo] password for prueba: ", rp + "exit", "logout", r.screen.promptString()), r.screen.screen())
            assertFalse(r.screen.screen().any { "bash-" in it })
        } finally { r.close() }
    }

    @Test fun commandTypedWhileATabQueryIsRunningIsPaintedOnlyOnce() {
 // La UI pinta `prompt + orden` al teclear. Si bash está ocupado con la consulta oculta, la orden espera en la
 // cola; en ese caso NO sale LinuxEvent.QueuedRun (solo se emite para lo encolado ARRANCANDO), así no se duplica.
        val r = ReplayStack(80, 24)
        try {
            val t = Thread { r.ctrl.complete("ls /us", 5_000) }.apply { start() }
            val end = System.currentTimeMillis() + 5_000
            while (r.writes.none { it.startsWith(" __tl_k f '") } && System.currentTimeMillis() < end) Thread.sleep(10)
            while (r.ctrl.isFree && System.currentTimeMillis() < end) Thread.sleep(5)   // consulta oculta en curso
            assertFalse("la consulta oculta debe estar en curso", r.ctrl.isFree)
            r.submit("ls")
            assertEquals("estado=${r.ctrl.state} writes=${r.writes.map { it.take(40) }}", 1, r.ctrl.state.queued)
            val list = java.util.Base64.getEncoder().encodeToString("/usr/\u0000".toByteArray())
            r.feed(" __tl_k f 'x'\r\n\u001b[?2004l\r" + r.mark("c;$list").replace(";L2hvbWUvcHJ1ZWJh", "") + r.mark("p;0") + "\u001b[?2004h")
            t.join(5_000)
            r.feed("ls\r\n\u001b[?2004l\ra.txt\r\n" + r.mark("p;0") + "\u001b[?2004h")
            val p = "prueba@pixel-dev:~ \$ "
            assertEquals(listOf(p + "ls", "a.txt", p), r.screen.screen())
        } finally { r.close() }
    }
}
