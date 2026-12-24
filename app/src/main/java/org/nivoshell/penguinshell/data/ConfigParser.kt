/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.data

import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.core.AliasRules
import org.nivoshell.penguinshell.core.AppTags
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * Archivo de configuración legible tipo dotfile:
 *
 *     # comentario
 *     user = user
 *     header = off
 *     fav = Maps
 *     alias.yt = open youtube
 *
 * Parser estricto y puro: límite de tamaño y de líneas, claves desconocidas y valores
 * inválidos se rechazan con su número de línea, y NUNCA ejecuta nada. Si hay un solo
 * error, no se aplica nada. Solo [parseStored], para lo que escribió la propia app, se
 * salta las líneas que no entiende y conserva el resto.
 */
object ConfigParser {
    const val MAX_BYTES = 64 * 1024
    const val MAX_LINES = 500
    const val MAX_ERRORS = 10
    const val MAX_ALIASES = 200

    data class Parsed(
        /** Clave → valor normalizado, solo las que aparecen en el archivo. */
        val settings: Map<String, String> = emptyMap(),
        /** null si el archivo no trae ninguna `fav`; si trae, sustituye la lista. */
        val favorites: List<String>? = null,
        /** Alias que se crean o cambian (los que no aparecen se quedan como están). */
        val aliases: Map<String, String> = emptyMap(),
        /** 1.2.11: grupos que trae el archivo; cada uno sustituye al del mismo nombre. */
        val tags: Map<String, List<String>> = emptyMap(),
    ) {
        val isEmpty: Boolean get() = settings.isEmpty() && favorites == null && aliases.isEmpty() && tags.isEmpty()

        /** Aplica las claves del archivo sobre [base] (las que no vienen no cambian). */
        fun applyTo(base: TerminalSettings): TerminalSettings {
            var s = base
            for ((k, v) in settings) s = ConfigSchema.find(k)!!.set(s, v)
            favorites?.let { s = s.copy(favorites = it) }
            return s
        }
    }

    sealed class Result {
        data class Ok(val parsed: Parsed) : Result()
        data class Fail(val errors: List<String>) : Result()
    }

    /** What the app saved itself. [skipped] says which lines this version does not understand. */
    data class Stored(val parsed: Parsed, val skipped: List<String>)

    /**
     * Reads what the app wrote, perhaps in another version. One line that is no longer valid
     * must not cost the user every other setting. Null when nothing at all can be read.
     */
    fun parseStored(text: String): Stored? {
        if (reject(text) != null) return null
        val (parsed, errors) = read(text, { false }, emptyMap())
        return if (parsed.isEmpty && errors.isNotEmpty()) null else Stored(parsed, errors)
    }

    fun parseStored(bytes: ByteArray): Stored? = if (bytes.size > MAX_BYTES) null else decode(bytes)?.let(::parseStored)

    private fun decode(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: CharacterCodingException) {
        null
    }

    fun parse(
        bytes: ByteArray,
        isBuiltin: (String) -> Boolean = { false },
        existingAliases: Map<String, String> = emptyMap(),
    ): Result {
        if (bytes.size > MAX_BYTES) return Result.Fail(listOf("el fichero es demasiado grande (máximo ${MAX_BYTES / 1024} KB)"))
        val text = decode(bytes) ?: return Result.Fail(listOf("no es un fichero de texto UTF-8 válido"))
        return parse(text, isBuiltin, existingAliases)
    }

    fun parse(
        text: String,
        isBuiltin: (String) -> Boolean = { false },
        existingAliases: Map<String, String> = emptyMap(),
    ): Result {
        reject(text)?.let { return Result.Fail(listOf(it)) }
        val (parsed, errors) = read(text, isBuiltin, existingAliases)
        return if (errors.isNotEmpty()) Result.Fail(errors) else Result.Ok(parsed)
    }

    private fun linesOf(text: String) = text.removePrefix("\uFEFF").split("\r\n", "\n", "\r")

    /** Why the whole text is refused, before looking at any line. */
    private fun reject(text: String): String? {
        if (text.length > MAX_BYTES || text.toByteArray(Charsets.UTF_8).size > MAX_BYTES) {
            return "el fichero es demasiado grande (máximo ${MAX_BYTES / 1024} KB)"
        }
        val lines = linesOf(text)
        // Un salto final no cuenta como línea.
        val count = if (lines.lastOrNull()?.isEmpty() == true) lines.size - 1 else lines.size
        return if (count > MAX_LINES) "demasiadas líneas ($count; máximo $MAX_LINES)" else null
    }

