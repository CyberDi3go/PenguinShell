/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * Reglas de los alias (al crearlos con `alias` y al importarlos con `config import`). Lógica pura.
 *
 * - No pueden tapar las salidas de emergencia ni ningún comando interno.
 * - No pueden llamarse a sí mismos ni formar ciclos (a → b → a), y la cadena tiene un límite.
 * - No pueden apuntar a `config apply`: la confirmación con Intro la da siempre la persona.
 */
object AliasRules {
    val NAME = Regex("[A-Za-z0-9_.-]{1,32}")
    const val MAX_BODY = 2000

    /** Nombres que nunca pueden ser alias, aunque falte el registro (p. ej. al validar un import). */
    val RESERVED: Set<String> = setOf(
        "home", "salir", "exit", "android", "launcher", "exitlauncher",
        "panic", "panico", "pánico", "palette", "settings", "ajustes", "config", "set", "help", "man",
    )

    fun rejectName(name: String, isBuiltin: (String) -> Boolean): String? = when {
        !NAME.matches(name) -> "alias: invalid name '$name'"
        isBuiltin(name) -> "alias: '$name' is a built-in command; choose another name"
        name.lowercase() in RESERVED -> "alias: '$name' is reserved (emergency exit or built-in command)"
        else -> null
    }

    /**
     * null si `alias name='body'` se puede guardar junto a [existing].
     * [existing] son los alias actuales (o los del archivo que se importa, ya combinados).
     */
    fun reject(
        name: String,
        body: String,
        isBuiltin: (String) -> Boolean,
        existing: Map<String, String>,
    ): String? {
        rejectName(name, isBuiltin)?.let { return it }
        if (body.isBlank()) return "alias: $name: command is empty"
        if (body.length > MAX_BODY) return "alias: $name: command is too long"
        if (body.any { it == '\n' || it == '\r' || (it.isISOControl() && it != '\t') }) {
            return "alias: $name: control characters are not allowed"
        }
        val t = Tokenizer.parse(body)
        if (t.unclosedQuote) return "alias: $name: unclosed quotes"
        val head = t.tokens.firstOrNull() ?: return "alias: $name: command is empty"
        if (head == name) return "alias: $name: cannot call itself"
        if (isConfirm(head, t.tokens.getOrNull(1))) {
            return "alias: $name: 'config apply' cannot be used in an alias (must be typed manually)"
        }
        // Seguir la cadena como lo haría LineParser, con el alias nuevo incluido.
        val all = existing + (name to body)
        var cur = head
        var depth = 1
        val seen = hashSetOf(name)
        while (!isBuiltin(cur)) {
            val next = all[cur] ?: break
            if (!seen.add(cur)) return "alias: $name: forms a cycle ($cur)"
            depth++
            if (depth > LineParser.MAX_ALIAS_DEPTH) return "alias: $name: alias chain is too long"
            val nt = Tokenizer.parse(next).tokens
            val nh = nt.firstOrNull() ?: break
            if (nh == name) return "alias: $name: forms a cycle ($cur → $name)"
            if (isConfirm(nh, nt.getOrNull(1))) {
                return "alias: $name: resolves to 'config apply', which must be confirmed manually"
            }
            cur = nh
        }
        return null
    }

    private fun isConfirm(head: String, arg: String?): Boolean =
        head.equals("config", ignoreCase = true) && arg.equals("apply", ignoreCase = true)
}
