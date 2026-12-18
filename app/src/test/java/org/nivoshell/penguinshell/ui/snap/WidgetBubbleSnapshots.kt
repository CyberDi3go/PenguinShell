// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.settings.WidgetItem
import org.nivoshell.penguinshell.ui.settings.WidgetReading
import org.nivoshell.penguinshell.ui.settings.renderWidgetBall

/** Use the real bitmap renderer, with deterministic readings and no system services. */
class WidgetBubbleSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false
    )

    @Test fun circles() = paparazzi.snapshot {
        val examples = remember {
            listOf(
                WidgetReading(WidgetItem.Clock, "23:00", "jue 17 dic"),
                WidgetReading(WidgetItem.Ram, "6,6", detail = "de 10,3 GiB", level = .641f),
                WidgetReading(WidgetItem.PhoneCpu, "28 %"),
                WidgetReading(WidgetItem.LauncherRam, "184 MiB"),
                WidgetReading(WidgetItem.Cpu, "7,3 %"),
                WidgetReading(WidgetItem.Battery, "80 %", level = .8f),
                WidgetReading(WidgetItem.Temperature, "31,4 °C"),
                WidgetReading(WidgetItem.PhoneCpu, "N/D"),
                WidgetReading(WidgetItem.Clock, "11:59 PM", "miércoles 30 sept"),
                WidgetReading(WidgetItem.Previous), WidgetReading(WidgetItem.Play), WidgetReading(WidgetItem.Next)
            ).map { it.label to renderWidgetBall(240, it, Color(0xff9bf6e1)).asImageBitmap() }
        }
        Column(Modifier.fillMaxSize().background(Color(0xff1a494d)).padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (size in listOf(80, 52, 28)) {
                examples.chunked(4).forEach { group ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((label, bitmap) in group) Image(bitmap, label, Modifier.size(size.dp))
                    }
                }
            }
        }
    }
}
