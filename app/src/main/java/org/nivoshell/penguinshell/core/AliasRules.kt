/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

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
        !NAME.matches(name) -> "alias: nombre no válido '$name'"
        isBuiltin(name) -> "alias: '$name' es una orden propia; elige otro nombre"
        name.lowercase() in RESERVED -> "alias: '$name' está reservado (salida de emergencia u orden propia)"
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
        if (body.isBlank()) return "alias: $name: la orden está vacía"
        if (body.length > MAX_BODY) return "alias: $name: la orden es demasiado larga"
        if (body.any { it == '\n' || it == '\r' || (it.isISOControl() && it != '\t') }) {
            return "alias: $name: no se admiten caracteres de control"
        }
        val t = Tokenizer.parse(body)
        if (t.unclosedQuote) return "alias: $name: comillas sin cerrar"
        val head = t.tokens.firstOrNull() ?: return "alias: $name: la orden está vacía"
        if (head == name) return "alias: $name: no puede llamarse a sí mismo"
        if (isConfirm(head, t.tokens.getOrNull(1))) {
            return "alias: $name: 'config apply' no se puede usar en un alias (hay que escribirlo a mano)"
        }
        // Seguir la cadena como lo haría LineParser, con el alias nuevo incluido.
        val all = existing + (name to body)
        var cur = head
        var depth = 1
        val seen = hashSetOf(name)
        while (!isBuiltin(cur)) {
            val next = all[cur] ?: break
            if (!seen.add(cur)) return "alias: $name: forma un círculo ($cur)"
            depth++
            if (depth > LineParser.MAX_ALIAS_DEPTH) return "alias: $name: la cadena de alias es demasiado larga"
            val nt = Tokenizer.parse(next).tokens
            val nh = nt.firstOrNull() ?: break
            if (nh == name) return "alias: $name: forma un círculo ($cur → $name)"
            if (isConfirm(nh, nt.getOrNull(1))) {
                return "alias: $name: acaba en 'config apply', que hay que confirmar a mano"
            }
            cur = nh
        }
        return null
    }

    private fun isConfirm(head: String, arg: String?): Boolean =
        head.equals("config", ignoreCase = true) && arg.equals("apply", ignoreCase = true)
}
