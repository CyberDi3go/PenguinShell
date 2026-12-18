/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.api

/**
 * -d (§24.9): resultado de [LinuxProvider.complete] (TAB con bash libre). Contrato para la UI:
 *
 * - [start]..[end] es el trozo de la línea que se sustituye: la palabra que acaba en el cursor tal como
 * se tecleó (con sus escapes/comillas cerradas). Lo que hay a la derecha del cursor no se toca.
 * - [word] es esa palabra ya sin escapes ni comillas (el dato que se consultó a bash).
 * - [kind]: [Kind.COMMAND] si es la primera palabra de una orden (tras `;`, `|`, `&`), [Kind.PATH] si no.
 * - [candidates]: lo que bash insertaría, ya ESCAPADO como bash (`Mi\ Carpeta/`), ordenado, con los
 * directorios acabados en `/` y ‑en [Kind.PATH] con `~`‑ conservando el `~/` tecleado. Nunca lleva
 * caracteres de control (se escapan con `$'…'`). Como mucho [MAX] entradas.
 * - [commonPrefix]: prefijo común escapado de los candidatos (≥ lo tecleado). Vacío si no hay candidatos.
 * - [unique]/[isDirectory]: un solo candidato y si es carpeta (en ese caso no se añade espacio).
 * - [truncated]: había más de [MAX] candidatos (se muestran los primeros; avisar al usuario).
 *
 * Línea nueva = `line.substring(0, start) + insert + line.substring(end)`, con
 * `insert = commonPrefix + (" " si unique && !isDirectory)`. Con varios candidatos y `commonPrefix` igual a
 * lo tecleado, la UI muestra la lista y no cambia la línea.
 */
data class Completion(
    val start: Int,
    val end: Int,
    val word: String,
    val kind: Kind,
    val candidates: List<String>,
    val commonPrefix: String,
    val unique: Boolean,
    val isDirectory: Boolean,
    val truncated: Boolean,
) {
    enum class Kind { COMMAND, PATH }

 /** Texto que sustituye a [start]..[end] según el contrato (vacío = no hay nada que insertar). */
    val insert: String get() = if (candidates.isEmpty()) "" else commonPrefix + if (unique && !isDirectory) " " else ""

    companion object { const val MAX = 200 }
}
