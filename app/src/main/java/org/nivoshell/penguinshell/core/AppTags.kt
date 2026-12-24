/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import java.util.Locale

/** 1.2.10: grupos de apps (`tag`). Lógica pura sobre un mapa grupo → paquetes. */
object AppTags {
    const val MAX_GROUPS = 30
    const val MAX_APPS = 200
    private val NAME = Regex("^[a-z0-9][a-z0-9_-]{0,23}$")

    /** Nombre normalizado o null si no vale (1-24 de a-z 0-9 _ -). */
    fun normName(n: String): String? = n.trim().lowercase(Locale.ROOT).takeIf { NAME.matches(it) }

    /** 1.2.13: admite también `paquete@serie` (perfil de trabajo). */
    fun validPackage(p: String): Boolean = AppKey.isValid(p)

    /** Añade; null si va bien, o el error. */
    fun add(tags: MutableMap<String, MutableList<String>>, group: String, pkg: String): String? {
        val g = normName(group) ?: return "tag: nombre de grupo no válido (1-24 de a-z 0-9 _ -)"
        if (!validPackage(pkg)) return "tag: app no válida"
        val list = tags[g]
        if (list == null && tags.size >= MAX_GROUPS) return "tag: demasiados grupos (máximo $MAX_GROUPS)"
        val l = list ?: mutableListOf<String>().also { tags[g] = it }
        if (pkg in l) return null
        if (l.size >= MAX_APPS) return "tag: el grupo está lleno (máximo $MAX_APPS)"
        l += pkg
        return null
    }

    fun remove(tags: MutableMap<String, MutableList<String>>, group: String, pkg: String): Boolean {
        val g = normName(group) ?: return false
        val l = tags[g] ?: return false
        val r = l.remove(pkg)
        if (l.isEmpty()) tags.remove(g)
        return r
    }

    /** Limpia lo que venga de disco o de una copia. */
    fun sanitize(raw: Map<String, List<String>>): LinkedHashMap<String, MutableList<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        for ((k, v) in raw) {
            val g = normName(k) ?: continue
            if (out.size >= MAX_GROUPS && g !in out) break
            val l = out.getOrPut(g) { mutableListOf() }
            for (p in v) if (validPackage(p) && p !in l && l.size < MAX_APPS) l += p
            if (l.isEmpty()) out.remove(g)
        }
        return out
    }
}
