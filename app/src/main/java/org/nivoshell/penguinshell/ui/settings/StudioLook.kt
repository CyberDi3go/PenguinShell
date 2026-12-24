// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

private val snow = GlassInk.text
private val mist = GlassInk.soft

/** A complete look with one tap: accent, glass, terminal theme, both backgrounds and icon style. */
internal enum class ReadyLook(
    val title: String, val theme: String, val accent: StudioAccent, val glass: Int, val tone: GlassTone,
    val scene: Int, val terminal: Int, val oneColor: Boolean = false, val crt: Boolean = false
) {
    Penguin("Pingüino", "carbon", StudioAccent.Mint, 2, GlassTone.Medium, MobilePhoto.ANDROID, 0),
    Polar("Polar", "frost", StudioAccent.Ice, 3, GlassTone.Clear, MobileScene.Orbit.source, 3),
    Dusk("Atardecer", "sunset", StudioAccent.Peach, 2, GlassTone.Medium, MobileScene.Dunes.source, 3),
    Aurora("Aurora", "abyss", StudioAccent.Lavender, 3, GlassTone.Clear, MobileScene.Aurora.source, 3),
    Forest("Niebla", "kelp", StudioAccent.Lime, 2, GlassTone.Clear, MobileScene.Mist.source, 3),
    Servers("Sala de servidores", "lagoon", StudioAccent.Cyan, 2, GlassTone.Medium, MobilePhoto.LINKED, 3),
    Phosphor("Fósforo", "green-crt", StudioAccent.Lime, 1, GlassTone.Dense, 0, 0, oneColor = true, crt = true),
    Paper("Sobrio", "pencil", StudioAccent.Cloud, 0, GlassTone.Dense, 0, 0);

    fun applyTo(s: TerminalSettings) =
        s.copy(themeId = theme, mobileTintIcons = oneColor, mobileMinimalIcons = false)

    fun applyTo(studio: Studio) {
        studio.selectAccent(accent)
        studio.glass(glass)
        studio.tone(tone)
        studio.mobileWallpaper(scene)
        studio.background(terminal)
        studio.enableCrt(theme, crt)
    }

    fun matches(s: TerminalSettings, studio: Studio) = applyTo(s) == s &&
        studio.accentMode == AccentMode.Preset && studio.accent == accent && studio.glassLevel == glass &&
        studio.glassTone == tone && studio.mobileSource == scene && studio.source == terminal && studio.crtEnabled(theme) == crt
}

@Composable
internal fun LookPage(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, theme: TerminalTheme, image: ImageBitmap?, tab: StudioTab
) {
    when (tab) {
        StudioTab.Styles -> {
            val context = LocalContext.current.applicationContext
            val setup = remember(vm, studio) { LauncherSetup(context, vm, studio) }
            SetupActions(studio, setup) { busy, run ->
                Glass(StudioSection.Styles) {
                    SectionTitle("Estilos listos")
                    Type("Cambian a la vez el tema, el acento, el cristal y los fondos. Puedes deshacerlo.", 14, mist)
                    LookGrid(ReadyLook.entries.firstOrNull { it.matches(s, studio) }, !busy) { look ->
                        run { setup.wear(look); "Estilo ${look.title} aplicado." }
                    }
                }
            }
        }
        StudioTab.Colors -> Glass(StudioSection.Menus) {
            SectionTitle("Menús y controles")
            AccentPicker(studio)
            if (Build.VERSION.SDK_INT >= 31) {
                Type("Desenfoque del fondo", 14, mist)
                Segments(listOf("Sin", "Suave", "Medio", "Fuerte"), studio.glassLevel, studio::glass)
            }
            Type("Transparencia de los paneles", 14, mist)
            Segments(GlassTone.entries.map { it.title }, studio.glassTone.ordinal) { studio.tone(GlassTone.entries[it]) }
            Type(if (studio.glassLevel > 0 || Build.VERSION.SDK_INT < 31) "Densa se lee mejor sobre fotos. Clara deja ver más el fondo."
                else "Sin desenfoque, los paneles son opacos y gastan menos.", 13, mist)
        }
        StudioTab.Backdrop -> {
            if (BuildConfig.FLAVOR == "full") Glass(StudioSection.Wallpaper) { MobileWallpaper(studio, theme, image) }
            TerminalBackground(studio, theme, s, image)
        }
        StudioTab.Icons -> MobileIcons(vm, s)
        StudioTab.Themes -> {
            val focus = LocalFocusManager.current
            TerminalLook(vm, s, studio, theme, image) { next ->
                vm.updateSettings { it.copy(themeId = next.id) }
                focus.clearFocus()
            }
        }
        else -> Unit
    }
}

