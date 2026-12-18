// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.TermLine
import org.nivoshell.penguinshell.ui.ansi.AnsiParser

internal class WorkOutputSnapshot private constructor(
    private val lines: List<WorkOutputLine>,
    val skipped: Int
) {
    companion object {
        const val LINE_LIMIT = 500
        const val CHAR_LIMIT = 128 * 1024
        const val MAX_LINE = 4096
        const val MAX_QUERY = 96

        // Freeze the bounded tail at the user's request. Never retain prompts,
        // commands, setup messages, history entries or a reference to vm.lines.
        fun capture(source: List<TermLine>): WorkOutputSnapshot {
            val rows = ArrayList<WorkOutputLine>()
            var remaining = CHAR_LIMIT
            var skipped = 0
            for (i in source.lastIndex downTo (source.size - LINE_LIMIT).coerceAtLeast(0)) {
                val line = source[i]
                if (line.kind != LineKind.Output && line.kind != LineKind.Error) continue
                // Do not truncate or copy part of an escape sequence.
                if (line.text.length > minOf(remaining, MAX_LINE)) {
                    skipped++
                    continue
                }
                remaining -= line.text.length
                rows += WorkOutputLine(i + 1, line.text, line.kind == LineKind.Error)
            }
            return WorkOutputSnapshot(rows, skipped)
        }

        // Strip control characters and directional overrides from BOTH display
        // and clipboard. A single copied row must never introduce a line break.
        private val controls = Regex("""[\p{Cc}\p{Zl}\p{Zp}\u061c\u200e\u200f\u202a-\u202e\u2066-\u2069]""")
        fun plain(text: String): String = AnsiParser.strip(text).replace(controls, " ")
    }

    /** Parse once off the UI thread, not once per keystroke. */
    fun read(): List<WorkOutputLine> = lines.mapNotNull { row ->
        val text = plain(row.text)
        if (text.isBlank()) null else row.copy(text = text)
    }
}

internal data class WorkOutputLine(val number: Int, val text: String, val error: Boolean)

internal fun List<WorkOutputLine>.outputMatches(query: String, errors: Boolean): List<WorkOutputLine> {
    val term = query.trim()
    if ((!errors && term.isEmpty()) || term.length > WorkOutputSnapshot.MAX_QUERY) return emptyList()
    return filter { row -> (!errors || row.error) && row.text.contains(term, ignoreCase = true) }
}

/** Keep the first hit visible even on very long log lines. */
internal fun WorkOutputLine.preview(term: String): String {
    val match = text.indexOf(term, ignoreCase = true).coerceAtLeast(0)
    var start = (match - 24).coerceAtLeast(0)
    var end = (start + 152).coerceAtMost(text.length)
    if (start > 0 && text[start].isLowSurrogate()) start--
    if (end < text.length && text[end].isLowSurrogate()) end++
    return (if (start > 0) "…" else "") + text.substring(start, end) + (if (end < text.length) "…" else "")
}
