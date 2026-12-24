// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import org.nivoshell.penguinshell.ui.settings.WidgetItem
import org.nivoshell.penguinshell.ui.settings.WidgetReading
import org.nivoshell.penguinshell.ui.settings.renderWidgetBall
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.ui.settings.MobileQuickSearch
import org.nivoshell.penguinshell.ui.settings.VisibleAppIndex
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.mobile.FloatingHome
import org.nivoshell.penguinshell.ui.settings.LocalTint
import org.nivoshell.penguinshell.ui.settings.MobileScene
import org.nivoshell.penguinshell.ui.settings.MobileScenery
import org.nivoshell.penguinshell.ui.settings.MobileDrawerSearch
import org.nivoshell.penguinshell.ui.settings.MobilePreview
import org.nivoshell.penguinshell.ui.settings.mobileMarks

/** No device app enumeration, real contacts or user icons in recorded snapshots. */
class MobileSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false
    )

    @Test fun backgrounds() = paparazzi.snapshot {
        Column(Modifier.fillMaxSize()) {
            MobileScene.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    pair.forEach { scene ->
                        Box(Modifier.fillMaxHeight().weight(1f)) { MobileScenery(scene) }
                    }
                }
            }
        }
    }

    @Test fun smallScreenPreview() = paparazzi.snapshot {
        CompositionLocalProvider(LocalAnimationsEnabled provides false, LocalInspectionMode provides true) {
            Column(Modifier.fillMaxSize().background(Color(0xff141e2e)).padding(16.dp)) {
                Column(Modifier.width(265.dp)) {
                    MobilePreview(80, true, null, {}, {})
                    Spacer(Modifier.height(20.dp))
                    MobilePreview(44, false, null, {}, {})
                }
                MobileDrawerSearch("Correo", 0, LocalTint.current, {}, {}, {}, animated = false)
            }
        }
    }

    @Test fun quickSearch() {
        val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt())
        val apps = listOf("Terminal", "Escritorio", "Ajustes", "Álbum", "Notas").mapIndexed { i, label ->
            App(label, "org.example.demo$i")
        }
        val icons = apps.mapIndexed { i, app -> app.packageName to marks.values.elementAt(i) }.toMap()
        paparazzi.snapshot {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Box(Modifier.fillMaxSize().background(Color(0xff09101a))) {
                    MobileQuickSearch(VisibleAppIndex(apps), apps.take(2), { icons[it.packageName] },
                        LocalTint.current, false, {}, {}, {})
                }
            }
        }
    }

    @Test fun quickSearchAnswers() {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                Column(Modifier.fillMaxSize().background(Color(0xff09101a))) {
                    for (text in listOf("192.168.10.77/26", "wifi")) Box(Modifier.weight(1f)) {
                        MobileQuickSearch(VisibleAppIndex(listOf(App("Wifi Analyzer", "org.example.wifi"))), emptyList(),
                            { null }, LocalTint.current, false, {}, {}, {}, start = text)
                    }
                }
            }
        }
    }

    @Test fun quickSearchWithKeyboardAndLargeText() {
        val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt())
        val apps = listOf("Mensajes y calendario", "Mensajes y calendario", "Archivos", "Álbum", "Notas").mapIndexed { i, label ->
            App(label, "org.example.demo$i")
        }
        val icons = apps.mapIndexed { i, app -> app.packageName to marks.values.elementAt(i) }.toMap()
        val data = listOf(
            Triple(284, 312, 1.4f), Triple(360, 168, 1f),
            Triple(340, 119, 1f), Triple(321, 200, 1.9f)
        )
        paparazzi.snapshot {
            val density = LocalDensity.current.density
            Column(Modifier.fillMaxSize().background(Color(0xff171b24))) {
                data.forEach { (w, h, f) ->
                    CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides Density(density, f)) {
                        Box(Modifier.size(w.dp, h.dp).background(Color(0xff09101a))) {
                            MobileQuickSearch(VisibleAppIndex(apps), apps.take(2), { icons[it.packageName] },
                                LocalTint.current, false, {}, {}, {})
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }

    @Test fun floatingWidgets() = snapshotControls(false, widgets = true)
    @Test fun mobileHome() = snapshotControls(false)
    @Test fun mobileDrawer() = snapshotControls(true)

    private fun snapshotControls(drawer: Boolean, widgets: Boolean = false) {
        val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt())
        val icons = linkedMapOf<String, Drawable>()
        if (drawer) {
            icons["back"] = marks.getValue("back")
            val demo = marks.values.toList()
            repeat(98) { icons["demo.$it"] = demo[it % demo.size] }
        } else {
            for (id in listOf("terminal", "debian", "wrench")) icons[id] = marks.getValue(id)
            if (widgets) {
                val readings = listOf(
                    WidgetReading(WidgetItem.Clock, "19:42", "jue 17 dic"),
                    WidgetReading(WidgetItem.Ram, "6,6", detail = "de 10,3 GiB", level = .64f),
                    WidgetReading(WidgetItem.PhoneCpu, "28 %"),
                    WidgetReading(WidgetItem.LauncherRam, "184 MiB"),
                    WidgetReading(WidgetItem.Cpu, "4,2 %"),
                    WidgetReading(WidgetItem.Battery, "80 %", level = .8f),
                    WidgetReading(WidgetItem.Temperature, "32,1 °C"),
                    WidgetReading(WidgetItem.Previous), WidgetReading(WidgetItem.Play), WidgetReading(WidgetItem.Next)
                )
                for (reading in readings) {
                    check(reading.item.id.startsWith(FloatingHome.WIDGET_PREFIX))
                    val image = renderWidgetBall(216, reading, Color(0xff83efd3))
                    icons[reading.item.id] = BitmapDrawable(paparazzi.resources, image)
                }
            }
        }
        paparazzi.snapshot {
            val field = Modifier.fillMaxSize().background(Color.Black)
            Box(if (widgets) field else field.padding(top = 28.dp, bottom = 22.dp)) {
                if (widgets) MobileScenery(MobileScene.Mist)
                if (drawer) CompositionLocalProvider(LocalInspectionMode provides true) {
                    MobileDrawerSearch("", 98, LocalTint.current, {}, {}, {}, animated = false)
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize().padding(top = if (drawer) 78.dp else 0.dp),
                    factory = { context ->
                        FloatingHome(context, object : FloatingHome.Listener {
                            override fun onTap(id: String) = Unit
                            override fun onHold(id: String, xPx: Float, yPx: Float) = Unit
                        }).apply {
                            configure(80, false, false, false, 0xff83efd3.toInt(), 100)
                            setApps(icons, drawer)
                        }
                    }
                )
            }
        }
    }
}
