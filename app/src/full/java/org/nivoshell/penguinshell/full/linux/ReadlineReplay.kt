// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.full.linux

/** A single exact readline echo, bounded by the bracketed-paste mode transitions.
 * Keep only a prefix index across PTY reads. Never buffer the program's output.
 * On the first difference return all bytes, including any previously matched prefix.
 */
internal class ReadlineReplay(command: String) {
    private val prefix = "\u001b[?2004h" + command + "\r\n"
    private val end = "\u001b[?2004l"
    private var offset = 0
    var done = false
        private set

    fun pending(): String = when {
        done || offset == 0 -> ""
        offset <= prefix.length -> prefix.take(offset)
        else -> prefix + end.take(offset - prefix.length)
    }

    fun feed(text: String): String {
        if (done || text.isEmpty()) return text
        for (i in text.indices) {
            val expected = if (offset < prefix.length) prefix[offset] else end[offset - prefix.length]
            if (text[i] != expected) {
                val keep = if (offset == i) text else pending() + text.substring(i)
                done = true
                return keep
            }
            if (++offset == prefix.length + end.length) {
                done = true
                return end + text.substring(i + 1)
            }
        }
        return ""
    }
}