/** What the whole launcher shares and is not about looks. */
@Composable
internal fun GeneralPage(vm: TerminalViewModel, s: TerminalSettings, studio: Studio) {
    Glass(StudioSection.Display) {
        val full = BuildConfig.FLAVOR == "full"
        Toggle("Animaciones", s.anim) { on -> vm.updateSettings { it.copy(anim = on) } }
        Toggle("Vibración breve", s.haptic, "Un toque suave al tocar y al mantener pulsado.") { on ->
            vm.updateSettings { it.copy(haptic = on) }
        }
        if (full) Toggle("Barra de estado de Android", s.mobileStatusBar,
            if (s.mobileStatusBar) "Se ve la hora, la señal y la batería." else "Los iconos llegan al borde superior y rodean la cámara.") { on ->
            vm.updateSettings { it.copy(mobileStatusBar = on) }
        }
        Toggle("Barra de navegación de Android", !s.hideNavBar,
            if (s.hideNavBar) "Desliza desde el borde para verla unos instantes." else null) { visible -> vm.setHideNavBar(!visible) }
        if (full) Toggle("Rotación automática", s.mobileAutoRotate, "En el inicio táctil.") { on ->
            vm.updateSettings { it.copy(mobileAutoRotate = on) }
        }
        MonitorSwitch(studio)
    }
}

@Composable
internal fun MonitorSwitch(studio: Studio, touched: () -> Unit = {}) {
    Toggle("Monitor de rendimiento", studio.performanceMonitor, "CPU y RAM en un panel que puedes mover y plegar.") { on ->
        touched()
        studio.showPerformanceMonitor(on)
    }
    if (studio.performanceMonitor)
        Type("El 100 % es un núcleo. N/D indica que Android no da ese dato. Debian no se suma.", 13, mist)
}

@Composable
internal fun LookGrid(current: ReadyLook?, enabled: Boolean, pick: (ReadyLook) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when { maxWidth >= (150 * scale * 4).dp -> 4; maxWidth >= (132 * scale * 2).dp -> 2; else -> 1 }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ReadyLook.entries.chunked(columns).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (look in group) LookTile(look, look == current, enabled, Modifier.weight(1f)) { pick(look) }
                }
            }
        }
    }
}

@Composable
private fun LookTile(look: ReadyLook, chosen: Boolean, enabled: Boolean, modifier: Modifier, pick: () -> Unit) {
    val accent = look.accent.color
    val theme = remember(look) { TerminalThemes.byId(look.theme) }
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.pressBounce(enabled, .035f).clip(shape).background(GlassInk.well)
        .border(1.5.dp, if (chosen) GlassInk.text else Color.Transparent, shape)
        .studioFocus(shape).hand(enabled).selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = pick)) {
        Box(Modifier.fillMaxWidth().height(84.dp).clearAndSetSemantics { }) {
            val scene = MobileScene.from(look.scene)
            if (scene != null) MobileScenery(scene)
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
                androidx.compose.ui.graphics.lerp(theme.background, accent, .34f), theme.background, theme.background))))
            Box(Modifier.align(Alignment.BottomStart).padding(12.dp).size(12.dp).background(accent, CircleShape))
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Type(look.title, 14, if (chosen) snow else mist, FontWeight.Medium, Modifier.weight(1f))
        }
    }
}

@Composable
private fun AccentPicker(studio: Studio) {
    val accent = LocalTint.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Type("Color de acento", 15, snow, FontWeight.Medium, Modifier.weight(1f))
        Type(studio.accentLabel, 14, accent, FontWeight.SemiBold)
    }
    val modes = if (studio.systemAccent == null) listOf(AccentMode.Preset, AccentMode.Custom) else AccentMode.entries
    val names = mapOf(AccentMode.Preset to "Muestras", AccentMode.System to "Sistema", AccentMode.Custom to "Propio")
    Segments(modes.map(names::getValue), modes.indexOf(studio.accentMode).coerceAtLeast(0)) { studio.accentFrom(modes[it]) }
    when (studio.accentMode) {
        AccentMode.Preset -> AccentSwatches(studio)
        AccentMode.System -> Type("Sigue los colores que Android saca de tu fondo de pantalla.", 13, mist)
        AccentMode.Custom -> {
            var draft by remember(studio.accentHue) { mutableStateOf<Int?>(null) }
            val hue = draft ?: studio.accentHue
            Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(12.dp)
                .background(Brush.horizontalGradient((0..6).map { AccentTone.custom((it * 60).coerceAtMost(359)) }), CircleShape))
            CompositionLocalProvider(LocalTint provides AccentTone.custom(hue)) {
                MobileSlider("Tono del acento", hue, "°", AccentTone.hues, draft, { draft = it }, save = studio::customAccent)
            }
            Type("El brillo se ajusta solo para que los textos se lean.", 13, mist)
        }
    }
}

@Composable
private fun AccentSwatches(studio: Studio) {
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val columns = when { maxWidth >= 576.dp -> 12; maxWidth >= 288.dp -> 6; maxWidth >= 144.dp -> 3; else -> 2 }
        Column {
            StudioAccent.entries.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    group.forEach { option ->
                        val chosen = studio.accent == option
                        Box(Modifier.size(48.dp).pressBounce(depth = .12f).clip(CircleShape)
                            .semantics { contentDescription = option.label }
                            .studioFocus(CircleShape).hand().selectable(chosen, role = Role.RadioButton) { studio.selectAccent(option) }
                            .padding(3.dp).border(1.5.dp, if (chosen) option.color else Color.Transparent, CircleShape)
                            .padding(5.dp).background(option.color, CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (chosen) CheckMark(GlassInk.night)
                        }
                    }
                }
            }
        }
    }
}
