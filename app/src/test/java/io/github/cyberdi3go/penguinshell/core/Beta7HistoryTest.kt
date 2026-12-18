/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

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

/** historial persistente privado, sesión guardada y `history clear`. */
class R7HistoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun file(name: String = HistoryStore.FILE_NAME) = File(tmp.root, "nobackup/$name")
    private fun store(max: Int = 1000, bytes: Long = HistoryStore.DEFAULT_MAX_BYTES) = HistoryStore(file(), max, bytes)

 // ---------------------------------------------------------------- reglas

    @Test fun leadingSpaceIsNotStorable() {
        assertFalse(HistoryRules.storable(" ls"))
        assertFalse(HistoryRules.storable("\tls"))
        assertFalse(HistoryRules.storable("    secret-cmd"))
        assertTrue(HistoryRules.storable("ls "))
        assertTrue(HistoryRules.storable("echo a\tb"))
    }

    @Test fun emptyBlankAndControlLinesAreNotStorable() {
        assertFalse(HistoryRules.storable(""))
        assertFalse(HistoryRules.storable("   "))
        assertFalse(HistoryRules.storable("a\nb"))
        assertFalse(HistoryRules.storable("a\u0000b"))
        assertFalse(HistoryRules.storable("a\u007fb"))
    }

    @Test fun echoRuleIsFailClosed() {
        assertTrue(HistoryRules.echoAllowsRecording(true))
        assertFalse(HistoryRules.echoAllowsRecording(false))
        assertFalse(HistoryRules.echoAllowsRecording(null)) // no se sabe: no se guarda
    }

    @Test fun clearCommandDetection() {
        assertTrue(HistoryRules.isClearCommand("history clear"))
        assertTrue(HistoryRules.isClearCommand("history -c"))
        assertTrue(HistoryRules.isClearCommand("  history   -c "))
        assertFalse(HistoryRules.isClearCommand("history"))
        assertFalse(HistoryRules.isClearCommand("history 20"))
        assertFalse(HistoryRules.isClearCommand("history clear now"))
        assertFalse(HistoryRules.isClearCommand("echo history clear"))
    }

 // ---------------------------------------------------------------- almacén

    @Test fun leadingSpaceRawIsSavedNowhere() {
        val s = store()
        assertFalse(s.append("ls -la", raw = " ls -la")) // la línea ya recortada, la cruda con espacio
        assertFalse(s.append(" ls"))
        assertTrue(s.entries().isEmpty())
        assertFalse(file().exists())
        assertTrue(s.append("whoami"))
        assertEquals(listOf("whoami"), s.entries())
        assertEquals("whoami\n", file().readText())
    }

    @Test fun emptyLinesAreNotSaved() {
        val s = store()
        assertFalse(s.append(""))
        assertFalse(s.append("   "))
        assertFalse(file().exists())
    }

    @Test fun persistsAndReloads() {
        val a = store()
        a.append("apt update"); a.append("ls"); a.append("ls"); a.append("echo hi")
        val b = store()
        assertEquals(listOf("apt update", "ls", "echo hi"), b.entries())
    }

    @Test fun reloadRevalidatesTamperedFile() {
        file().parentFile!!.mkdirs()
        file().writeText(" leaked\nok1\n\n   \nbad\u0000line\nok2\n")
        assertEquals(listOf("ok1", "ok2"), store().entries())
    }

    @Test fun limitOfEntriesDropsOldest() {
        val s = store(max = 3)
        (1..6).forEach { s.append("cmd$it") }
        assertEquals(listOf("cmd4", "cmd5", "cmd6"), s.entries())
        assertEquals(listOf("cmd4", "cmd5", "cmd6"), HistoryStore(file(), 3).entries())
    }

    @Test fun limitsAreCappedByHardMaximum() {
        assertEquals(HistoryStore.HARD_MAX_ENTRIES, HistoryStore(file(), 1_000_000).maxEntries)
        assertEquals(1, HistoryStore(file(), 0).maxEntries)
        assertEquals(HistoryStore.HARD_MAX_BYTES, HistoryStore(file(), 10, Long.MAX_VALUE).maxBytes)
    }

    @Test fun limitOfBytesDropsOldest() {
        val s = store(max = 1000, bytes = 300)
        repeat(10) { s.append("x".repeat(90) + it) }
        assertTrue(file().length() <= 300)
        assertTrue(s.entries().last().endsWith("9"))
    }

    @Test fun clearDeletesMemoryAndDisk() {
        val s = store()
        s.append("one"); s.append("two")
        assertTrue(file().exists())
        s.clear()
        assertTrue(s.entries().isEmpty())
        assertFalse(file().exists())
        assertTrue(s.lastWriteOk)
        assertTrue(store().entries().isEmpty())
    }

    @Test fun noTempFileLeftAfterWrites() {
        val s = store()
        s.append("one")
        assertEquals(listOf(HistoryStore.FILE_NAME), file().parentFile!!.list()!!.toList())
    }

    @Test fun targetFileAsSymlinkIsNotFollowed() {
        val sentinel = File(tmp.root, "sentinel.txt").apply { writeText("SENTINEL") }
        file().parentFile!!.mkdirs()
        assumeTrue(runCatching { Files.createSymbolicLink(file().toPath(), sentinel.toPath()); true }.getOrDefault(false))
        val s = store()
        assertTrue(s.entries().isEmpty()) // no se lee a través del enlace
        s.append("secret-command")
        assertEquals("SENTINEL", sentinel.readText()) // el destino del enlace no se toca
        assertFalse(Files.isSymbolicLink(file().toPath())) // el enlace se sustituyó por un fichero normal
        assertEquals("secret-command\n", file().readText())
    }

    @Test fun readDoesNotFollowSymlinkEvenWithContent() {
        val sentinel = File(tmp.root, "other.txt").apply { writeText("from-link\n") }
        file().parentFile!!.mkdirs()
        assumeTrue(runCatching { Files.createSymbolicLink(file().toPath(), sentinel.toPath()); true }.getOrDefault(false))
        assertTrue(store().entries().isEmpty())
    }

    @Test fun clearOnSymlinkDeletesLinkNotTarget() {
        val sentinel = File(tmp.root, "keep.txt").apply { writeText("KEEP") }
        file().parentFile!!.mkdirs()
        assumeTrue(runCatching { Files.createSymbolicLink(file().toPath(), sentinel.toPath()); true }.getOrDefault(false))
        store().clear()
        assertEquals("KEEP", sentinel.readText())
        assertFalse(Files.exists(file().toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS))
    }

    @Test fun parentDirectoryAsSymlinkIsRefused() {
        val real = File(tmp.root, "real").apply { mkdirs() }
        val link = File(tmp.root, "linkdir")
        assumeTrue(runCatching { Files.createSymbolicLink(link.toPath(), real.toPath()); true }.getOrDefault(false))
        val s = HistoryStore(File(link, "history.v1"))
        s.append("ls") // queda en memoria, pero NO se escribe a través del enlace
        assertTrue(real.list()!!.isEmpty())
        assertFalse(s.lastWriteOk)
    }

    @Test fun staleTempSymlinkDoesNotRedirectWrite() {
        val sentinel = File(tmp.root, "victim.txt").apply { writeText("VICTIM") }
        file().parentFile!!.mkdirs()
        val tmpLink = File(file().parentFile, HistoryStore.FILE_NAME + ".tmp")
        assumeTrue(runCatching { Files.createSymbolicLink(tmpLink.toPath(), sentinel.toPath()); true }.getOrDefault(false))
        assertTrue(store().append("ls"))
        assertEquals("VICTIM", sentinel.readText())
    }

 // ---------------------------------------------------------------- sesión guardada

    private fun L(kind: String, text: String, prefix: String = "", off: Boolean = false) = SessionSnapshot.Line(kind, prefix, text, off)

    @Test fun snapshotDropsEchoOffAndSpacePrefixedCommandsAndTheirOutput() {
        val sel = SessionSnapshot.select(listOf(
            L("Command", "ls", "u@h:~$ "), L("Output", "a b"),
            L("Command", " cat secrets"), L("Output", "TOPSECRET"), L("Error", "oops"),
            L("Command", "pwd"), L("Output", "/home"),
            L("Output", "hunter2", off = true),
            L("Bogus", "x"),
        ))
        assertEquals(listOf("ls", "a b", "pwd", "/home"), sel.map { it.text })
        assertFalse(sel.any { it.text.contains("TOPSECRET") || it.text.contains("hunter2") })
    }

    @Test fun snapshotRoundTripKeepsAnsiTabsAndBackslashes() {
        val data = SessionSnapshot.Data("/home/user", listOf(
            L("Command", "echo a\\b", "user@android:~$ "), L("Output", "\u001b[31mred\u001b[0m\tx"), L("System", "hello"),
        ))
        val back = SessionSnapshot.decode(SessionSnapshot.encode(data))
        assertNotNull(back)
        assertEquals(data, back)
    }

    @Test fun snapshotLimitKeepsLastLines() {
        val lines = (1..50).map { L("Output", "l$it") }
        val d = SessionSnapshot.decode(SessionSnapshot.encode(SessionSnapshot.Data(null, lines), 10))!!
        assertEquals((41..50).map { "l$it" }, d.lines.map { it.text })
        assertEquals(SessionSnapshot.HARD_MAX_LINES, SessionSnapshotStore(file("session.v1"), 1_000_000).maxLines)
    }

    @Test fun snapshotRejectsForeignOrCorruptFilesAndBadCwd() {
        assertNull(SessionSnapshot.decode("hello\n".toByteArray()))
        assertNull(SessionSnapshot.decode(ByteArray(0)))
        val d = SessionSnapshot.decode("TLSNAP1\ncwd\trelative/../x\nOutput\t\tok\ngarbage\nBad1\tonly-two\n".toByteArray())!!
        assertNull(d.cwd)
        assertEquals(listOf("ok"), d.lines.map { it.text })
        assertNull(SessionSnapshot.cleanCwd("/a\nb"))
        assertEquals("/home/x", SessionSnapshot.cleanCwd("/home/x"))
    }

    @Test fun snapshotStoreSavesLoadsAndClears() {
        val st = SessionSnapshotStore(file("session.v1"))
        assertNull(st.load())
        assertTrue(st.save(SessionSnapshot.Data("/root", listOf(L("Command", "ls"), L("Output", "x")))))
        assertEquals("/root", SessionSnapshotStore(file("session.v1")).load()!!.cwd)
        st.clear()
        assertNull(st.load())
        assertFalse(file("session.v1").exists())
    }

    @Test fun snapshotWithHugeContentIsBoundedAndNeverRecursesForever() {
        val st = SessionSnapshotStore(file("session.v1"), 2000)
        val big = (1..2000).map { L("Output", "y".repeat(4000)) }
        st.save(SessionSnapshot.Data(null, big))
        assertTrue(!file("session.v1").exists() || file("session.v1").length() <= SessionSnapshot.MAX_BYTES)
    }

    @Test fun snapshotTargetSymlinkIsNotFollowed() {
        val sentinel = File(tmp.root, "sent.txt").apply { writeText("S") }
        file("session.v1").parentFile!!.mkdirs()
        assumeTrue(runCatching { Files.createSymbolicLink(file("session.v1").toPath(), sentinel.toPath()); true }.getOrDefault(false))
        val st = SessionSnapshotStore(file("session.v1"))
        assertNull(st.load())
        st.save(SessionSnapshot.Data("/root", listOf(L("Output", "x"))))
        assertEquals("S", sentinel.readText())
    }

 // ---------------------------------------------------------------- history clear

    @Test fun clearAllRunsEveryHookAndReportsFailures() {
        val ran = mutableListOf<String>()
        HistoryClear.set("t-a") { ran += "a" }
        HistoryClear.set("t-b") { error("boom") }
        HistoryClear.set("t-c") { ran += "c" }
        try {
            val failed = HistoryClear.clearAll().filter { it.startsWith("t-") }
            assertEquals(listOf("t-b"), failed)
            assertTrue(ran.containsAll(listOf("a", "c")))
        } finally {
            listOf("t-a", "t-b", "t-c").forEach { HistoryClear.remove(it) }
        }
        assertFalse(HistoryClear.keys().any { it.startsWith("t-") })
    }

    @Test fun historyClearDeletesLauncherPredictorSessionAndCwdHooks() {
        val h = store(); h.append("one"); h.append("two")
        val snap = SessionSnapshotStore(file("session.v1"))
        snap.save(SessionSnapshot.Data("/root", listOf(L("Output", "x"))))
        val predictor = mutableListOf("one", "two")
        var cwd: String? = "/root"
        HistoryClear.set("t-predictor") { predictor.clear() }
        HistoryClear.set("t-session") { snap.clear() }
        HistoryClear.set("t-cwd") { cwd = null }
        try {
            h.clear()
            assertTrue(HistoryClear.clearAll().none { it.startsWith("t-") })
        } finally {
            listOf("t-predictor", "t-session", "t-cwd").forEach { HistoryClear.remove(it) }
        }
        assertTrue(h.entries().isEmpty()); assertFalse(file().exists())
        assertTrue(predictor.isEmpty()); assertNull(snap.load()); assertNull(cwd)
        assertTrue(HistoryStore(file()).entries().isEmpty())
    }
}
