// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.overlay.MeterFace
import org.nivoshell.penguinshell.ui.overlay.DeviceMemory
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader

class PerformanceSnapshots {
    @get:Rule val paparazzi = Paparazzi(theme = "android:Theme.Material.NoActionBar", showSystemUi = false)

    @Test fun monitor() = paparazzi.snapshot {
        CompositionLocalProvider(LocalAnimationsEnabled provides false) {
            val sample = PerformanceReader.Sample(32.4f, 179f, 23f, 41f, DeviceMemory.from(5L shl 30, 12L shl 30))
            val history = listOf(10f, 31f, 28f, 47f, 65f, 19f, 8f, 75f, 65f, 32.4f)
            Column(Modifier.fillMaxSize().background(Color(0xff05090C)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MeterFace(sample, history, true)
                MeterFace(sample, history, false)
                MeterFace(sample.copy(deviceCpu = null, deviceCpuUnavailable = true), history, false)
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.65f)) {
                    MeterFace(sample.copy(cpuPercent = 245f), history + 245f, true)
                }
            }
        }
    }
}
