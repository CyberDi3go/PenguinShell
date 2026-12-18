// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.desktop.Pocket
import org.nivoshell.penguinshell.ui.desktop.PocketLayout

/** Render the eight bands measured by packaging/PocketEdges.java, at native pixel density. */
class PocketSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = true
    )

    @Test fun physicalEdgesAndBackGesturesHaveIndependentBounds() {
        paparazzi.snapshot {
            Column(Modifier.fillMaxSize().background(Color.White)) {
                repeat(8) { row ->
                    val left = row % 2 == 0
                    val camera = if (row % 4 >= 2) 56 else 0
                    val bounds = PocketLayout.bounds(WindowInsets(0,0,0,0),
                        WindowInsets(camera,0,camera,0),WindowInsets(26,0,26,42),WindowInsets(90,0,90,42))
                    CompositionLocalProvider(LocalAnimationsEnabled provides false,
                        LocalLayoutDirection provides if (row in 2..5) LayoutDirection.Ltr else LayoutDirection.Rtl) {
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            Pocket(null,bounds,row < 4,left,0,Color(0xff8fe4d2),{},{},{},{},{})
                        }
                    }
                }
            }
        }
    }
}
