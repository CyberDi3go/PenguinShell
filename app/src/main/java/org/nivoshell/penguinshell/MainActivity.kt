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
package org.nivoshell.penguinshell

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.luminance
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import org.nivoshell.penguinshell.ui.HomeNavigation
import org.nivoshell.penguinshell.ui.TerminalApp
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.flow.combine
import org.nivoshell.penguinshell.ui.desktop.DesktopPads
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val terminal: TerminalViewModel by viewModels()
    private val barRecovery = LauncherBarRecovery()
    private var restoringBars = false
    private val restoreBars = Runnable {
        restoringBars = false
        val decor = window.decorView
        if (decor.hasWindowFocus() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            // Read the current preferences, even if they changed during Back.
            val ime = ViewCompat.getRootWindowInsets(decor)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            hideRequestedBars(window, requestedBars(), ime)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Do not leave documents or terminal output in the system task switcher.
        // Foreground screenshots and trusted external displays keep working.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) setRecentsScreenshotEnabled(false)
 // registro local de fallos (`crashlog`), solo en el almacenamiento privado.
        runCatching {
            val v = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
            org.nivoshell.penguinshell.core.CrashLog.install(filesDir, v)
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
        // Observe at the content parent. Leave the Compose view's own insets
        // listener and IME animation callbacks intact and consume nothing.
        val content = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            if (barRecovery.onInsets(requestedBars(),
                    insets.isVisible(WindowInsetsCompat.Type.statusBars()),
                    insets.isVisible(WindowInsetsCompat.Type.navigationBars()),
                    insets.isVisible(WindowInsetsCompat.Type.ime()))) {
                requestBarRestore()
            }
            ViewCompat.onApplyWindowInsets(view, insets)
        }
 // primer dibujo = fin del arranque en frío (medido aquí, visible en `doctor`).
        if (coldStart) {
            val decor = window.decorView
            decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    decor.post {
                        org.nivoshell.penguinshell.core.StartupTrace.mark(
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
                combine(
                    terminal.settings.map { Triple(it.hideNavBar, isLightTheme(it.themeId), it.mobileStatusBar) }.distinctUntilChanged(),
                    snapshotFlow { terminal.desktopVisible to (terminal.mobileVisible || terminal.pendingMobileStart) },
                ) { (hideNavBar, light, showStatus), (desktop, mobile) ->
                    LauncherBars.forScreen(desktop, mobile, hideNavBar, light, showStatus)
                }
                    .distinctUntilChanged()
                    .collect { applySystemBars(it) }
            }
        }
    }

    // The controllers of the PC mode, whatever part of the screen has the focus.
    // Nothing is taken from Android while the desktop is not in sight.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = DesktopPads.key(event) || super.dispatchKeyEvent(event)
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        DesktopPads.motion(event) || super.dispatchGenericMotionEvent(event)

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
        if (org.nivoshell.penguinshell.core.BottomInsetPolicy.effectiveImeBottom(visible, bottom) == 0 && bottom > 0) {
            decor.post { androidx.core.view.ViewCompat.requestApplyInsets(decor) }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    override fun onPause() {
        window.decorView.removeCallbacks(restoreBars)
        restoringBars = false
        super.onPause()
    }

    internal fun requestBarRestore() {
        val decor = window.decorView
        if (!restoringBars && decor.isAttachedToWindow && requestedBars().hidesAny) {
            restoringBars = true
            decor.postOnAnimation(restoreBars)
        }
    }

    private fun requestedBars(): LauncherBars {
        val settings = terminal.settings.value
        return LauncherBars.forScreen(
            terminal.desktopVisible, terminal.mobileVisible || terminal.pendingMobileStart, settings.hideNavBar,
            isLightTheme(settings.themeId), settings.mobileStatusBar
        )
    }

    internal fun applyDialogBars(dialog: Window) = applySystemBars(requestedBars(), dialog)

    // Refresh on resume and focus changes, including return from the system uninstaller.
    private fun applySystemBars(bars: LauncherBars = requestedBars(), target: Window = window) {
        val controller = WindowCompat.getInsetsController(target, target.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.isAppearanceLightNavigationBars = bars.darkNavigationIcons
        controller.isAppearanceLightStatusBars = false
        if (bars.statusVisible) controller.show(WindowInsetsCompat.Type.statusBars())
        if (bars.navigationVisible) controller.show(WindowInsetsCompat.Type.navigationBars())
        val ime = ViewCompat.getRootWindowInsets(target.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        hideRequestedBars(target, bars, ime)
    }

    private fun hideRequestedBars(target: Window, bars: LauncherBars, ime: Boolean) {
        var types = 0
        if (!bars.statusVisible) types = types or WindowInsetsCompat.Type.statusBars()
        if (!bars.navigationVisible && !ime) types = types or WindowInsetsCompat.Type.navigationBars()
        if (types != 0) WindowCompat.getInsetsController(target, target.decorView).hide(types)
    }

    private fun isLightTheme(themeId: String): Boolean =
        TerminalThemes.byId(themeId).background.luminance() > 0.5f

    // singleTask delivers Home here. Resuming a task, rotating the device or
    // returning from an Android picker must keep the current surface.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!HomeNavigation.isHome(intent.action, intent.categories, intent.flags)) return
        hideSoftInputOnReturn()
        terminal.onHomePressed()
        requestBarRestore()
    }

    private fun hideSoftInputOnReturn() {
        if (!org.nivoshell.penguinshell.ui.terminal.SoftKeyboardPolicy.shouldHideOnReturn()) return
        val view = currentFocus ?: window.decorView
        getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            ?.hideSoftInputFromWindow(view.windowToken, 0)
    }
}
