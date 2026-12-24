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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

private val snow = GlassInk.text
private val mist = GlassInk.soft

/** A complete look with one tap: accent, glass, terminal theme, both backgrounds and icon style. */
internal enum class ReadyLook(
    val title: String, val theme: String, val accent: StudioAccent, val glass: Int, val tone: GlassTone,
    val scene: Int, val terminal: Int, val oneColor: Boolean = false, val simple: Boolean = false, val crt: Boolean = false
) {
    Penguin("Pingüino", "carbon", StudioAccent.Mint, 2, GlassTone.Medium, 0, 0),
    Polar("Polar", "frost", StudioAccent.Ice, 3, GlassTone.Clear, MobileScene.Orbit.source, 3),
    Dusk("Atardecer", "sunset", StudioAccent.Peach, 2, GlassTone.Medium, MobileScene.Dunes.source, 3),
    Aurora("Aurora", "abyss", StudioAccent.Lavender, 3, GlassTone.Clear, MobileScene.Aurora.source, 3),
    Forest("Niebla", "kelp", StudioAccent.Lime, 2, GlassTone.Clear, MobileScene.Mist.source, 3),
    Servers("Sala de servidores", "lagoon", StudioAccent.Cyan, 2, GlassTone.Medium, MobilePhoto.LINKED, 3, simple = true),
    Phosphor("Fósforo", "green-crt", StudioAccent.Lime, 1, GlassTone.Dense, 0, 0, oneColor = true, crt = true),
    Paper("Sobrio", "pencil", StudioAccent.Cloud, 0, GlassTone.Dense, 0, 0, oneColor = true);

    fun applyTo(s: TerminalSettings) =
        s.copy(themeId = theme, mobileTintIcons = oneColor, mobileMinimalIcons = simple)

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
internal fun LookPage(vm: TerminalViewModel, s: TerminalSettings, studio: Studio, tab: StudioTab) {
    when (tab) {
        StudioTab.Styles -> {
            val context = LocalContext.current.applicationContext
            val setup = remember(vm, studio) { LauncherSetup(context, vm, studio) }
            SetupActions(studio, setup) { busy, run ->
                Glass(StudioSection.Styles) {
                    SectionTitle("Estilos listos")
                    Type("Cambian a la vez el tema, el acento, el cristal, los fondos y los iconos. Puedes deshacerlo.", 14, mist)
                    LookGrid(ReadyLook.entries.firstOrNull { it.matches(s, studio) }, !busy) { look ->
                        run { setup.wear(look); "Estilo ${look.title} aplicado." }
                    }
                }
            }
        }
        StudioTab.Colors -> Glass(StudioSection.Menus) {
            SectionTitle("Color y cristal")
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
        StudioTab.Display -> Glass(StudioSection.Display) {
            val full = BuildConfig.FLAVOR == "full"
            SectionTitle("Pantalla y respuesta")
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
        else -> Unit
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
    Column(modifier.clip(shape).background(GlassInk.well)
        .border(if (chosen) 2.dp else 1.dp, if (chosen) accent else GlassInk.line, shape)
        .studioFocus(shape).hand(enabled).selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = pick)) {
        Box(Modifier.fillMaxWidth().height(92.dp).clearAndSetSemantics { }) {
            val scene = MobileScene.from(look.scene)
            if (scene != null) MobileScenery(scene)
            else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
                androidx.compose.ui.graphics.lerp(theme.background, accent, .34f), theme.background, theme.background))))
            Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val dots = if (look.oneColor) listOf(accent, accent.copy(alpha = .7f), accent.copy(alpha = .45f))
                    else listOf(accent, theme.prompt, theme.palette[4])
                for (dot in dots) Box(Modifier.size(15.dp).background(dot, CircleShape)
                    .border(1.dp, Color.White.copy(alpha = .35f), CircleShape))
            }
            Row(Modifier.align(Alignment.BottomStart).padding(9.dp)
                .background(theme.background.copy(alpha = if (look.glass == 0) 1f else .74f), RoundedCornerShape(11.dp))
                .border(1.dp, Color.White.copy(alpha = .2f), RoundedCornerShape(11.dp))
                .padding(horizontal = 9.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Type("❯", 13, theme.prompt, FontWeight.Bold, mono = true)
                Type("ssh", 13, theme.foreground, mono = true)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Type(look.title, 14, if (chosen) accent else snow, FontWeight.SemiBold, Modifier.weight(1f))
            if (chosen) CheckMark(accent)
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
                        Box(Modifier.size(48.dp).clip(CircleShape)
                            .semantics { contentDescription = option.label }
                            .studioFocus(CircleShape).hand().selectable(chosen, role = Role.RadioButton) { studio.selectAccent(option) }
                            .padding(3.dp).border(if (chosen) 2.dp else 1.dp, if (chosen) option.color else GlassInk.line, CircleShape)
                            .padding(5.dp).background(Brush.linearGradient(listOf(
                                androidx.compose.ui.graphics.lerp(option.color, Color.White, .3f), option.color)), CircleShape),
                            contentAlignment = Alignment.Center) {
                            if (chosen) CheckMark(GlassInk.night)
                        }
                    }
                }
            }
        }
    }
}
