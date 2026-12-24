// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nivoshell.penguinshell.sysadmin.*
import org.nivoshell.penguinshell.ui.sysadmin.*
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

class AdminSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false
    )
    @get:Rule val folder = TemporaryFolder()

    private fun up(ms: Long) = NetProbe.Reach(ms)
    private fun down(why: String) = NetProbe.Reach(null, why)

    private fun shot(name: String, tab: AdminTab, themeId: String, filled: Boolean = true) {
        val store = AdminStore(folder.newFolder())
        if (filled) {
            listOf(
                Server("puerta", "vpn.ejemplo.com", "admin", 2222, "Trabajo"),
                Server("web", "web.ejemplo.com", "deploy", 22, "Trabajo", watch = listOf(80, 443)),
                Server("base", "10.0.4.12", "postgres", 22, "Trabajo", jump = "puerta"),
                Server("nas", "192.168.1.10", "admin", 22, "Casa", mac = "AA:BB:CC:DD:EE:FF"),
                Server("pi", "192.168.1.20", "pi", 22, "Casa"),
            ).forEach { s -> store.servers { it.put(s) } }
            store.snippets { it.put(Snippet("Reiniciar la web", "sudo systemctl restart nginx")) }
        }
        val health = mutableStateMapOf(
            "puerta" to NetProbe.Health(up(24), emptyMap(), 0), "nas" to NetProbe.Health(up(3), emptyMap(), 0),
            "web" to NetProbe.Health(up(31), mapOf(80 to up(30), 443 to down("puerto cerrado")), 0),
            "pi" to NetProbe.Health(down("no contesta a tiempo"), emptyMap(), 0), "base" to NetProbe.Health(down("no contesta a tiempo"), emptyMap(), 0),
        )
        val theme = TerminalThemes.byId(themeId)
        val calls = AdminCalls({ _, _, _ -> }, {}, {}, {}, { health.getValue(it.name) }, { NetTools.Out(emptyList()) })
        paparazzi.snapshot(name) {
            Box(Modifier.fillMaxSize().background(theme.background).padding(top = 24.dp)) {
                AdminPanel(AdminInk(theme, Color(0xff79e2f2)), tab, store, health, calls)
            }
        }
    }

    @Test fun servidores() = shot("servidores", AdminTab.SERVERS, "carbon")
    @Test fun servidoresVacio() = shot("vacio", AdminTab.SERVERS, "carbon", filled = false)
    @Test fun ordenes() = shot("ordenes", AdminTab.SNIPPETS, "carbon")
    @Test fun red() = shot("red", AdminTab.NET, "carbon")
    @Test fun otroTema() = shot("tema", AdminTab.SERVERS, TerminalThemes.all.maxBy { it.background.red + it.background.green }.id)
}
