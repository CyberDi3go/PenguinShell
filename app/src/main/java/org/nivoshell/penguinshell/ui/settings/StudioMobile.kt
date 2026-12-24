// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.nivoshell.penguinshell.ui.mobile.CollisionSound
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.data.ConfigSchema
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme

private val mist = GlassInk.soft

@Composable
internal fun MobilePage(
    vm: TerminalViewModel, s: TerminalSettings, tab: StudioTab
) {
    when (tab) {
        StudioTab.Motion -> MotionCards(vm, s)
        StudioTab.Gestures -> Glass(StudioSection.Gestures) {
            SectionTitle("Gestos y accesos")
            Type("Qué hace cada gesto en un hueco del inicio. Toca uno para cambiarlo.", 14, mist)
            GestureOptions(s) { change -> vm.updateSettings(change) }
            Toggle("Botón del cajón de apps", s.mobileDrawerButton) { on -> vm.updateSettings { it.copy(mobileDrawerButton = on) } }
            Toggle("Botón de búsqueda", s.mobileSearchButton) { on -> vm.updateSettings { it.copy(mobileSearchButton = on) } }
        }
        StudioTab.Drawer -> Glass(StudioSection.Drawer) {
            MobileDrawerOptions(vm, s)
            Type("Para crear un grupo, mantén pulsada una app y elige «Poner en un grupo».", 13, mist)
        }
        StudioTab.Widgets -> Glass(StudioSection.Widgets) { MobileWidgetOptions() }
        else -> Unit
    }
}

@Composable
internal fun MobileIcons(vm: TerminalViewModel, s: TerminalSettings) {
    Glass(StudioSection.Icons) {
        var sizing by remember(s.mobileIconSize) { mutableStateOf<Int?>(null) }
        Sample(s, sizing)
        ValueSlider("Tamaño", s.mobileIconSize, " dp", ConfigSchema.MOBILE_ICON_SIZES, sizing, { sizing = it },
            hint = "Si falta espacio, se reducen todos por igual.") { size ->
            vm.updateSettings { it.copy(mobileIconSize = size) }
        }
        IconStyleOptions(s) { change -> vm.updateSettings(change) }
    }
}

@Composable
private fun Sample(s: TerminalSettings, sizing: Int? = null) = MobilePreview(s.mobileIconSize, s.mobileGravity, sizing,
    intensity = s.mobileIntensity, pauseOnSaver = s.mobilePauseOnSaver, reduceFps = s.mobileReduceFps,
    elasticity = s.mobileElasticity, lively = s.mobileLively)

/** Turning it on plays a short sample, so nobody has to go back to Home to hear it. */
@Composable
private fun SoundOption(on: Boolean, change: (Boolean) -> Unit) {
    val voice = remember { CollisionSound() }
    val scope = rememberCoroutineScope()
    DisposableEffect(voice) { onDispose { voice.release() } }
    Toggle("Sonidos de las bolitas", on, "Al tocar, coger, soltar y chocar, y al abrir el cajón. Siguen el volumen de Android.") { next ->
        change(next)
        if (next) scope.launch {
            for (cue in listOf(CollisionSound.Cue.TAP, CollisionSound.Cue.GRAB, CollisionSound.Cue.HIT, CollisionSound.Cue.DROP, CollisionSound.Cue.OPEN)) {
                voice.play(cue, if (cue == CollisionSound.Cue.HIT) .2f else 1f)
                delay(260)
            }
        }
    }
}

/** The two saved keys stay as they are, so older backups and commands keep working. */
internal enum class SaverMotion(val title: String, val pause: Boolean, val reduce: Boolean) {
    Same("Igual", false, false), Slow("Más lento", false, true), Still("Quietos", true, true);

    companion object {
        fun of(s: TerminalSettings) = if (s.mobilePauseOnSaver) Still else if (s.mobileReduceFps) Slow else Same
    }
}

@Composable
private fun MotionCards(vm: TerminalViewModel, s: TerminalSettings) {
    Glass(StudioSection.Motion) {
        Sample(s)
        MobileMotionStyle(vm, s)
        Type(when {
            !s.anim -> "Activa las animaciones en Aspecto, Pantalla, para que los iconos se muevan."
            !LocalAnimationsEnabled.current -> "Están quietos porque Android tiene las animaciones desactivadas."
            s.mobileGravity -> "Caen al inclinar el móvil y se detienen al apoyarlo."
            s.mobileLayout == "order" -> "Cada icono vuelve a su sitio con un muelle. En reposo no gasta batería."
            s.mobileLayout == "orbit" -> "Giran por carriles alrededor de la pantalla."
            else -> "Flotan despacio. Arrastra uno y suéltalo para lanzarlo."
        }, 13, mist)
        MobileMotionControls(vm, s)
        MotionSlider("Elasticidad", s.mobileElasticity, ConfigSchema.MOBILE_ELASTICITY,
            if (s.mobileElasticity == 0) "Rígidos." else "Cuánto rebotan y se aplastan al tocarlos y al chocar.") { amount ->
            vm.updateSettings { it.copy(mobileElasticity = amount) }
        }
    }
    Glass {
        SectionTitle("Sonido y vibración")
        SoundOption(s.mobileCollisionSound) { on -> vm.updateSettings { it.copy(mobileCollisionSound = on) } }
        Toggle("Vibración al chocar", s.mobileCollisionHaptics && s.haptic,
            if (s.haptic) "Más firme cuanto más fuerte es el golpe." else "Activa antes la vibración breve en General.") { on ->
            if (s.haptic) vm.updateSettings { it.copy(mobileCollisionHaptics = on) }
        }
    }
    Glass {
        SectionTitle("Conexiones")
        Type("Cómo se unen las bolitas cercanas, y con tu dedo al mantenerlo pulsado en un hueco.", 14, mist)
        ConnectionOptions(s) { change -> vm.updateSettings(change) }
    }
    Glass {
        SectionTitle("Fluidez y batería")
        Toggle("Máxima fluidez", s.mobileSmooth, if (s.mobileSmooth) "Hasta 120 FPS si tu pantalla lo permite." else "Hasta 60 FPS.") { on ->
            vm.updateSettings { it.copy(mobileSmooth = on) }
        }
        Type("Con ahorro de batería", 14, mist)
        val mode = SaverMotion.of(s)
        Segments(SaverMotion.entries.map { it.title }, mode.ordinal) { i ->
            val next = SaverMotion.entries[i]
            vm.updateSettings { it.copy(mobilePauseOnSaver = next.pause, mobileReduceFps = next.reduce) }
        }
        Type(when (mode) {
            SaverMotion.Same -> "Siguen a buen ritmo. Los efectos de luz se apagan."
            SaverMotion.Slow -> "Hasta 30 FPS al moverse y 15 al flotar."
            SaverMotion.Still -> "Los iconos se quedan quietos."
        }, 13, mist)
    }
    Glass {
        SectionTitle("Efectos")
        MobileEffects(vm, s)
    }
}
