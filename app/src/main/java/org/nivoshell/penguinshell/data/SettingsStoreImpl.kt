/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import androidx.core.content.edit
import android.content.Context
import android.util.AtomicFile
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.NameRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import java.io.File

/**
 * Ajustes persistentes en un único archivo de texto legible (`filesDir/config`, formato
 * `clave = valor`, ver [ConfigParser]), escrito de forma atómica. Hilo seguro.
 *
 * - Primera vez en la 1.1.0: se migran los ajustes de SharedPreferences (1.0.x) al archivo.
 * - Una línea que esta versión no entiende se salta y el resto se conserva. Si no se puede leer
 * nada, valores por defecto. En los dos casos hay aviso en [consumeStartupWarnings] y el original
 * queda como `config.broken`.
 */
class SettingsStoreImpl(context: Context) : SettingsStore {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val file = AtomicFile(File(app.filesDir, CONFIG_FILE))
 // Estado compartido por proceso: si la UI crea otra instancia, ven el mismo archivo y el mismo flujo.
    private val lock: Any = LOCK
    private val warnings: MutableList<String> = WARNINGS

    private val _settings: MutableStateFlow<TerminalSettings> = synchronized(LOCK) {
        shared ?: MutableStateFlow(load()).also { shared = it }
    }
    override val settings: StateFlow<TerminalSettings> = _settings.asStateFlow()

    override fun update(transform: (TerminalSettings) -> TerminalSettings) {
        synchronized(lock) {
            val prev = _settings.value
            val proposed = transform(prev)
            var next = sanitize(proposed)
 // un host inválido se rechaza (aviso) y se conserva el valor válido anterior;
 // nunca se recorta ni se sustituye en silencio por «android».
            if (org.nivoshell.penguinshell.core.HostnameRule.normalize(proposed.host) == null) {
                if (proposed.host != prev.host) {
                    val why = org.nivoshell.penguinshell.core.HostnameRule.reject(
                        proposed.host.trim().lowercase(java.util.Locale.ROOT),
                    ) ?: "rejected"
                    warnings += "config: host: nombre no válido ($why; RFC 1123, 1-63). Se queda '${prev.host}'."
                }
                next = next.copy(host = prev.host)
            }
            if (next == _settings.value) return
            _settings.value = next
            save(next)
        }
    }

 /** Avisos del arranque (p. ej. configuración rota). Se devuelven una sola vez. */
    fun consumeStartupWarnings(): List<String> = synchronized(lock) {
        val out = warnings.toList()
        warnings.clear()
        out
    }

