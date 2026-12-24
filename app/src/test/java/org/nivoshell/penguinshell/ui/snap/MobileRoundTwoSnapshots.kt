// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.snap

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import org.junit.Rule
import org.junit.Test
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.mobile.FloatingHome
import org.nivoshell.penguinshell.ui.settings.*

/** Drawer with names, letters, groups, clock and shadows. Invented apps only. */
class MobileRoundTwoSnapshots {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar",
        showSystemUi = false, useDeviceResolution = false
    )

    private val accent = Color(0xff83efd3)
    private val names = listOf("Agenda", "Álbum", "Archivos", "Banco", "Brújula", "Calculadora", "Cámara", "Correo",
        "Diccionario", "Escáner de redes", "Fotos", "Grabadora", "Hojas de cálculo", "Internet", "Juegos", "Linterna",
        "Mapas", "Mensajes", "Música", "Notas", "Océano", "Podcast", "Radio", "Reloj", "Salud", "Servidores", "Tiempo",
        "Traductor", "Vídeo", "Wifi", "Zoom")
    private val apps = names.mapIndexed { i, name -> App(name, "org.example.demo$i") }
    private val colors = listOf(0xff2f7d6b, 0xff4b63b8, 0xff9a4d86, 0xff3c7fae, 0xff7a58b5, 0xffb06a30, 0xffb8505a, 0xff2a8ea3)
    private val icons: Map<String, Drawable> by lazy {
        apps.mapIndexed { i, app ->
            val image = Bitmap.createBitmap(168, 168, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = 82f }
            Canvas(image).apply {
                paint.color = colors[i * 5 % colors.size].toInt()
                drawCircle(84f, 84f, 84f, paint)
                paint.color = android.graphics.Color.WHITE
                drawText(app.label.take(1), 84f, 112f, paint)
            }
            app.packageName to BitmapDrawable(paparazzi.resources, image)
        }.toMap()
    }
    private val index = VisibleAppIndex(apps)
    private val groups = mapOf("trabajo" to apps.slice(listOf(7, 9, 17, 25)).map { it.packageName },
        "viajes" to apps.slice(listOf(16, 27, 4)).map { it.packageName })

    private fun scene(blurred: Boolean, content: @Composable BoxScope.() -> Unit) = paparazzi.snapshot {
        CompositionLocalProvider(LocalInspectionMode provides true, LocalAnimationsEnabled provides false, LocalFrost provides blurred) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Box(Modifier.fillMaxSize().then(if (blurred) Modifier.blur(16.dp) else Modifier)) { MobileScenery(MobileScene.Mist) }
                content()
            }
        }
    }

    @Test fun namedDrawer() = scene(true) {
        MobileNamedDrawer(index, groups, { icons.getValue(it.packageName) }, accent, false, true, false, { _, _ -> }, {}, {})
    }

    @Test fun groupPanel() = scene(true) {
        MobileGroupPanel("trabajo", index.favorites(groups.getValue("trabajo")), index, { icons.getValue(it.packageName) }, accent, false,
            { _, _ -> }, {}, { _, _ -> }, {}, {}, {})
    }

    @Test fun groupEditor() = scene(true) {
        MobileGroupPanel("trabajo", index.favorites(groups.getValue("trabajo")), index, { icons.getValue(it.packageName) }, accent, false,
            { _, _ -> }, {}, { _, _ -> }, {}, {}, {}, startEditing = true)
    }

    @Test fun groupPicker() = scene(true) {
        MobileGroupPicker(apps[7], groups, accent, false, {}, {}, {})
    }

    @Test fun appMenuWithShortcuts() = scene(true) {
        Box(Modifier.align(Alignment.Center)) {
            MobileActionCard("Correo", "org.example.demo7", null, icons.getValue("org.example.demo7"), true, accent, true, true, null,
                { 1f }, {}, {}, {}, {}, {}, {}, listOf("a" to "Escribir", "b" to "Buscar", "c" to "Recibidos"), {}, {})
        }
    }

    @Test fun searchOnGlass() = scene(true) {
        MobileQuickSearch(index, apps.take(2), { icons[it.packageName] }, accent, false, {}, {}, {}, start = "re")
    }

    @Test fun homeWithClockShadowAndGroups() = home(FirstTime.No)
    @Test fun firstSteps() = home(FirstTime.Yes)
    @Test fun ballDrawerWithLetter() = scene(false) {
        Balls(AppLetters.sorted(apps).take(22).associateTo(LinkedHashMap()) { it.packageName to icons.getValue(it.packageName) }, true) { setDrawerInset(28); setSpotlight(AppLetters(apps)['C']) }
        LetterRail(AppLetters(apps).all, accent, false, false, Modifier.align(Alignment.CenterEnd).padding(vertical = 36.dp)) {}
    }

    @Test fun ballDrawerPage() = ballPage()
    @Test fun ballDrawerPageOnANarrowPhone() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2316, xdpi = 450, ydpi = 450, density = Density.create(450)))
        ballPage()
    }

    private fun ballPage() = scene(false) {
        val screen = LocalConfiguration.current
        val page = drawerPage(screen.screenWidthDp, screen.screenHeightDp)
        Balls(AppLetters.sorted(apps).take(page).associateTo(LinkedHashMap()) { it.packageName to icons.getValue(it.packageName) }, true) {
            setDrawerCapacity(page)
            setDrawerInset(28)
        }
        LetterRail(AppLetters(apps).all, accent, false, false, Modifier.align(Alignment.CenterEnd).padding(vertical = 36.dp)) {}
        PageDots(4, 0, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) {}
    }

    @Test fun sheetsAboveTheKeyboard() = scene(true) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (height in listOf(300, 190)) Row(Modifier.height(height.dp)) {
                Box(Modifier.weight(1f)) {
                    MobileGroupPicker(apps[7], (1..9).associate { "grupo$it" to listOf(apps[it].packageName) }, accent, false, {}, {}, {})
                }
                Box(Modifier.weight(1f)) {
                    MobileGroupPanel("trabajo", index.favorites(groups.getValue("trabajo")), index, { icons.getValue(it.packageName) },
                        accent, false, { _, _ -> }, {}, { _, _ -> }, {}, {}, {}, startEditing = true)
                }
            }
        }
    }

    private enum class FirstTime { No, Yes }

    private fun home(first: FirstTime) = scene(false) {
        val entries = LinkedHashMap<String, Drawable>()
        if (first == FirstTime.No) for (app in apps.filterIndexed { i, _ -> i % 4 == 0 }) entries[app.packageName] = icons.getValue(app.packageName)
        val marks = mobileMarks(paparazzi.resources, 0xff83efd3.toInt())
        for (id in listOf("terminal", "debian", "wrench")) entries[id] = marks.getValue(id)
        if (first == FirstTime.No) for ((name, keys) in groups) entries["@group/$name"] = BitmapDrawable(paparazzi.resources,
            renderGroupBall(216, keys.map { (icons.getValue(it) as BitmapDrawable).bitmap }, accent))
        if (first == FirstTime.No) HomeClockFace("19:42", "jue, 24 dic", Modifier.padding(top = 60.dp))
        else FirstSteps("Desliza hacia arriba para ver tus apps", Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
        Balls(entries, false) { if (first == FirstTime.No) setCeiling(225f) }
    }

    @Composable private fun Balls(entries: LinkedHashMap<String, Drawable>, drawer: Boolean, set: FloatingHome.() -> Unit) {
        AndroidView({ context ->
            FloatingHome(context, object : FloatingHome.Listener {
                override fun onTap(id: String) = Unit
                override fun onHold(id: String, xPx: Float, yPx: Float) = Unit
            }).apply {
                setCalm(true)
                setDrawerCapacity(24)
                configure(80, false, false, false, 0xff83efd3.toInt(), 100)
                setApps(entries, drawer)
                set()
            }
        }, Modifier.fillMaxSize())
    }
}
