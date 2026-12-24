// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import org.nivoshell.penguinshell.ui.components.clearOfKeyboard
import android.app.Application
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.data.LocalStore
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.terminal.PrivateIme
import org.nivoshell.penguinshell.ui.terminal.keypadEnter

private val ink = Color(0xfff3f5ff)
private val muted = Color(0xffbbc7dc)
private val warning = Color(0xffffb3ac)
private val tile = RoundedCornerShape(15.dp)

private fun LocalStore.readBook() = WorkNotesBook(todos(), notes())

/** Owned by the open panel, never by the application's saved state or the terminal history. */
internal class NotebookDraft {
    val noteDraft = mutableStateOf("")
    val taskDraft = mutableStateOf("")
    val filter = mutableStateOf(WorkNotesFilter.Pending)
    val writing = mutableStateOf(false)
    val problem = mutableStateOf<String?>(null)
}

/** Entering the panel is the only trigger for the initial read. Drafts never enter saved state. */
@Composable
internal fun WorkNotes(
    vm: TerminalViewModel, accent: Color, modifier: Modifier = Modifier, draftState: NotebookDraft
) {
    val context = vm.getApplication<Application>()
    val scope = rememberCoroutineScope()
    val scroll = rememberLazyListState()
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var book by remember { mutableStateOf<WorkNotesBook?>(null) }
    var filter by draftState.filter
    val note = filter == WorkNotesFilter.Notes
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var noteDraft by draftState.noteDraft
    var taskDraft by draftState.taskDraft
    val draft = if (note) noteDraft else taskDraft
    var deletion by remember { mutableStateOf<WorkNotesRow?>(null) }
    var editor by remember { mutableStateOf<WorkNotesEdit?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var writing by draftState.writing
    var error by draftState.problem
    var loading by remember { mutableStateOf(true) }
    val busy = loading || writing || book == null
    var retry by remember { mutableIntStateOf(0) }

    fun update(
        change: LocalStore.(WorkNotesBook) -> String?,
        success: () -> Unit = {}
    ) {
        if (writing || loading) return
        writing = true
        confirmation = null
        error = null
        // A tab switch may dispose this composable after the disk write. Finish the matching
        // acknowledgement on Main before a reopened tab is allowed to submit the same draft.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                withContext(NonCancellable) {
                    val (snapshot, problem) = withContext(Dispatchers.IO) {
                        LocalStore.get(context).withNotebookLock {
                            val message = change(readBook())
                            readBook() to message
                        }
                    }
                    book = snapshot
                    error = problem
                    if (problem == null) success()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "No se pudo acceder al cuaderno. Inténtalo de nuevo."
            } finally {
                writing = false
            }
        }
    }

    fun toggleOrRemove(original: WorkNotesBook, row: WorkNotesRow, remove: Boolean) {
        if (!remove && row.done == null) return
        update(change = { current ->
            if (!current.canEdit(original, row)) "La lista ha cambiado. Revisa la entrada."
            else {
                when {
                    row.done == null -> removeNote(row.slot)
                    remove -> removeTodo(row.slot)
                    else -> setTodoDone(row.slot, !row.done)
                }
                null
            }
        })
    }

    fun saveEdit(target: WorkNotesEdit, input: String, copyAsOther: Boolean) {
        if (editor !== target) return
        update(change = { current ->
            when (val revision = target.revise(current, input, copyAsOther)) {
                is WorkNotesRevision.Blocked -> revision.reason
                is WorkNotesRevision.Tasks -> {
                    importData(aliases = null, notes = null, todos = revision.items)
                    null
                }
                is WorkNotesRevision.Notes -> {
                    importData(aliases = null, notes = revision.items, todos = null)
                    null
                }
            }
        }) {
            editor = null
            confirmation = when {
                !copyAsOther -> "Cambios guardados."
                target.isNote -> "Copia guardada en Pendientes."
                else -> "Copia guardada en Notas."
            }
        }
    }

    fun submit() {
        if (busy || book == null) return
        if (searching) {
            focus.clearFocus()
            return
        }
        val line = draft.trim()
        if (line.isEmpty() || draft != (if (note) noteDraft else taskDraft)) return
        update(change = { current ->
            if (!current.hasRoom(note)) "Has alcanzado el límite de ${LocalStore.MAX_ITEMS}. Elimina una entrada para continuar."
            else {
                if (note) addNote(line) else addTodo(line)
                null
            }
        }) {
            if (note) {
                if (noteDraft == draft) noteDraft = ""
            } else {
                if (taskDraft == draft) taskDraft = ""
                filter = WorkNotesFilter.Pending
            }
            scope.launch { scroll.scrollToItem(0) }
        }
    }

    fun search(active: Boolean) {
        searching = active
        query = ""
        error = null
        field.requestFocus()
    }
    LaunchedEffect(vm, draftState, retry) {
        loading = true
        try {
            snapshotFlow { draftState.writing.value }.first { !it }
            book = withContext(Dispatchers.IO) {
                LocalStore.get(context).withNotebookLock { readBook() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = "No se pudo leer el cuaderno."
        } finally {
            loading = false
        }
    }
    LaunchedEffect(filter, query) { scroll.scrollToItem(0) }
    LaunchedEffect(confirmation) {
        if (confirmation != null) {
            delay(3000)
            confirmation = null
        }
    }
    LauncherBackHandler(enabled = searching && deletion == null && editor == null) {
        searching = false
        query = ""
        focus.clearFocus()
    }

    val displayed = book
    val rows = remember(displayed, filter) { displayed?.rows(filter).orEmpty() }
    val visible = if (query.isBlank()) rows else key(rows) {
        val index by produceState<WorkNotesIndex?>(null) {
            value = withContext(Dispatchers.Default) { WorkNotesIndex(rows) }
        }
        key(query, index) {
            val matches by produceState<List<WorkNotesRow>?>(null) {
                value = withContext(Dispatchers.Default) { index?.find(query) }
            }
            matches
        }
    }

    Column(modifier.fillMaxWidth().onPreviewKeyEvent { event ->
        if (busy || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when {
            event.isCtrlPressed && event.key == Key.F -> search(true)
            event.isCtrlPressed && event.key == Key.N -> search(false)
            searching && event.key == Key.Escape -> search(false)
            else -> return@onPreviewKeyEvent false
        }
        true
    }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val hint = when {
            searching -> "Buscar en ${filter.title.lowercase()}"
            note -> "Nueva nota"
            else -> "Nueva tarea"
        }
        val text = if (searching) query else draft
        Row(Modifier.fillMaxWidth().background(GlassInk.well, tile)
            .border(1.dp, if (focused) accent else accent.copy(alpha = .42f), tile),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(tile).studioFocus(tile, accent)
                .pointerHoverIcon(PointerIcon.Hand).semantics {
                    contentDescription = if (searching) "Cerrar búsqueda" else "Buscar en esta lista"
                }.clickable(enabled = !busy, role = Role.Button) { search(!searching) },
                contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(20.dp)) {
                    val u = size.width / 20
                    if (searching) drawLine(accent, Offset(4*u,16*u), Offset(16*u,4*u), 2*u, StrokeCap.Round)
                    else drawCircle(muted, 6*u, Offset(8*u,8*u), style = Stroke(2*u))
                    val start = if (searching) 4*u else 13*u
                    val end = if (searching) 16*u else 18*u
                    drawLine(if (searching) accent else muted, Offset(start,start), Offset(end,end), 2*u, StrokeCap.Round)
                }
            }
            NotebookField(text, hint, accent, busy, Modifier.weight(1f)
                .focusRequester(field).onFocusChanged { focused = it.isFocused },
                searching = searching, submit = ::submit,
                change = { input ->
                    val line = workNotesLine(input)
                    error = when {
                        line == null -> "Máximo ${LocalStore.MAX_TEXT} caracteres."
                        searching && line.length > 100 -> "Busca con un máximo de 100 caracteres."
                        else -> {
                            if (searching) query = line else if (note) noteDraft = line else taskDraft = line
                            null
                        }
                    }
                })
            if (!searching) NotebookButton("+", accent, !busy && draft.isNotBlank() && book != null,
                if (note) "Guardar nota" else "Añadir tarea") { submit() }
            else Spacer(Modifier.width(10.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = scroll,
            verticalArrangement = Arrangement.spacedBy(7.dp)) {
            item {
                Row(Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WorkNotesFilter.entries.forEach { tab ->
                        val active = tab == filter
                        val tint = if (active) accent else muted
                        Box(Modifier.weight(if (tab == WorkNotesFilter.Pending) 1.4f else 1f)
                            .clip(tile).background(tint.copy(alpha = if (active) .16f else .06f))
                            .studioFocus(tile, accent).pointerHoverIcon(PointerIcon.Hand)
                            .selectable(active, enabled = !busy, role = Role.Tab) {
                                filter = tab
                                error = null
                            }.heightIn(min = 48.dp).padding(4.dp), contentAlignment = Alignment.Center) {
                            BasicText(tab.title + (displayed?.let { "  ${it.count(tab)}" } ?: ""),
                                style = TextStyle(color = tint, textAlign = TextAlign.Center,
                                    fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold))
                        }
                    }
                }
            }
            if (error != null && editor == null) item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label(error.orEmpty(), warning, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
                    if (book == null) NotebookButton("Reintentar", accent, !loading && !writing) {
                        error = null
                        retry++
                    }
                }
            }
            when {
                displayed == null || visible == null -> if (error == null) item { Label("Cargando…", muted) }
                visible.isEmpty() -> item {
                    Label(when {
                        query.isNotBlank() -> "Sin coincidencias en ${filter.title.lowercase()}."
                        note -> "Añade una nota aquí o desde la terminal con notes add."
                        filter == WorkNotesFilter.Done -> "Marca una tarea para verla aquí."
                        displayed.done != 0 -> "Todo al día. No quedan tareas pendientes."
                        else -> "Añade una tarea aquí o desde la terminal con todo add."
                    }, muted, Modifier.padding(vertical = 12.dp))
                }
                else -> items(visible, key = { if (it.done == null) "n${it.slot}" else "t${it.slot}" }) { row ->
                    Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .064f), tile),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (row.done != null) Box(Modifier.size(48.dp).clip(tile).studioFocus(tile, accent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .toggleable(row.done, enabled = !busy, role = Role.Checkbox) {
                                toggleOrRemove(displayed, row, false)
                            }.clearAndSetSemantics {
                                contentDescription = "Tarea ${row.slot + 1}"
                                role = Role.Checkbox
                                toggleableState = ToggleableState(row.done)
                                stateDescription = if (row.done) "Hecha" else "Pendiente"
                            },
                            contentAlignment = Alignment.Center) {
                            Box(Modifier.size(23.dp).border(2.dp, accent, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center) { if (row.done) Label("✓", accent) }
                        }
                        Column(Modifier.weight(1f).padding(start = if (note) 12.dp else 0.dp, top = 9.dp, bottom = 9.dp)) {
                            Label(if (note) "notes · ${row.slot + 1}" else "todo · ${row.slot + 1}", accent)
                            SelectionContainer {
                                BasicText(row.text, style = TextStyle(color = if (row.done == true) muted else ink,
                                    fontSize = 16.sp, lineHeight = 22.sp))
                            }
                        }
                        Box(Modifier.size(48.dp).clip(tile).studioFocus(tile, accent)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(enabled = !busy, role = Role.Button) {
                                focus.clearFocus()
                                error = null
                                editor = WorkNotesEdit(displayed, row)
                            }.semantics { contentDescription = row.editTitle }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(20.dp)) {
                                val u = size.width / 20
                                fun line(x: Int, y: Int, a: Int, b: Int) =
                                    drawLine(muted, Offset(u*x,u*y), Offset(u*a,u*b), 1.6f*u, StrokeCap.Round)
                                line(3,13,14,2)
                                line(14,2,18,6)
                                line(18,6,7,17)
                                line(7,17,2,18)
                                line(2,18,3,13)
                                line(12,4,16,8)
                            }
                        }
                        Box(Modifier.size(48.dp).clip(tile).studioFocus(tile, accent)
                            .pointerHoverIcon(PointerIcon.Hand).semantics {
                                contentDescription = "Eliminar ${if (note) "nota" else "tarea"} ${row.slot + 1}"
                            }.clickable(enabled = !busy, role = Role.Button) {
                                focus.clearFocus()
                                deletion = row
                            }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(20.dp)) {
                                val u = size.width / 20
                                fun line(x: Int, y: Int, a: Int, b: Int) =
                                    drawLine(muted, Offset(u*x,u*y), Offset(u*a,u*b), 1.6f*u, StrokeCap.Round)
                                line(3,5,17,5)
                                line(8,2,12,2)
                                line(5,5,6,18)
                                line(15,5,14,18)
                                line(6,18,14,18)
                                line(8,9,8,14)
                                line(12,9,12,14)
                            }
                        }
                    }
                }
            }
        }
        confirmation?.let {
            Label(it, accent, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
    editor?.let { target ->
        NotebookEditor(target, accent, writing, error,
            dismiss = {
                if (!writing) {
                    editor = null
                    error = null
                }
            },
            save = { text, copyAsOther -> saveEdit(target, text, copyAsOther) })
    }
    if (displayed != null) deletion?.let { target ->
        Dialog(onDismissRequest = { deletion = null },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
            org.nivoshell.penguinshell.LauncherDialogBars()
            Column(Modifier.carried(rememberSheetMotion(hostAnimates = false) { deletion = null }).sheet().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Label("¿Eliminar la ${if (target.done == null) "nota" else "tarea"} ${target.slot + 1}?", ink)
                Label(target.text, muted, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    NotebookButton("Cancelar", accent) { deletion = null }
                    NotebookButton("Eliminar", warning) {
                        deletion = null
                        toggleOrRemove(displayed, target, true)
                    }
                }
            }
        }
    }
}

@Composable
private fun NotebookField(
    text: String, hint: String, accent: Color, busy: Boolean, modifier: Modifier,
    searching: Boolean = false, lines: Int = 1, submit: () -> Unit, change: (String) -> Unit
) {
    PrivateIme {
        BasicTextField(text, { if (!busy) change(it) }, modifier
            .semantics { contentDescription = hint }.keypadEnter { submit() }
            .onPreviewKeyEvent { event ->
                if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) submit()
                true
            }.heightIn(min = 48.dp).padding(vertical = 12.dp),
            readOnly = busy, singleLine = lines == 1, maxLines = lines,
            textStyle = TextStyle(color = ink, fontSize = 16.sp), cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false,
                imeAction = if (searching) ImeAction.Search else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }, onSearch = { submit() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) BasicText(hint, style = TextStyle(color = muted, fontSize = 15.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            })
    }
}