    private fun read(
        text: String,
        isBuiltin: (String) -> Boolean,
        existingAliases: Map<String, String>,
    ): Pair<Parsed, List<String>> {
        val lines = linesOf(text)
        val errors = ArrayList<String>()
        val settings = LinkedHashMap<String, String>()
        var favorites: MutableList<String>? = null
        val aliases = LinkedHashMap<String, String>()
        val aliasLine = HashMap<String, Int>()
        val tags = LinkedHashMap<String, List<String>>()

        fun err(n: Int, msg: String) { if (errors.size < MAX_ERRORS) errors += "línea $n: $msg" }

        for ((i, raw) in lines.withIndex()) {
            val n = i + 1
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (raw.any { it.isISOControl() && it != '\t' }) { err(n, "no se admiten caracteres de control"); continue }
            val eq = line.indexOf('=')
            if (eq <= 0) { err(n, "se esperaba 'clave = valor'"); continue }
            val key = line.substring(0, eq).trim()
            val value = line.substring(eq + 1).trim()
            when {
                key.startsWith(ConfigSchema.ALIAS_PREFIX) -> {
                    val name = key.removePrefix(ConfigSchema.ALIAS_PREFIX)
                    when {
                        name in aliases -> err(n, "alias repetido '$name'")
                        aliases.size >= MAX_ALIASES -> err(n, "demasiados alias (máximo $MAX_ALIASES)")
                        else -> { aliases[name] = value; aliasLine[name] = n }
                    }
                }
                key.startsWith(ConfigSchema.TAG_PREFIX) -> {
                    val g = AppTags.normName(key.removePrefix(ConfigSchema.TAG_PREFIX))
                    val pkgs = unquote(value).split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    when {
                        g == null -> err(n, "nombre de grupo no válido (1-24 de a-z 0-9 _ -)")
                        g in tags -> err(n, "grupo repetido '$g'")
                        tags.size >= AppTags.MAX_GROUPS -> err(n, "demasiados grupos (máximo ${AppTags.MAX_GROUPS})")
                        pkgs.size > AppTags.MAX_APPS -> err(n, "demasiadas apps en '$g' (máximo ${AppTags.MAX_APPS})")
                        pkgs.any { !AppTags.validPackage(it) } -> err(n, "nombre de paquete no válido en '$g'")
                        else -> tags[g] = pkgs
                    }
                }
                key == ConfigSchema.FAV_KEY -> {
                    val v = unquote(value)
                    val list = favorites ?: ArrayList<String>().also { favorites = it }
                    when {
                        v.isEmpty() -> err(n, "fav vacía")
                        v.length > 200 -> err(n, "fav es demasiado larga (máximo 200)")
                        list.size >= SettingsStoreImpl.MAX_FAVS -> err(n, "demasiadas favoritas (máximo ${SettingsStoreImpl.MAX_FAVS})")
                        v !in list -> list += v
                    }
                }
                else -> {
                    val k = ConfigSchema.find(key)
                    when {
                        k == null && ConfigSchema.retired(key) -> Unit
                        k == null -> err(n, "clave desconocida '$key'")
                        k.name in settings -> err(n, "clave repetida '${k.name}'")
                        else -> {
                            val norm = k.parse(unquote(value))
                            if (norm == null) err(n, "valor no válido para '${k.name}': '${value.take(40)}' (${k.allowed})")
                            else settings[k.name] = norm
                        }
                    }
                }
            }
        }
        // Alias: mismas reglas que al crearlos (no tapan salidas ni comandos, sin ciclos).
        val combined = existingAliases + aliases
        for ((name, v) in aliases) {
            AliasRules.reject(name, v, isBuiltin, combined)?.let { err(aliasLine[name] ?: 0, it) }
        }
        return Parsed(settings, favorites, aliases, tags) to errors
    }

    private fun unquote(v: String): String =
        if (v.length >= 2 && (v.first() == '"' && v.last() == '"' || v.first() == '\'' && v.last() == '\'')) {
            v.substring(1, v.length - 1).trim()
        } else v

    /** Archivo completo y legible con los ajustes actuales (y los alias, si se pasan). */
    fun render(
        s: TerminalSettings,
        aliases: Map<String, String> = emptyMap(),
        tags: Map<String, List<String>> = emptyMap(),
    ): String {
        val sb = StringBuilder()
        sb.append("# Configuración de PenguinShell\n")
        sb.append("# clave = valor; las líneas que empiezan por # son comentarios.\n")
        sb.append("# Cambia un ajuste con 'set <clave> <valor>'; 'man config' lo explica.\n\n")
        for (k in ConfigSchema.KEYS) {
            sb.append(k.name).append(" = ").append(k.get(s)).append('\n')
        }
        if (s.favorites.isNotEmpty()) {
            sb.append("\n# Favoritas (una por línea)\n")
            s.favorites.forEach { sb.append(ConfigSchema.FAV_KEY).append(" = ").append(oneLine(it)).append('\n') }
        }
        if (aliases.isNotEmpty()) {
            sb.append("\n# Alias\n")
            aliases.forEach { (k, v) -> sb.append(ConfigSchema.ALIAS_PREFIX).append(k).append(" = ").append(oneLine(v)).append('\n') }
        }
        if (tags.isNotEmpty()) {
            sb.append("\n# Grupos de apps (nombres de paquete separados por comas)\n")
            tags.toSortedMap().forEach { (g, l) -> sb.append(ConfigSchema.TAG_PREFIX).append(g).append(" = ").append(l.joinToString(", ")).append('\n') }
        }
        return sb.toString()
    }

    private fun oneLine(v: String) = v.replace('\r', ' ').replace('\n', ' ')
}
