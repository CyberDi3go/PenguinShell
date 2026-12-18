/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.full.linux

import android.content.Context
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** F1: usuario con sudo, contraseña por stdin, `linux red` y apt por HTTPS. */
class LinuxUserNetTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun nombreSaneado() {
        assertEquals("ana_1", LinuxUser.sanitize(" Ana_1 "))
        assertEquals("user", LinuxUser.sanitize("root"))
        assertEquals("user", LinuxUser.sanitize("1abc"))
        assertEquals("user", LinuxUser.sanitize(null))
    }

    @Test fun contrasenaValidaYBytesSinString() {
        assertFalse(LinuxUser.validPassword(CharArray(0)))
        assertFalse(LinuxUser.validPassword("a\nb".toCharArray()))
        assertFalse(LinuxUser.validPassword("a\u007fb".toCharArray()))
        assertFalse(LinuxUser.validPassword(CharArray(257) { 'a' }))
        assertTrue(LinuxUser.validPassword("pä:ss word".toCharArray()))
        assertArrayEquals("pä:ss\n".toByteArray(Charsets.UTF_8), LinuxUser.passwordLine("pä:ss".toCharArray()))
    }

    @Test fun scriptDeAltaNoLlevaContrasena() {
        val s = LinuxUser.SETUP_SCRIPT
        assertTrue(s.contains("set -e"))
        assertFalse(s.contains("chpasswd") || s.contains("passwd") || s.contains("read "))
        assertEquals("\u001b]777;tl-ready\u0007", LinuxUser.READY_MARK)
    }

    @Test fun usuarioEnProotYRedPorFichero() {
        val n = tmp.newFolder("n"); val r = tmp.newFolder("r"); val t = tmp.newFolder("t")
        val off = File(tmp.root, "net-off")
        val root = ProotCommand.build(n, r, t)
        assertTrue("-0" in root.argv); assertFalse("1000:1000" in root.argv)
        assertTrue(root.env.none { it.startsWith("PROOT_NET_OFF_FILE=") })
        val u = ProotCommand.build(n, r, t, user = "ana", netOffFile = off)
        assertFalse("-0" in u.argv)
        assertEquals("1000:1000", u.argv[u.argv.indexOf("-i") + 1])
        assertEquals("/home/ana", u.argv[u.argv.indexOf("-w") + 1])
        assertTrue("HOME=/home/ana" in u.argv && "USER=ana" in u.argv && "HOME=/root" !in u.argv)
        assertTrue("PROOT_NET_OFF_FILE=" + off.absolutePath in u.env)
        assertTrue(u.argv.none { it.startsWith("PROOT_NET_OFF_FILE") }) // no va al guest
        val s = ProotCommand.build(n, r, t, script = "echo hi", extraGuestEnv = listOf("TL_USER=ana"))
        assertEquals(listOf("/bin/sh", "-c", "echo hi"), s.argv.takeLast(3))
        assertTrue("TL_USER=ana" in s.argv)
    }

    @Test fun interruptorDeRed() {
        val d = tmp.newFolder("linux")
        val sw = NetSwitch(d)
        assertTrue(sw.enabled)
        sw.set(false); assertFalse(sw.enabled); assertTrue(File(d, "net-off").isFile)
        sw.set(true); assertTrue(sw.enabled)
    }

    @Test fun ordenLinuxRed() {
        var on = true
        val b = object : LinuxCommand.Backend {
            override fun attach(context: Context) {}
            override val isInstalled = true
            override val isBusy = false
            override fun prepare(mode: LinuxCommand.Mode) {}
            override fun remove() {}
            override fun networkEnabled() = on
            override fun setNetwork(on: Boolean) = setOn(on)
            fun setOn(v: Boolean) { on = v }
        }
        val c = LinuxCommand(b)
        assertTrue(c.handle(listOf("red")).lines.joinToString { it.text }.contains("on"))
        c.handle(listOf("red", "off")); assertFalse(on)
        c.handle(listOf("red", "on")); assertTrue(on)
        assertTrue(c.handle(listOf("red", "x")).lines.joinToString { it.text }.contains("usage"))
    }

    @Test fun aptPorHttpsConCaDeAndroid() {
        val r = tmp.newFolder("rootfs")
        val ca = tmp.newFolder("cacerts")
        File(ca, "abc.0").writeText("-----BEGIN CERTIFICATE-----\nQUJD\n-----END CERTIFICATE-----\nCertificate: texto\n")
        val src = File(r, "etc/apt/sources.list.d").apply { mkdirs() }
        File(src, "debian.sources").writeText(
            "URIs: http://deb.debian.org/debian\nURIs: http://deb.debian.org/debian-security\nURIs: http://security.debian.org/debian-security\nURIs: http://otro.example/x\n"
        )
        Bootstrap.apply(r, listOf(File(tmp.root, "no"), ca))
        val s = File(src, "debian.sources").readText()
        assertEquals(
            "URIs: https://deb.debian.org/debian\nURIs: https://deb.debian.org/debian-security\nURIs: https://deb.debian.org/debian-security\nURIs: http://otro.example/x\n", s
        )
        assertEquals("-----BEGIN CERTIFICATE-----\nQUJD\n-----END CERTIFICATE-----\n", File(r, "etc/ssl/certs/tl-android-ca.pem").readText())
        assertTrue(File(r, "etc/apt/apt.conf.d/99terminal-launcher").readText().contains("CaInfo \"${Bootstrap.CA_BUNDLE}\""))
        assertNull(LinuxUser.read(tmp.newFolder("vacio")))
    }

    @Test fun caDeDebianCuandoExiste() {
        val r = tmp.newFolder("rf")
        File(r, "etc/ssl/certs").mkdirs(); File(r, "etc/ssl/certs/ca-certificates.crt").writeText("x")
        Bootstrap.apply(r, emptyList())
        assertTrue(File(r, "etc/apt/apt.conf.d/99terminal-launcher").readText().contains("CaInfo \"${Bootstrap.DEBIAN_CA}\""))
        assertTrue(LinuxUser.SETUP_SCRIPT.contains("sudo ca-certificates"))
    }
}
