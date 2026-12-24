// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.nivoshell.penguinshell.ui.theme.TerminalThemes

/**
 * Appearance as plain `key = value` pairs, for profiles and the settings file.
 * Photos are never included. A value that fails its own check is dropped, so
 * an edited file can only choose among options that the screens already offer.
 */
internal object StudioStyle {
    private val hex = Regex("[0-9a-f]{6}")
    private val title = Regex("[\\p{L}\\p{N} _-]{1,18}")
    private val slot = Regex("(studio-[1-3])\\.(title|bg|ink|accent|sky)")

    private fun number(range: IntRange): (String) -> String? =
        { raw -> raw.toIntOrNull()?.takeIf { it in range }?.toString() }

    private val switch: (String) -> String? = { raw -> raw.takeIf { it == "on" || it == "off" } }

    private val checks: Map<String, (String) -> String?> = mapOf(
        "accent-source" to { raw -> raw.takeIf { v -> AccentMode.entries.any { it.token == v } } },
        "accent" to { raw -> raw.takeIf { v -> StudioAccent.entries.any { it.name == v } } },
        "accent-hue" to number(AccentTone.hues),
        "glass" to number(0..3),
        "glass-tone" to number(GlassTone.entries.indices),
        "background" to number(0..3),
        "background-pattern" to number(0..2),
        "background-blur" to number(0..32),
        "background-shade" to number(34..94),
        "background-motion" to switch,
        "mobile-background" to { raw ->
            raw.toIntOrNull()?.takeIf { it >= 0 && MobilePhoto.source(it, false) == it }?.toString()
        },
        "mobile-blur" to number(0..32),
        "mobile-shade" to number(0..90),
        "crt-strength" to number(CrtSettings.levels),
        "crt-speed" to number(CrtSettings.levels),
        "crt-on" to ::themes,
        "crt-off" to ::themes,
        "monitor" to switch,
        "pinned-themes" to ::themes
    )

    // An empty list is a real choice. It clears the previous one.
    private fun themes(raw: String): String? =
        raw.split(',').map(String::trim).filter { it in TerminalThemes.ids }.distinct().joinToString(",")

    fun ids(raw: String?): Set<String> = raw.orEmpty().split(',').filter(String::isNotEmpty).toSet()

    fun check(key: String, value: String): String? {
        val raw = value.trim()
        checks[key]?.let { return it(raw) }
        val part = slot.matchEntire(key)?.groupValues?.get(2) ?: return null
        return if (part == "title") raw.takeIf(title::matches) else raw.lowercase().takeIf(hex::matches)
    }

    fun clean(values: Map<String, String>): Map<String, String> = buildMap {
        for ((key, value) in values) check(key, value)?.let { put(key, it) }
    }

    fun color(raw: String?, fallback: Color): Color =
        raw?.takeIf(hex::matches)?.let { Color(0xff000000.toInt() or it.toInt(16)) } ?: fallback

    fun hex(color: Color): String = "%06x".format(java.util.Locale.ROOT, color.toArgb() and 0xffffff)

    /** A new installation. Pinned themes and personal colors are not appearance, they are your work. */
    val factory: Map<String, String> = mapOf(
        "accent-source" to AccentMode.Preset.token, "accent" to StudioAccent.Mint.name,
        "glass" to "2", "glass-tone" to GlassTone.Medium.ordinal.toString(), "background" to "0", "background-pattern" to "0", "background-blur" to "12",
        "background-shade" to "66", "background-motion" to "off", "mobile-background" to MobilePhoto.ANDROID.toString(),
        "mobile-blur" to "0", "mobile-shade" to "24", "crt-strength" to "2", "crt-speed" to "2",
        "crt-on" to "", "crt-off" to "", "monitor" to "off"
    )
}

internal fun Studio.style(): Map<String, String> = buildMap {
    fun flag(on: Boolean) = if (on) "on" else "off"
    put("accent-source", accentMode.token)
    put("accent", accent.name)
    put("accent-hue", accentHue.toString())
    put("glass", glassLevel.toString())
    put("glass-tone", glassTone.ordinal.toString())
    put("background", source.toString())
    put("background-pattern", pattern.toString())
    put("background-blur", blur.toString())
    put("background-shade", shade.toString())
    put("background-motion", flag(motion))
    put("mobile-background", mobileSource.toString())
    put("mobile-blur", mobileBlur.toString())
    put("mobile-shade", mobileShade.toString())
    put("crt-strength", crtStrength.toString())
    put("crt-speed", crtSpeed.toString())
    val crt = crtChoices()
    put("crt-on", crt.filterValues { it }.keys.sorted().joinToString(","))
    put("crt-off", crt.filterValues { !it }.keys.sorted().joinToString(","))
    put("monitor", flag(performanceMonitor))
    put("pinned-themes", pinned.sorted().joinToString(","))
    for (theme in slots) {
        put(theme.id + ".title", theme.displayName)
        put(theme.id + ".bg", StudioStyle.hex(theme.background))
        put(theme.id + ".ink", StudioStyle.hex(theme.foreground))
        put(theme.id + ".accent", StudioStyle.hex(theme.prompt))
        put(theme.id + ".sky", StudioStyle.hex(theme.palette[4]))
    }
}

/** Only the keys that are present change. A photo background needs a photo on this phone. */
internal suspend fun Studio.applyStyle(values: Map<String, String>) {
    val style = StudioStyle.clean(values)
    fun number(key: String, set: (Int) -> Unit) { style[key]?.toInt()?.let(set) }
    fun flag(key: String, set: (Boolean) -> Unit) { style[key]?.let { set(it == "on") } }
    val photo = style["background"] != "2" || hasPhoto()
    val mobilePhoto = style["mobile-background"] != MobilePhoto.OWN.toString() || hasMobilePhoto()

    style["accent"]?.let { selectAccent(StudioAccent.restore(it)) }
    number("accent-hue", ::customAccent)
    if (style["accent-source"] != null || style["accent"] != null)
        accentFrom(AccentMode.restore(style["accent-source"]))
    number("glass", ::glass)
    number("glass-tone") { tone(GlassTone.of(it)) }
    if (photo) number("background", ::background)
    number("background-pattern", ::design)
    number("background-blur", ::softness)
    number("background-shade", ::dim)
    flag("background-motion", ::animate)
    if (mobilePhoto) number("mobile-background", ::mobileWallpaper)
    number("mobile-blur", ::mobileSoftness)
    number("mobile-shade", ::mobileDim)
    number("crt-strength", ::adjustCrtStrength)
    number("crt-speed", ::adjustCrtSpeed)
    if ("crt-on" in style || "crt-off" in style) replaceCrt(
        StudioStyle.ids(style["crt-off"]).associateWith { false } + StudioStyle.ids(style["crt-on"]).associateWith { true }
    )
    flag("monitor", ::showPerformanceMonitor)
    style["pinned-themes"]?.let { replacePinned(StudioStyle.ids(it)) }
    for (theme in slots) {
        if (style.keys.none { it.startsWith(theme.id + ".") }) continue
        save(TerminalThemes.studio(theme.id, style[theme.id + ".title"] ?: theme.displayName,
            StudioStyle.color(style[theme.id + ".bg"], theme.background),
            StudioStyle.color(style[theme.id + ".ink"], theme.foreground),
            StudioStyle.color(style[theme.id + ".accent"], theme.prompt),
            StudioStyle.color(style[theme.id + ".sky"], theme.palette[4])))
    }
}
