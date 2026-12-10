/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.commands

import io.github.cyberdi3go.penguinshell.core.CommandCompleter
import io.github.cyberdi3go.penguinshell.core.CommandRegistry
import io.github.cyberdi3go.penguinshell.core.CommandsBootstrap
import io.github.cyberdi3go.penguinshell.core.ManualTexts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NotifCommandTest {

    @Test fun notifRegistradoConAliasInglesSinSubcomandos() {
        val reg = CommandsBootstrap.buildRegistry()
        val cmd = reg.find("notif")!!
        assertTrue(cmd is NotifCommand)
        for (alias in listOf("notif", "notifs")) {
            assertSame(alias, cmd, reg.find(alias))
            assertTrue(alias, alias in reg.names())
            assertTrue(alias, CommandCompleter.subcommands(alias, reg.names()).isEmpty())
        }
        assertNull(reg.find("notificaciones"))
    }

    @Test fun notifAbreHistorialNativoPrimero() {
        val tried = mutableListOf<String>()
        val res = NotifCommand().run(emptyList()) { action ->
            tried += action
            action == NotifCommand.ACTION_NOTIFICATION_HISTORY
        }
        assertEquals(0, res.exitCode)
        assertEquals(listOf(NotifCommand.ACTION_NOTIFICATION_HISTORY), tried)
        assertTrue(res.lines.single().text.contains("history", ignoreCase = true))
    }

    @Test fun notifUsaRespaldosSegurosSiNoExisteHistorial() {
        val tried = mutableListOf<String>()
        val res = NotifCommand().run(emptyList()) { action ->
            tried += action
            action == NotifCommand.ACTION_APP_NOTIFICATION_SETTINGS
        }
        assertEquals(0, res.exitCode)
        assertEquals(
            listOf(
                NotifCommand.ACTION_NOTIFICATION_HISTORY,
                NotifCommand.ACTION_ALL_APPS_NOTIFICATION_SETTINGS,
                NotifCommand.ACTION_APP_NOTIFICATION_SETTINGS,
            ),
            tried,
        )
    }

    @Test fun notifFallaLimpioSiNingunIntentAbre() {
        val tried = mutableListOf<String>()
        val res = NotifCommand().run(emptyList()) { action ->
            tried += action
            false
        }
        assertEquals(1, res.exitCode)
        assertEquals(NotifCommand.FALLBACK_CHAIN.map { it.action }, tried)
    }

    @Test fun notifRechazaArgumentosExtra() {
        val cmd = NotifCommand()
        for (bad in listOf(listOf("clear"), listOf("settings"), listOf("-c"), listOf("foo"))) {
            var calls = 0
            val res = cmd.run(bad) { calls++; true }
            assertEquals("Debe rechazar $bad", 1, res.exitCode)
            assertEquals(0, calls)
        }
    }

    @Test fun ayudaYManualDeNotifEnInglesLimpio() {
        val reg = CommandRegistry().apply { register(NotifCommand()) }
        val cmd = reg.find("notif")!!
        assertEquals("notif", cmd.usage)
        assertTrue(cmd.summary.contains("notification", ignoreCase = true))
        for (topic in listOf("notif", "notifs")) {
            val man = ManualTexts.render(reg, topic)
            assertTrue(topic, man.contains("Notification History"))
            assertFalse(topic, man.contains("notif clear"))
            assertFalse(topic, man.contains("notif settings"))
        }
    }

    @Test fun manifiestoSinNotificationListenerNiPermisosProhibidos() {
        val manifest = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() }?.readText()
        assertTrue("Debe existir AndroidManifest.xml", manifest != null)
        val m = manifest!!.replace(Regex("<!--[\\s\\S]*?-->"), "")
        for (forbidden in listOf(
            "TerminalNotificationListener",
            "NotificationListenerService",
            "BIND_NOTIFICATION_LISTENER_SERVICE",
            "android.permission.INTERNET",
            "AccessibilityService",
            "READ_SMS",
            "SEND_SMS",
            "RECEIVE_SMS",
            "QUERY_ALL_PACKAGES",
        )) {
            assertFalse("Manifiesto no debe contener $forbidden", m.contains(forbidden))
        }
        assertTrue(m.contains("""android:allowBackup="false""""))
        assertTrue(m.contains("""android:usesCleartextTraffic="false""""))
        assertFalse(File("src/main/java/io/github/cyberdi3go/penguinshell/system/TerminalNotificationListener.kt").exists())
        assertFalse(File("app/src/main/java/io/github/cyberdi3go/penguinshell/system/TerminalNotificationListener.kt").exists())
    }
}
