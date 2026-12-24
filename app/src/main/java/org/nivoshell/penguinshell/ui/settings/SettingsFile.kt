// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.AppPrefs
import org.nivoshell.penguinshell.data.ConfigDiff
import org.nivoshell.penguinshell.data.ConfigParser
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException

/** A named set of options. [config] has the same syntax as the terminal's config file. */
internal data class LauncherProfile(val name: String, val config: String, val style: Map<String, String>) {
    /** Changing profile never renames the terminal user or the computer. */
    fun settings(current: TerminalSettings): TerminalSettings? =
        ConfigParser.parseStored(config)?.parsed
            // Rendered favorites are omitted when the list is empty.
            ?.applyTo(current.copy(favorites = emptyList()))
            ?.copy(user = current.user, host = current.host)

    fun matches(current: TerminalSettings, look: Map<String, String>): Boolean =
        settings(current) == current && SHARED.let { shared ->
            style.filterKeys { it !in shared && !it.startsWith("studio-") } ==
                // A profile from an older version lacks the newer options. They are not a change.
                look.filterKeys { it in style && it !in shared && !it.startsWith("studio-") }
        }

    companion object {
        const val MAX = 8
        const val MAX_NAME = 24
        // These belong to the whole launcher and are the same in every profile.
        val SHARED = setOf("pinned-themes")
        private val allowed = Regex("[\\p{L}\\p{N}][\\p{L}\\p{N} ._-]*")

        fun cleanName(raw: String): String? =
            raw.trim().replace(Regex("\\s+"), " ").takeIf { it.length in 1..MAX_NAME && allowed.matches(it) }

        fun of(name: String, settings: TerminalSettings, look: Map<String, String>) = LauncherProfile(
            name, ConfigParser.render(settings),
            StudioStyle.clean(look).filterKeys { it !in SHARED && !it.startsWith("studio-") }
        )
    }
}

/** Everything a settings file can hold. A null list means that the file does not mention it. */
internal data class SettingsBundle(
    val config: String,
    val style: Map<String, String> = emptyMap(),
    val hidden: List<String>? = null,
    val profiles: List<LauncherProfile>? = null
)

/**
 * One readable text file with sections. Parsing is pure and changes nothing.
 * Settings are checked by [ConfigParser], as strictly as `config import`.
 */
internal object SettingsFile {
    const val HEADER = "# PenguinShell settings 1"
    const val MAX_BYTES = 512 * 1024
    private val section = Regex("\\[(config|style|hidden|profile|profile-style)(?: (.+))?]")

    sealed interface Result {
        data class Ok(val bundle: SettingsBundle, val config: ConfigParser.Parsed) : Result
        data class Fail(val message: String) : Result
    }

