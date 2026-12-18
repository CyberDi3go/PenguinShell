// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.data.LocalStore
import org.nivoshell.penguinshell.data.LocalStore.Todo

class WorkNotesModelTest {
    private val book = WorkNotesBook(
        listOf(Todo("Despliegue", false), Todo("Copias", true), Todo("Sesión gráfica", false)),
        listOf("Reunión de equipo", "Reunión de equipo", "Recordatorio")
    )

    @Test fun tabsKeepTheTerminalNumbersEvenWhenShowingTheNewestEntryFirst() {
        assertEquals(2, book.count(WorkNotesFilter.Pending))
        assertEquals(1, book.count(WorkNotesFilter.Done))
        assertEquals(3, book.count(WorkNotesFilter.Notes))
        assertEquals(listOf(2, 0), book.rows(WorkNotesFilter.Pending).map { it.slot })
        assertEquals(listOf(1), book.rows(WorkNotesFilter.Done).map { it.slot })
        assertEquals(listOf(2, 1, 0), book.rows(WorkNotesFilter.Notes).map { it.slot })
    }

    @Test fun searchNormalizesAccentsAndCaseAndKeepsDuplicateEntriesDistinct() {
        val index = WorkNotesIndex(book.rows(WorkNotesFilter.Notes))
        assertEquals(listOf(1, 0), index.find(" EQUIPO reunion ").map { it.slot })
        assertTrue(index.find("equipo ausente").isEmpty())
        val tasks = WorkNotesIndex(book.rows(WorkNotesFilter.Pending))
        assertEquals(2, tasks.find("GRAFICA sesio\u0301n").single().slot)
        assertTrue(tasks.find("copias").isEmpty())
    }

    @Test fun rejectStaleEditsEvenIfAnIdenticalNoteHasMovedIntoTheOldSlot() {
        val note = book.rows(WorkNotesFilter.Notes).last()
        val task = book.rows(WorkNotesFilter.Pending).first()
        assertTrue(book.canEdit(book, note))
        assertTrue(book.canEdit(book, task))
        val changed = book.copy(notes = book.notes.drop(1))
        assertFalse(changed.canEdit(book, note))
        assertTrue(changed.canEdit(book, task))
        assertFalse(book.copy(tasks = book.tasks.reversed()).canEdit(book, task))
        assertFalse(book.canEdit(book, task.copy(done = true)))
        assertFalse(book.canEdit(book, note.copy(slot = -1)))
        assertFalse(book.canEdit(book, note.copy(text = "Cambio")))
    }

    @Test fun fullListsDoNotSilentlyEvictOldData() {
        val full = book.copy(tasks = List(LocalStore.MAX_ITEMS) { Todo("Tarea", false) })
        assertFalse(full.hasRoom(false))
        assertTrue(full.hasRoom(true))
        assertFalse(book.copy(notes = List(LocalStore.MAX_ITEMS) { "Nota" }).hasRoom(true))
        assertTrue(book.copy(notes = List(LocalStore.MAX_ITEMS - 1) { "Nota" }).hasRoom(true))
    }

    @Test fun editFromSearchPreservesTerminalNumberAndCompletion() {
        val row = WorkNotesIndex(book.rows(WorkNotesFilter.Done)).find("copias").single()
        val result = WorkNotesEdit(book, row).revise(book, "  Revisar\ncopia  ", false) as WorkNotesRevision.Tasks
        assertEquals(listOf(book.tasks[0], Todo("Revisar copia", true), book.tasks[2]), result.items)
        assertEquals(Todo("Copias", true), book.tasks[1])
        val updated = book.copy(tasks = result.items)
        assertTrue(WorkNotesIndex(updated.rows(WorkNotesFilter.Done)).find("copias").isEmpty())
        assertEquals(1, WorkNotesIndex(updated.rows(WorkNotesFilter.Done)).find("revisar").single().slot)
    }

