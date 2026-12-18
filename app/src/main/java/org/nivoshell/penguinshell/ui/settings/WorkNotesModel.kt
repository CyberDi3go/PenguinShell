// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.data.LocalStore
import java.text.Normalizer

internal enum class WorkNotesFilter(val title: String) {
    Pending("Pendientes"), Done("Hechas"), Notes("Notas")
}

/** The slot is always the terminal index minus one, including during search. */
internal data class WorkNotesRow(val slot: Int, val text: String, val done: Boolean? = null) {
    val editTitle get() = "Editar ${if (done == null) "nota" else "tarea"} ${slot + 1}"
}

internal data class WorkNotesBook(val tasks: List<LocalStore.Todo>, val notes: List<String>) {
    val done = tasks.count { it.done }

    fun count(filter: WorkNotesFilter): Int = when (filter) {
        WorkNotesFilter.Pending -> tasks.size - done
        WorkNotesFilter.Done -> done
        WorkNotesFilter.Notes -> notes.size
    }

    fun rows(filter: WorkNotesFilter): List<WorkNotesRow> = when (filter) {
        WorkNotesFilter.Notes -> notes.mapIndexed { slot, text -> WorkNotesRow(slot, text) }
        else -> tasks.mapIndexedNotNull { slot, task ->
            if (task.done == (filter == WorkNotesFilter.Done)) WorkNotesRow(slot, task.text, task.done)
            else null
        }
    }.asReversed()

    // Two entries can have identical text. A shifted index alone cannot authorize a change.
    fun canEdit(before: WorkNotesBook, row: WorkNotesRow): Boolean =
        if (row.done == null) notes == before.notes && notes.getOrNull(row.slot) == row.text
        else tasks == before.tasks && tasks.getOrNull(row.slot) == LocalStore.Todo(row.text, row.done)

    fun hasRoom(note: Boolean): Boolean = (if (note) notes.size else tasks.size) < LocalStore.MAX_ITEMS
}

// Keep the snapshot from the moment the editor opened, even when a failed save refreshes the UI.
internal class WorkNotesEdit(private val before: WorkNotesBook, val row: WorkNotesRow) {
    val isNote = row.done == null

    /** Called under the store lock. The destination may have grown while the editor was open. */
    fun revise(current: WorkNotesBook, input: String, copyAsOther: Boolean): WorkNotesRevision {
        if (!current.canEdit(before, row))
            return WorkNotesRevision.Blocked("La lista ha cambiado. Revisa la entrada antes de volver a editarla.")
        val line = workNotesLine(input)?.trim()
            ?: return WorkNotesRevision.Blocked("Máximo ${LocalStore.MAX_TEXT} caracteres.")
        if (line.isEmpty()) return WorkNotesRevision.Blocked("Escribe algo antes de guardar.")

        if (copyAsOther) {
            if (!current.hasRoom(note = !isNote)) {
                val destination = if (isNote) "tareas" else "notas"
                return WorkNotesRevision.Blocked("Has alcanzado el límite de ${LocalStore.MAX_ITEMS} $destination.")
            }
            return if (isNote) WorkNotesRevision.Tasks(current.tasks + LocalStore.Todo(line, false))
            else WorkNotesRevision.Notes(current.notes + line)
        }

        // Replacing in place works even at capacity and preserves the terminal number and status.
        return if (isNote) WorkNotesRevision.Notes(current.notes.toMutableList().apply { set(row.slot, line) })
        else WorkNotesRevision.Tasks(current.tasks.toMutableList().apply {
            set(row.slot, get(row.slot).copy(text = line))
        })
    }
}

internal sealed interface WorkNotesRevision {
    class Notes(val items: List<String>) : WorkNotesRevision
    class Tasks(val items: List<LocalStore.Todo>) : WorkNotesRevision
    class Blocked(val reason: String) : WorkNotesRevision
}

private val marks = Regex("""\p{M}+""")
private fun fold(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(marks, "")

/** Construct only for the open tab, off the UI thread. Never persist search keys or text. */
internal class WorkNotesIndex(private val rows: List<WorkNotesRow>) {
    private val keys = rows.map { fold(it.text) }
    fun find(text: String): List<WorkNotesRow> {
        val words = fold(text).split(' ').filter(String::isNotEmpty).distinct()
        return rows.filterIndexed { i, _ -> words.all { keys[i].contains(it) } }
    }
}

private val controls = Regex("""[\p{Cc}\p{Zl}\p{Zp}]+""")

// Keep a single record on one terminal line. Reject long pasted values rather than saving a prefix.
internal fun workNotesLine(text: String): String? =
    text.takeIf { it.length <= LocalStore.MAX_TEXT }?.replace(controls, " ")