    private fun StringBuilder.settings(config: String) {
        config.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }.forEach { append(it).append('\n') }
    }

    private fun StringBuilder.look(style: Map<String, String>) {
        for ((key, value) in StudioStyle.clean(style)) append(key).append(" = ").append(value).append('\n')
    }

    fun render(bundle: SettingsBundle): String = buildString {
        append(HEADER).append("\n\n[config]\n")
        settings(bundle.config)
        append("\n[style]\n")
        look(bundle.style)
        bundle.hidden?.let { list ->
            append("\n[hidden]\n")
            list.forEach { append("app = ").append(it).append('\n') }
        }
        for (profile in bundle.profiles.orEmpty()) {
            append("\n[profile ").append(profile.name).append("]\n")
            settings(profile.config)
            append("\n[profile-style ").append(profile.name).append("]\n")
            look(profile.style)
        }
    }

    fun parse(
        bytes: ByteArray, isBuiltin: (String) -> Boolean = { false }, aliases: Map<String, String> = emptyMap(),
        /** Written by the app itself: an option that this version does not know costs only itself. */
        stored: Boolean = false
    ): Result {
        if (bytes.size > MAX_BYTES) return Result.Fail("El archivo es demasiado grande para ser de ajustes.")
        val text = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (_: CharacterCodingException) {
            return Result.Fail("El archivo no contiene ajustes de Penguin Shell.")
        }
        val lines = text.split("\r\n", "\n", "\r")
        val first = lines.first().trim()
        if (first != HEADER) return Result.Fail(
            if (first.startsWith("# PenguinShell settings ")) "El archivo es de una versión más reciente de Penguin Shell."
            else "El archivo no contiene ajustes de Penguin Shell."
        )

        val blocks = LinkedHashMap<Pair<String, String>, MutableList<String>>()
        var block: MutableList<String>? = null
        for ((index, raw) in lines.withIndex().drop(1)) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("[")) {
                val match = section.matchEntire(line) ?: return damaged(index)
                val kind = match.groupValues[1]
                val name = match.groupValues[2]
                if (kind.startsWith("profile") != name.isNotEmpty()) return damaged(index)
                if (name.isNotEmpty() && LauncherProfile.cleanName(name) != name) return damaged(index)
                val key = kind to name
                if (key in blocks) return damaged(index)
                block = mutableListOf<String>().also { blocks[key] = it }
            } else (block ?: return damaged(index)).add(line)
        }

        fun style(kind: String, name: String = "") = StudioStyle.clean(
            blocks[kind to name].orEmpty().mapNotNull { line ->
                val split = line.indexOf('=')
                if (split <= 0) null else line.substring(0, split).trim() to line.substring(split + 1).trim()
            }.toMap()
        )

        val config = blocks["config" to ""]?.joinToString("\n") ?: return Result.Fail("Al archivo le faltan los ajustes.")
        val parsed = when (val result = ConfigParser.parse(config, isBuiltin, aliases)) {
            is ConfigParser.Result.Ok -> result.parsed
            is ConfigParser.Result.Fail -> return invalid(result)
        }
        val names = blocks.keys.filter { it.first == "profile" }.map { it.second }
        if (names.size > LauncherProfile.MAX) return Result.Fail("El archivo tiene más de ${LauncherProfile.MAX} perfiles.")
        val profiles = names.map { name ->
            val body = blocks.getValue("profile" to name).joinToString("\n")
            val check = if (stored) ConfigParser.parseStored(body)?.let { ConfigParser.Result.Ok(it.parsed) }
                ?: ConfigParser.Result.Ok(ConfigParser.Parsed()) else ConfigParser.parse(body)
            // A profile holds options and favorites, never aliases or groups.
            if (check is ConfigParser.Result.Fail) return invalid(check)
            check as ConfigParser.Result.Ok
            if (check.parsed.aliases.isNotEmpty() || check.parsed.tags.isNotEmpty())
                return Result.Fail("El perfil $name contiene datos que no son ajustes.")
            LauncherProfile(name, body, style("profile-style", name))
        }
        val hidden = blocks["hidden" to ""]?.let { rows ->
            AppPrefs.sanitizeHidden(rows.filter { it.substringBefore('=').trim() == "app" }.map { it.substringAfter('=', "") })
        }
        return Result.Ok(SettingsBundle(config, style("style"), hidden, profiles), parsed)
    }

    private fun damaged(index: Int) = Result.Fail("El archivo está dañado en la línea ${index + 1}. No se ha cambiado nada.")

    private fun invalid(result: ConfigParser.Result.Fail) = Result.Fail(
        "Hay ajustes que esta versión no reconoce (${result.errors.first().take(120)}). No se ha cambiado nada."
    )

    /** What the owner sees before accepting a file. Aliases are listed because they run commands. */
    data class Summary(val options: Int, val look: Int, val aliases: Map<String, String>, val hidden: Int, val profiles: Int) {
        val isEmpty get() = options == 0 && look == 0 && aliases.isEmpty() && hidden == 0 && profiles == 0
    }

    fun summary(
        file: Result.Ok, current: TerminalSettings, look: Map<String, String>,
        aliases: Map<String, String>, hidden: Set<String>, profiles: List<LauncherProfile>
    ): Summary {
        val target = file.config.applyTo(current)
        val incoming = file.bundle
        return Summary(
            options = ConfigDiff.plan(current, target).lines.size,
            look = incoming.style.count { (key, value) -> look[key] != value },
            aliases = file.config.aliases.filter { (key, value) -> aliases[key] != value },
            hidden = incoming.hidden.orEmpty().count { it !in hidden },
            profiles = incoming.profiles.orEmpty().count { it !in profiles }
        )
    }
}