    @Test fun editingDuplicateNoteOnlyTouchesTheChosenSlotEvenAtCapacity() {
        val full = book.copy(notes = List(LocalStore.MAX_ITEMS) { "Duplicada" })
        val target = WorkNotesEdit(full, full.rows(WorkNotesFilter.Notes).last())
        val result = target.revise(full, "Primera", false) as WorkNotesRevision.Notes
        assertEquals(listOf("Primera") + full.notes.drop(1), result.items)
        assertEquals("Duplicada", full.notes.first())
    }

    @Test fun copyUsesTheLatestDestinationWithoutConsumingTheSourceOrItsStatus() {
        val task = WorkNotesEdit(book, book.rows(WorkNotesFilter.Done).single())
        val current = book.copy(notes = book.notes + "Desde terminal")
        val copied = task.revise(current, "Copias verificadas", true) as WorkNotesRevision.Notes
        assertEquals(current.notes + "Copias verificadas", copied.items)
        assertEquals(Todo("Copias", true), current.tasks[1])
        val note = WorkNotesEdit(current, current.rows(WorkNotesFilter.Notes).first())
        val tasks = note.revise(current, note.row.text, true) as WorkNotesRevision.Tasks
        assertEquals(current.tasks + Todo("Desde terminal", false), tasks.items)
        assertEquals("Desde terminal", current.notes.last())
    }

    @Test fun bothCopyDirectionsCheckCapacityAtSaveTime() {
        val task = WorkNotesEdit(book, book.rows(WorkNotesFilter.Pending).first())
        val note = WorkNotesEdit(book, book.rows(WorkNotesFilter.Notes).first())
        val notesFull = book.copy(notes = List(LocalStore.MAX_ITEMS) { "N" })
        val tasksFull = book.copy(tasks = List(LocalStore.MAX_ITEMS) { Todo("T", true) })
        assertTrue(task.revise(notesFull, "Texto", true) is WorkNotesRevision.Blocked)
        assertTrue(note.revise(tasksFull, "Texto", true) is WorkNotesRevision.Blocked)
        assertTrue(task.revise(notesFull, "Texto", false) is WorkNotesRevision.Tasks)
        assertTrue(note.revise(tasksFull, "Texto", false) is WorkNotesRevision.Notes)
    }

    @Test fun staleEditsNeverOverwriteOrCopyAfterARefreshOrRetry() {
        val task = WorkNotesEdit(book, book.rows(WorkNotesFilter.Done).single())
        val reopened = book.copy(tasks = book.tasks.map { it.copy(done = false) })
        val note = WorkNotesEdit(book, book.rows(WorkNotesFilter.Notes).last())
        val shifted = book.copy(notes = book.notes.drop(1))
        repeat(2) {
            for (copy in listOf(true, false)) {
                assertTrue(task.revise(reopened, "Cambio", copy) is WorkNotesRevision.Blocked)
                assertTrue(note.revise(shifted, "Cambio", copy) is WorkNotesRevision.Blocked)
            }
        }
    }

    @Test fun editorRejectsBlankAndOversizedPastesForBothOperations() {
        val target = WorkNotesEdit(book, book.rows(WorkNotesFilter.Notes).first())
        val limit = "x".repeat(LocalStore.MAX_TEXT)
        for (copy in listOf(true, false)) {
            for (bad in listOf("", " \t\r\n\u0000", limit + "a")) {
                assertTrue(target.revise(book, bad, copy) is WorkNotesRevision.Blocked)
            }
            assertFalse(target.revise(book, limit, copy) is WorkNotesRevision.Blocked)
        }
    }

    @Test fun pasteNeverCreatesExtraTerminalLinesOrTruncatesData() {
        assertEquals("a b c d", workNotesLine("a\r\nb\u2028c\u0000d"))
        assertEquals("📝", workNotesLine("📝"))
        val maximum = "a".repeat(LocalStore.MAX_TEXT)
        assertEquals(maximum, workNotesLine(maximum))
        assertNull(workNotesLine(maximum + "📝"))
    }
}
