// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Insets
import android.view.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.ui.components.clearOfKeyboard
import org.nivoshell.penguinshell.ui.linux.LinuxSetupWizard
import org.nivoshell.penguinshell.ui.sysadmin.AdminForm
import org.nivoshell.penguinshell.ui.sysadmin.AdminInk
import org.nivoshell.penguinshell.ui.sysadmin.Field
import org.nivoshell.penguinshell.ui.sysadmin.Pill
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

/** Las ventanas con el teclado fuera: el bloque gris es el sitio que ocupa. */
class KeyboardSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2320, softButtons = false), theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false,
    )

    // El teclado llega después del primer fotograma, como en el móvil: por eso son varios.
    private fun shot(name: String, keyboard: Int, content: @Composable () -> Unit) {
        val root = ComposeView(paparazzi.context)
        root.setContent {
            val density = LocalDensity.current
            LaunchedEffect(Unit) {
                fun px(dp: Int) = with(density) { dp.dp.roundToPx() }
                root.rootView.dispatchApplyWindowInsets(WindowInsets.Builder()
                    .setInsets(WindowInsets.Type.statusBars(), Insets.of(0, px(40), 0, 0))
                    .setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, px(keyboard))).setVisible(WindowInsets.Type.ime(), true).build())
            }
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                content()
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(keyboard.dp).background(Color.DarkGray))
            }
        }
        paparazzi.gif(root, name, 0L, 500L, 10)
    }

    @Test fun cuentaDeDebian() = shot("cuenta", 372) {
        LinuxSetupWizard(TerminalThemes.byId("carbon"), "user", null, false, { _, _, _ -> }, {})
    }

    @Test fun cuentaDeDebianConPocoSitio() = shot("cuenta-poco-sitio", 560) {
        LinuxSetupWizard(TerminalThemes.byId("carbon"), "user", "Las contraseñas no coinciden.", false, { _, _, _ -> }, {})
    }

    @Test fun formularioLargo() = shot("formulario", 372) {
        val ink = AdminInk(TerminalThemes.byId("carbon"), Color(0xff79e2f2))
        Box(Modifier.fillMaxSize().clearOfKeyboard().padding(horizontal = 14.dp)) {
            AdminForm(foot = { Pill("Guardar", ink, Modifier.fillMaxWidth(), filled = true) {} }) {
                for (label in listOf("Nombre corto", "Dirección", "Usuario", "Grupo", "Otros puertos que vigilar", "Clave SSH")) Field(label, "", ink) {}
            }
        }
    }
}