@Composable
private fun NotebookEditor(
    target: WorkNotesEdit, accent: Color, writing: Boolean, error: String?,
    dismiss: () -> Unit, save: (String, Boolean) -> Unit
) {
    // Neither the user's drafts nor the search field belong to this editor.
    var text by remember(target) { mutableStateOf(target.row.text) }
    var tooLong by remember(target) { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val valid = !writing && !tooLong && text.isNotBlank()
    val changed = valid && text.trim() != target.row.text
    fun submit() {
        if (changed) save(text, false)
    }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        dismissOnClickOutside = false, securePolicy = SecureFlagPolicy.SecureOn,
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        Box(Modifier.fillMaxSize().clearOfKeyboard().padding(16.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().carried(rememberSheetMotion(dismiss = null)).sheet()
            .onPreviewKeyEvent { event ->
                when {
                    event.key == Key.Escape -> if (event.type == KeyEventType.KeyUp) dismiss()
                    event.isCtrlPressed && !event.isAltPressed && event.key == Key.S ->
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0) submit()
                    else -> return@onPreviewKeyEvent false
                }
                true
            }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(target.row.editTitle, ink, Modifier.weight(1.6f).semantics { heading() })
                Label("${text.length} / ${LocalStore.MAX_TEXT}", muted, Modifier.weight(1f, fill = false))
            }
            NotebookField(text, if (target.isNote) "Texto de la nota" else "Texto de la tarea",
                accent, writing, Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                    .background(GlassInk.well, tile)
                    .border(1.dp, if (focused) accent else accent.copy(alpha = .42f), tile)
                    .padding(horizontal = 12.dp),
                lines = 4, submit = ::submit, change = { input ->
                    val line = workNotesLine(input)
                    tooLong = line == null
                    if (line != null) text = line
                })
            if (tooLong || error != null) {
                Label(if (tooLong) "Máximo ${LocalStore.MAX_TEXT} caracteres." else error.orEmpty(),
                    warning, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Column(Modifier.fillMaxWidth().background(accent.copy(alpha = .08f), tile).padding(8.dp)) {
                Label("La copia usa este texto y conserva el original.", muted)
                NotebookButton(if (target.isNote) "Copiar como tarea" else "Copiar como nota", accent,
                    enabled = valid) { save(text, true) }
            }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NotebookButton("Cancelar", muted, enabled = !writing, modifier = Modifier.weight(1f), action = dismiss)
                NotebookButton("Guardar cambios", accent, enabled = changed,
                    modifier = Modifier.weight(1.5f).background(accent.copy(alpha = .14f), tile), action = ::submit)
            }
        }
        }
    }
}

@Composable
private fun Label(text: String, tint: Color, modifier: Modifier = Modifier) {
    BasicText(text, modifier, style = TextStyle(color = tint, fontSize = 14.sp, lineHeight = 19.sp,
        fontWeight = FontWeight.Medium))
}

@Composable
private fun NotebookButton(
    text: String, tint: Color, enabled: Boolean = true, description: String = text,
    modifier: Modifier = Modifier, action: () -> Unit
) {
    Box(modifier.clip(tile).studioFocus(tile, tint).pointerHoverIcon(PointerIcon.Hand)
        .clickable(enabled = enabled, role = Role.Button, onClick = action)
        .sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        BasicText(text, Modifier.clearAndSetSemantics { contentDescription = description },
            style = TextStyle(color = tint.copy(alpha = if (enabled) 1f else .45f),
                fontSize = if (text.length == 1) 24.sp else 15.sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center))
    }
}
