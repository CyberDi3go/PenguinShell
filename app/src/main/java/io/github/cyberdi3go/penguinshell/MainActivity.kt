/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.cyberdi3go.penguinshell

import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.cyberdi3go.penguinshell.ui.TerminalApp
import io.github.cyberdi3go.penguinshell.ui.TerminalViewModel
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val terminal: TerminalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
 // registro local de fallos (`crashlog`), solo en el almacenamiento privado.
        runCatching {
            val v = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
            io.github.cyberdi3go.penguinshell.core.CrashLog.install(filesDir, v)
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
 // El fondo llega hasta arriba del todo incluso con cámara frontal.
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val coldStart = savedInstanceState == null
        setContent {
            TerminalApp(terminal)
        }
 // primer dibujo = fin del arranque en frío (medido aquí, visible en `doctor`).
        if (coldStart) {
            val decor = window.decorView
            decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    decor.post {
                        io.github.cyberdi3go.penguinshell.core.StartupTrace.mark(
                            android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis(),
                        )
                    }
                    return true
                }
            })
        }
        applySystemBars()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                terminal.settings
                    .map { it.hideNavBar to isLightTheme(it.themeId) }
                    .distinctUntilChanged()
                    .collect { (hideNavBar, lightBg) ->
                        applySystemBars(hideNavBar = hideNavBar, lightBackground = lightBg)
                    }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        applySystemBars()
 // la línea conserva el foco; sin esto el sistema reabre el IME al volver de una app.
        hideSoftInputOnReturn()
        refreshInsetsOnResume()
    }

 /**
 * al volver al primer plano (desbloquear) el inset IME a veces no vuelve a 0.
 * Pedimos un recálculo; si queda altura de IME sin que el teclado esté visible, se pide otra vez
 * tras el layout. La UI no reserva ese residuo ([BottomInsetPolicy.effectiveImeBottom]).
 */
    private fun refreshInsetsOnResume() {
        val decor = window.decorView
        androidx.core.view.ViewCompat.requestApplyInsets(decor)
        val insets = androidx.core.view.ViewCompat.getRootWindowInsets(decor) ?: return
        val visible = insets.isVisible(WindowInsetsCompat.Type.ime())
        val bottom = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        if (io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.effectiveImeBottom(visible, bottom) == 0 && bottom > 0) {
            decor.post { androidx.core.view.ViewCompat.requestApplyInsets(decor) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

 /**
 * Aplica la visibilidad de las barras del sistema según `hideNavBar`:
 * - `true` (por defecto): oculta tanto la barra de estado como la barra inferior de
 * navegación/gestos con `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`.
 * - `false`: oculta solo la barra de estado y muestra la barra inferior de navegación.
 * Controlado directamente por `hideNavBar`, sin depender de `navigation_mode`.
 */
    private fun applySystemBars(
        hideNavBar: Boolean = terminal.settings.value.hideNavBar,
        lightBackground: Boolean = isLightTheme(terminal.settings.value.themeId),
    ) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightNavigationBars = lightBackground
        if (hideNavBar) {
            controller.hide(
                WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.navigationBars(),
            )
        } else {
            controller.hide(WindowInsetsCompat.Type.statusBars())
            controller.show(WindowInsetsCompat.Type.navigationBars())
        }
    }

    private fun isLightTheme(themeId: String): Boolean =
        TerminalThemes.byId(themeId).background.luminance() > 0.5f

 /** Pulsar Home con el launcher ya abierto: volver a la terminal. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
 // Home con el launcher ya abierto (singleTask): ocultar el teclado, igual que al volver de una app.
        hideSoftInputOnReturn()
        if (intent.hasCategory(Intent.CATEGORY_HOME)) terminal.onHomePressed()
    }

    private fun hideSoftInputOnReturn() {
        if (!io.github.cyberdi3go.penguinshell.ui.terminal.SoftKeyboardPolicy.shouldHideOnReturn()) return
        val view = currentFocus ?: window.decorView
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
