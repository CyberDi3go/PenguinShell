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
import org.nivoshell.penguinshell.ui.mobile.Flow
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

    /** The menu over the wallpaper of Android, which an app can neither read nor blur. */
    @Test fun appMenuOverTheWallpaper() = scene(true) {
        WallpaperHaze(androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(1f) }, false, listOf(Color(0xffe08a5b), Color(0xff5b4a8a), Color(0xff2f6f8f)))
        Box(Modifier.align(Alignment.Center)) {
            MobileActionCard("Correo", "org.example.demo7", null, icons.getValue("org.example.demo7"), true, accent, true, true, null,
                { 1f }, {}, {}, {}, {}, {}, {}, listOf("a" to "Escribir", "b" to "Buscar", "c" to "Recibidos"), {}, {})
        }
    }

    @Test fun homeWithGroups() = home(FirstTime.No)
    @Test fun firstSteps() = home(FirstTime.Yes)
    @Test fun ballDrawerWithLetter() = stream(0f) { setSpotlight(AppLetters(apps)['C']) }
    @Test fun ballDrawer() = stream(0f)
    @Test fun ballDrawerOnTheWay() = stream(-170f)
    @Test fun ballDrawerOnANarrowPhone() {
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2316, xdpi = 450, ydpi = 450, density = Density.create(450)))
        stream(0f)
    }

    /** The drawer after two seconds of real physics, part of the way down. */
    private fun stream(moved: Float, set: FloatingHome.() -> Unit = {}) = scene(false) {
        Balls(AppLetters.sorted(apps).associateTo(LinkedHashMap()) {
            it.packageName to icons.getValue(it.packageName)
        }, true) {
            setDrawerInset(28)
            val flow = FloatingHome::class.java.getDeclaredField("drawer").apply { isAccessible = true }.get(this) as Flow
            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                for (i in 0 until 40) {
                    if (moved != 0f) flow.pullStream(moved / 40, 300f, 560f, false)
                    flow.step(1 / 60f, i / 60f, 0f, 0f, false)
                }
                invalidate()
            }
            set()
        }
        LetterRail(AppLetters(apps).all, accent, false, false, Modifier.align(Alignment.CenterEnd).padding(vertical = 36.dp), current = 'A') {}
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
        if (first == FirstTime.Yes) FirstSteps("Desliza hacia arriba para ver tus apps", Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
        Balls(entries, false) {}
    }

    @Composable private fun Balls(entries: LinkedHashMap<String, Drawable>, drawer: Boolean, set: FloatingHome.() -> Unit) {
        AndroidView({ context ->
            FloatingHome(context, object : FloatingHome.Listener {
                override fun onTap(id: String) = Unit
                override fun onHold(id: String, xPx: Float, yPx: Float) = Unit
            }).apply {
                setCalm(true)
                configure(80, false, false, false, 0xff83efd3.toInt(), 100)
                setApps(entries, drawer)
                set()
            }
        }, Modifier.fillMaxSize())
    }
}