    private fun save(s: TerminalSettings) {
        val out = try { file.startWrite() } catch (_: Exception) { return }
        try {
            out.write(ConfigParser.render(s).toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (_: Exception) {
 // Se mantiene el valor en memoria aunque no se pueda persistir.
            file.failWrite(out)
        }
    }

    private fun load(): TerminalSettings {
        val base = file.baseFile
        if (!base.exists()) {
            val migrated = loadLegacyPrefs()
            prefs.edit { putBoolean(KEY_HAPTIC_V30, true); putBoolean(KEY_QUIET, true); putBoolean(KEY_RELIEF, true) } // instalación nueva: ya nace así
            save(migrated)
            return migrated
        }
        val stored = try {
            if (base.length() > ConfigParser.MAX_BYTES) null else ConfigParser.parseStored(file.readFully())
        } catch (_: Exception) {
            null
        }
        if (stored == null) {
            warnings += brokenWarning(keepOriginal())
            return sanitize(TerminalSettings())
        }
 // El archivo guardado no trae alias (viven en LocalStore); si los trajera, se ignoran aquí.
        val read = sanitize(stored.parsed.applyTo(TerminalSettings()))
        if (stored.skipped.isNotEmpty()) {
            warnings += skippedWarning(stored.skipped.first(), keepOriginal())
            // Written again without those lines, so the same warning does not return at every start.
            save(read)
        }
        return migrateRelief(migrateQuiet(migrateHaptic(read)))
    }

    private fun keepOriginal(): Boolean = try {
        file.baseFile.copyTo(File(app.filesDir, BROKEN_FILE), overwrite = true)
        true
    } catch (_: Exception) {
        false
    }

 /** `haptic` pasa a on por defecto; se migra una sola vez (ver [HapticMigration]). */
    private fun migrateHaptic(s: TerminalSettings): TerminalSettings {
        val (value, mark) = org.nivoshell.penguinshell.core.HapticMigration.apply(s.haptic, prefs.getBoolean(KEY_HAPTIC_V30, false))
        if (mark) {
            prefs.edit { putBoolean(KEY_HAPTIC_V30, true) }
            if (value != s.haptic) save(s.copy(haptic = value))
        }
        return s.copy(haptic = value)
    }

    /** The first 2.1.0 build saved its decorative defaults. Turn them off once and
     * keep every value that the user had changed. */
    private fun migrateQuiet(s: TerminalSettings): TerminalSettings {
        if (prefs.getBoolean(KEY_QUIET, false)) return s
        prefs.edit { putBoolean(KEY_QUIET, true) }
        return quiet(s).also { if (it != s) save(it) }
    }

    /** Build 52 was too plain. Bring the relief, the rebound and the connections back once. */
    private fun migrateRelief(s: TerminalSettings): TerminalSettings {
        if (prefs.getBoolean(KEY_RELIEF, false)) return s
        prefs.edit { putBoolean(KEY_RELIEF, true) }
        return relief(s).also { if (it != s) save(it) }
    }

    private fun loadLegacyPrefs(): TerminalSettings = try {
        sanitize(
            TerminalSettings(
                user = prefs.getString(KEY_USER, "user") ?: "user",
                host = prefs.getString(KEY_HOST, "android") ?: "android",
                themeId = prefs.getString(KEY_THEME, org.nivoshell.penguinshell.ui.theme.TerminalThemes.DEFAULT_ID) ?: org.nivoshell.penguinshell.ui.theme.TerminalThemes.DEFAULT_ID,
                fontSizeSp = prefs.getFloat(KEY_FONT, 15f),
                showClock = prefs.getBoolean(KEY_CLOCK, true),
                showBattery = prefs.getBoolean(KEY_BATTERY, true),
                showNotifications = prefs.getBoolean(KEY_NOTIF, false),
                favorites = parseFavs(prefs.getString(KEY_FAVS, null)),
            ),
        )
    } catch (_: Exception) {
 // Prefs corruptas (p. ej. tipo inesperado): arrancar con valores por defecto.
        sanitize(TerminalSettings())
    }

    companion object {
        private val LOCK = Any()
        private val WARNINGS = ArrayList<String>()
        @Volatile private var shared: MutableStateFlow<TerminalSettings>? = null

        private const val PREFS = "terminal_settings"
        const val CONFIG_FILE = "config"
        const val BROKEN_FILE = "config.broken"
        private const val KEY_QUIET = "mobile_quiet_v210"

        internal fun quiet(s: TerminalSettings) = s.copy(
            mobileElasticity = if (s.mobileElasticity == 80) 35 else s.mobileElasticity,
            mobileMinimalIcons = false,
            mobileFieldGestures = false, mobileLinks = false, mobileMotionLight = false, mobileShadow = false
        )

        private const val KEY_RELIEF = "mobile_relief_v210"

        /** Everything that build 52 turned off by itself. What it never touched keeps the user's choice. */
        internal fun relief(s: TerminalSettings) = s.copy(
            mobileElasticity = if (s.mobileElasticity == 35) 50 else s.mobileElasticity,
            mobileShadow = true, mobileLinks = true, mobileFieldGestures = true, mobileCollisionHaptics = true,
            // The double tap did nothing until now.
            mobileDoubleTap = if (s.mobileDoubleTap == "none") "reach" else s.mobileDoubleTap
        )

        private const val KEY_USER = "user"
        private const val KEY_HOST = "host"
        private const val KEY_THEME = "theme"
        private const val KEY_FONT = "font"
        private const val KEY_CLOCK = "show_clock"
        private const val KEY_BATTERY = "show_battery"
        private const val KEY_NOTIF = "show_notifications"
        private const val KEY_FAVS = "favorites"
        private const val KEY_HAPTIC_V30 = "haptic_default_on_v30"
        const val MAX_FAVS = 50

        fun skippedWarning(first: String, kept: Boolean): String =
            "config: hay ajustes que esta versión no entiende ($first). El resto se conserva" +
                (if (kept) "; el original queda en $BROKEN_FILE." else ".")

        fun brokenWarning(kept: Boolean): String =
            "config: el fichero de configuración está dañado. Se empieza con los valores iniciales" +
                (if (kept) "; el original queda en $BROKEN_FILE." else ".")

        fun parseFavs(json: String?): List<String> = try {
            if (json == null) emptyList() else {
                val a = JSONArray(json)
                (0 until a.length()).map { a.optString(it) }
            }
        } catch (_: Exception) {
            emptyList()
        }

 /** Temas que acepta el motor (la misma lista que pinta la UI, 3 clásicos + 6 OLED). */
        val THEMES: Set<String> = org.nivoshell.penguinshell.ui.theme.TerminalThemes.ids.toCollection(LinkedHashSet())

 /** Ids antiguos → nuevos (renombrados → su nombre nuevo; retirados → tema por defecto). Nunca se muestran. */
        val LEGACY_THEMES: Map<String, String> = org.nivoshell.penguinshell.ui.theme.TerminalThemes.LEGACY_IDS

 /** Id canónico en inglés, o null si no es un tema conocido. */
        fun normalizeTheme(id: String?): String? {
            val k = id?.trim()?.lowercase() ?: return null
            return (LEGACY_THEMES[k] ?: k).takeIf { it in THEMES }
        }
 /** 1.2.2: paleta de colores del prompt (`user@host`). "default" = verde en minimo y tema en el resto. */
        val PROMPT_COLORS = listOf("default", "green", "white", "cyan", "amber", "blue", "magenta", "red")

 /** Límites defensivos: nada de valores enormes, NaN o vacíos que rompan el prompt. */
        fun sanitize(s: TerminalSettings): TerminalSettings = s.copy(
            user = s.user.trim().take(32).let { if (NameRules.isValid(it)) it else "user" },
 // la misma HostnameRule que `set hostname` (sin recortar). Si no vale,
 // DEFAULT (el aviso y conservar el anterior se hacen en [update] y al importar).
            host = org.nivoshell.penguinshell.core.HostnameRule.normalize(s.host) ?: org.nivoshell.penguinshell.core.HostnameRule.DEFAULT,
            themeId = normalizeTheme(s.themeId) ?: org.nivoshell.penguinshell.ui.theme.TerminalThemes.DEFAULT_ID,
            fontSizeSp = s.fontSizeSp.let { if (it.isFinite()) it.coerceIn(ConfigSchema.MIN_FONT, ConfigSchema.MAX_FONT) else 15f },
            favorites = s.favorites.map { it.trim().replace('\n', ' ').replace('\r', ' ').take(200) }
                .filter { it.isNotEmpty() }.distinct().take(MAX_FAVS),
            promptStyle = if (s.promptStyle in ConfigSchema.PROMPTS) s.promptStyle else "largo",
            showNotifications = false, // 1.1.0: sin lector de notificaciones
            promptColor = s.promptColor.trim().lowercase().takeIf { it in PROMPT_COLORS } ?: "default",
            scrollback = s.scrollback.coerceIn(ConfigSchema.MIN_SCROLLBACK, ConfigSchema.MAX_SCROLLBACK),
            mobileIntensity = s.mobileIntensity.coerceIn(ConfigSchema.MOBILE_INTENSITIES),
            mobileShakeSensitivity = s.mobileShakeSensitivity.coerceIn(ConfigSchema.SHAKE_SENSITIVITY),
            mobileElasticity = s.mobileElasticity.coerceIn(ConfigSchema.MOBILE_ELASTICITY),
            mobileLayout = s.mobileLayout.takeIf { it in ConfigSchema.MOBILE_LAYOUTS } ?: "free",
            mobileLinkStyle = s.mobileLinkStyle.takeIf { it in ConfigSchema.MOBILE_LINK_STYLES } ?: "line",
            mobileIconSize = s.mobileIconSize.coerceIn(ConfigSchema.MOBILE_ICON_SIZES),
            gestureDoubleTap = "none",
            gestureLongPress = s.gestureLongPress.let { if (it == "palette") "copy" else it }.takeIf { it in ConfigSchema.GESTURE_ACTIONS } ?: "copy",
            appSort = s.appSort.takeIf { it in org.nivoshell.penguinshell.core.AppPrefs.SORT_MODES } ?: "name",
            mobileIconPack = org.nivoshell.penguinshell.core.IconPackKey.parse(s.mobileIconPack).orEmpty(),
            mobileDrawerStyle = s.mobileDrawerStyle.takeIf { it in ConfigSchema.DRAWER_STYLES } ?: "balls",
            mobileGroups = org.nivoshell.penguinshell.core.HomeGroups.parse(s.mobileGroups).orEmpty(),
            mobileOrder = org.nivoshell.penguinshell.core.HomeOrder.parse(s.mobileOrder).orEmpty(),
        ).let(org.nivoshell.penguinshell.core.HomeGesture::sanitize)
    }
}
