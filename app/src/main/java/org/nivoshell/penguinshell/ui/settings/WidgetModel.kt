// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import kotlin.math.roundToInt
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader
import org.nivoshell.penguinshell.ui.overlay.meterNumber

// These group names are the existing per-installation preference keys.
internal enum class WidgetCard(val title: String) {
    Clock("Reloj y fecha"),
    Phone("CPU y RAM del móvil"),
    Launcher("CPU y RAM del launcher"),
    Power("Batería y temperatura"),
    Music("Controles de música"),
}

/** A reading can change while the body keeps its position, velocity and touch target. */
internal enum class WidgetItem(val group: WidgetCard, slug: String, val title: String) {
    Clock(WidgetCard.Clock, "clock", "Reloj"),
    Ram(WidgetCard.Phone, "ram", "RAM móvil"),
    PhoneCpu(WidgetCard.Phone, "phone-cpu", "CPU móvil"),
    Cpu(WidgetCard.Launcher, "cpu", "CPU launcher"),
    LauncherRam(WidgetCard.Launcher, "launcher-ram", "RAM launcher"),
    Battery(WidgetCard.Power, "battery", "Batería"),
    Temperature(WidgetCard.Power, "temperature", "Batería"),
    Previous(WidgetCard.Music, "previous", "Anterior"),
    Play(WidgetCard.Music, "play", "Reproducir o pausar"),
    Next(WidgetCard.Music, "next", "Siguiente");

    val id = "@widget/$slug"
}

internal data class WidgetReading(
    val item: WidgetItem,
    val value: String = "—",
    val caption: String = item.title,
    val detail: String? = null,
    val level: Float? = null,
) {
    val label: String get() = when (item) {
        WidgetItem.Clock -> "$value, $caption"
        WidgetItem.Ram -> if (detail == null) "RAM del móvil sin lectura" else "RAM usada del móvil, $value $detail"
        WidgetItem.PhoneCpu -> if (value == "N/D") "CPU del móvil no disponible" else "CPU del móvil, $value"
        WidgetItem.Cpu -> "CPU del launcher, $value, 100 % por núcleo"
        WidgetItem.LauncherRam -> "RAM del launcher, $value"
        WidgetItem.Temperature -> "Temperatura de la batería, $value"
        WidgetItem.Battery -> "$caption, $value"
        else -> item.title
    }
}

internal data class WidgetSelection(
    val cards: Set<WidgetCard> = emptySet(),
    val ids: List<Int> = emptyList(),
) {
    val empty get() = cards.isEmpty() && ids.isEmpty()

    // At most two hosted widgets. Keep the system widget IDs private to this
    // installation. Neither ID nor provider is ever interpreted as a shell command.
    val nextSlot get() = ids.size.takeIf { it < 2 }

    val items get() = WidgetItem.entries.filter { it.group in cards }
}

/** A rectangle whose diagonal fits within the glass, preserving every provider control. */
internal fun providerFrame(diameter: Int, providerWidth: Int, providerHeight: Int): Pair<Int, Int> {
    val w = providerWidth.coerceAtLeast(1).toDouble()
    val h = providerHeight.coerceAtLeast(1).toDouble()
    val scale = diameter * .94 / kotlin.math.hypot(w, h)
    return (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
}

internal object WidgetValues {
    fun battery(level: Int, scale: Int): Int? =
        if (scale > 0 && level in 0..scale) (level * 100.0 / scale).roundToInt() else null

    fun temperature(tenths: Int): String? =
        if (tenths in -500..1000) decimal(tenths) + " °C" else null

    fun resource(item: WidgetItem, sample: PerformanceReader.Sample?): WidgetReading = when (item) {
        WidgetItem.Ram -> {
            val ram = sample?.memory
            WidgetReading(item, ram?.used ?: "—", detail = ram?.let { "de ${it.size} GiB" },
                level = ram?.let { (it.fraction * 100).roundToInt() / 100f })
        }
        WidgetItem.PhoneCpu -> WidgetReading(item, when {
            sample?.deviceCpuUnavailable == true -> "N/D"
            sample?.deviceCpu == null -> "—"
            else -> meterNumber(sample.deviceCpu) + " %"
        })
        WidgetItem.Cpu -> WidgetReading(item,
            sample?.cpuPercent?.let { meterNumber(it) + " %" } ?: "—")
        WidgetItem.LauncherRam -> WidgetReading(item,
            sample?.rssMiB?.let { meterNumber(it) + " MiB" } ?: "—")
        else -> error("Not a performance widget")
    }

    private fun decimal(tenths: Int): String {
        val n = kotlin.math.abs(tenths)
        return (if (tenths < 0) "−" else "") + (n / 10) + "," + (n % 10)
    }
}
