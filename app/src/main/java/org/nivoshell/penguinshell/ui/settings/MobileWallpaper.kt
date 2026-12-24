// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import kotlin.math.roundToInt

private val hint = Color(0xffbbc7dc)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MobileWallpaper(studio: Studio, theme: TerminalTheme, image: ImageBitmap? = null) {
    val scope = rememberCoroutineScope()
    val source = studio.mobileSource
    val hasCopy by produceState<Boolean?>(null, studio, studio.mobileRevision) {
        value = studio.hasMobilePhoto()
    }
    var pending by remember { mutableStateOf<String?>(null) }
    var confirm by remember(source, studio.mobileRevision) { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            pending = "Guardando foto…"
            try {
                if (!studio.importMobilePhoto(uri)) {
                    error = "No se pudo leer la foto. Prueba con un JPEG o PNG de hasta 16 MiB."
                }
            } finally { pending = null }
        }
    }
    fun choosePhoto() {
        error = null
        val unavailable = "No se pudo abrir el selector de fotos de Android."
        try {
            picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        } catch (_: ActivityNotFoundException) {
            error = unavailable
        } catch (_: SecurityException) {
            error = unavailable
        }
    }

    SectionTitle("Fondo de Móvil")
    Segments(listOf("Negro", "Terminal", "Foto"), source) { next ->
        if (pending == null) {
            error = null
            confirm = false
            if (next != MobilePhoto.OWN) studio.mobileWallpaper(next)
            else scope.launch {
                if (hasCopy ?: studio.hasMobilePhoto()) studio.mobileWallpaper(MobilePhoto.OWN)
                else choosePhoto()
            }
        }
    }
    SceneChoices(source, pending == null) { scene ->
        error = null
        confirm = false
        studio.mobileWallpaper(scene.source)
    }
    WallpaperSample(studio, theme, image, hasCopy == true)
    (error ?: pending)?.let { message ->
        Type(message, 13, if (error == null) hint else Color(0xffffb3ac),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (pending == null && (hasCopy == true || source == MobilePhoto.OWN)) {
        if (confirm) {
            Type("¿Eliminar la copia de Móvil? La foto original se conserva.", 14, hint,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (confirm) {
                Chip("Cancelar") { confirm = false }
                Chip("Eliminar copia") {
                    scope.launch {
                        pending = "Eliminando copia…"
                        error = null
                        try {
                            studio.removeMobilePhoto()
                            if (studio.hasMobilePhoto()) error = "No se pudo eliminar la copia."
                        } finally {
                            pending = null
                            confirm = false
                        }
                    }
                }
            } else {
                if (source == MobilePhoto.OWN) Chip("Cambiar foto", click = ::choosePhoto)
                Chip("Eliminar copia…") { confirm = true }
            }
        }
    }
}

/** Use the actual scenes instead of storing a second set of thumbnail assets. */
@Composable
private fun SceneChoices(source: Int, enabled: Boolean, choose: (MobileScene) -> Unit) {
    val accent = LocalTint.current
    val shape = RoundedCornerShape(14.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minimum = (59f * LocalDensity.current.fontScale.coerceAtLeast(1f)).dp
        val columns = when {
            maxWidth >= minimum * 4 + 24.dp -> 4
            maxWidth >= minimum * 2 + 8.dp -> 2
            else -> 1
        }
        Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MobileScene.entries.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (scene in group) {
                        val selected = source == scene.source
                        Column(
                            Modifier.weight(1f).clip(shape).background(GlassInk.well)
                                .border(if (selected) 2.dp else 1.dp,
                                    if (selected) accent else Color.White.copy(alpha = .14f), shape)
                                .studioFocus(shape)
                                .selectable(selected, enabled = enabled, role = Role.RadioButton) { choose(scene) },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(Modifier.fillMaxWidth().height(56.dp)) { MobileScenery(scene) }
                            Type(scene.title, 13, if (selected) accent else hint, FontWeight.Medium,
                                Modifier.padding(vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WallpaperSample(studio: Studio, theme: TerminalTheme, image: ImageBitmap?, hasCopy: Boolean) {
    val source = studio.mobileSource
    val scene = MobileScene.from(source)
    var blur by remember(studio.mobileRevision, source) { mutableStateOf<Int?>(null) }
    var shade by remember(studio.mobileRevision, source) { mutableStateOf<Int?>(null) }
    val viewport = LocalWindowInfo.current.containerSize
    val ratio = if (viewport.height > 0) viewport.width.toFloat() / viewport.height else .5f
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val width = minOf(maxWidth, (164f * ratio).coerceIn(80f, 182f).dp)
        val stacked = maxWidth - width < (144f * scale + 14f).dp
        @Composable fun Preview() {
            val shape = RoundedCornerShape(16.dp)
            val density = LocalDensity.current
            // Scale the linked terminal blur with the preview. Keep the icons sharp.
            val zoom = if (viewport.width > 0) with(density) { width.toPx() } / viewport.width else .3f
            val reduced = remember(density, zoom) { Density(density.density * zoom.coerceIn(.1f, 1f)) }
            Box(Modifier.width(width).aspectRatio(ratio.coerceIn(.46f, 2.2f))
                .clip(shape).background(Color.Black).border(1.dp, Color.White.copy(alpha = .17f), shape)) {
                CompositionLocalProvider(LocalDensity provides reduced) {
                    MobileBackdrop(studio, theme, image, blur ?: studio.mobileBlur, shade ?: studio.mobileShade)
                }
                SampleMarks()
            }
        }
        @Composable fun Options() {
            if (source == MobilePhoto.OWN) {
                ValueSlider("Desenfoque", studio.mobileBlur, "", 0..32, blur, { blur = it }, save = studio::mobileSoftness)
                ValueSlider("Oscuridad", studio.mobileShade, " %", 0..90, shade, { shade = it }, save = studio::mobileDim)
            } else {
                Type(when {
                    scene != null -> scene.detail
                    source == MobilePhoto.LINKED -> "Se actualiza cuando cambias el fondo de la terminal."
                    hasCopy -> "Tu foto sigue guardada. Pulsa Foto para volver a usarla."
                    else -> "El negro se mantiene aunque cambies de tema."
                }, 14, hint)
            }
        }
        if (stacked) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Preview()
                Spacer(Modifier.height(12.dp))
                Options()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Preview()
                Column(Modifier.weight(1f)) { Options() }
            }
        }
    }
}

@Composable
private fun SampleMarks() {
    val resources = LocalContext.current.resources
    val accent = LocalTint.current
    val icons = remember(resources, accent) { mobileMarks(resources, accent.toArgb()) }
    Canvas(Modifier.fillMaxSize()) {
        val r = (size.minDimension * .105f).roundToInt()
        drawIntoCanvas { canvas ->
            fun badge(key: String, u: Float, v: Float) {
                val x = (u * size.width).roundToInt()
                val y = (v * size.height).roundToInt()
                val mark = icons.getValue(key)
                mark.setBounds(x - r, y - r, x + r, y + r)
                mark.draw(canvas.nativeCanvas)
            }
            badge("terminal", .28f, .22f)
            badge("debian", .73f, .49f)
            badge("wrench", .37f, .76f)
        }
    }
}
