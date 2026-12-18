// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.terminal.PrivateIme
import org.nivoshell.penguinshell.ui.terminal.keypadEnter

private val edge = RoundedCornerShape(15.dp)
private val hintStyle = TextStyle(color = Color(0xffbbc7dc), fontSize = 14.sp, lineHeight = 20.sp)

@Composable
internal fun WorkOutput(vm: TerminalViewModel, accent: Color, modifier: Modifier = Modifier) {
    if (vm.tabs.index != 0 || vm.vtScreen != null || vm.linuxPassword || vm.linuxSetupUser != null ||
        vm.pendingConfirm != null || vm.clearFading) {
        BasicText("Vuelve a la terminal principal cuando esté libre para consultar la salida.",
            modifier.verticalScroll(rememberScrollState()).padding(12.dp), style = hintStyle)
        return
    }

    var input by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val term = input.trim()
    val looking = term.isNotEmpty() || errors
    val keyboard = LocalSoftwareKeyboardController.current
    val requester = remember { FocusRequester() }
    val snapshot = remember(vm, revision, looking) {
        if (looking) WorkOutputSnapshot.capture(vm.lines) else null
    }
    fun refresh() { keyboard?.hide(); revision++ }
    Column(modifier.onPreviewKeyEvent { e ->
        if (!e.isCtrlPressed || e.isAltPressed || (e.key != Key.F && e.key != Key.R)) false
        else {
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) {
                if (e.key == Key.F) requester.requestFocus() else refresh()
            }
            true
        }
    }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            var focused by remember { mutableStateOf(false) }
            PrivateIme {
                BasicTextField(
                    value = input,
                    onValueChange = { next ->
                        if (next.length <= WorkOutputSnapshot.MAX_QUERY) {
                            val clean = WorkOutputSnapshot.plain(next)
                            if (clean.length <= WorkOutputSnapshot.MAX_QUERY) input = clean
                        }
                    },
                    modifier = Modifier.weight(1f).focusRequester(requester).onFocusChanged { focused = it.isFocused }
                        .background(Color(0xff0a1220), edge)
                        .border(1.dp, if (focused) accent else Color.White.copy(.18f), edge)
                        .semantics { contentDescription = "Buscar en la salida" }
                        .keypadEnter { keyboard?.hide() }
                        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 10.dp),
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    decorationBox = { field ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) BasicText("Buscar en la salida", style = hintStyle,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            field()
                        }
                    }
                )
            }
            if (input.isNotEmpty()) OutputAction("Limpiar", accent) { input = "" }
        }
        // Scope every result and its selection to one snapshot and exact query.
        val rows = if (snapshot != null) key(snapshot) {
            val parsed by produceState<List<WorkOutputLine>?>(null) {
                value = withContext(Dispatchers.Default) { snapshot.read() }
            }
            val lines = parsed
            if (lines == null) null else key(term, errors) {
                val matches by produceState<List<WorkOutputLine>?>(null) {
                    if (term.isNotEmpty()) delay(85)
                    value = withContext(Dispatchers.Default) { lines.outputMatches(term, errors) }
                }
                matches
            }
        } else null
        key(snapshot, term, errors) {
            var selected by remember { mutableStateOf<Int?>(null) }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item("actions") {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicText("Solo errores", Modifier.clip(edge).studioFocus(edge, accent)
                            .background(if (errors) accent else Color.White.copy(.08f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .toggleable(errors, role = Role.Checkbox) { errors = it; keyboard?.hide() }
                            .heightIn(min = 48.dp).padding(12.dp),
                            style = hintStyle.copy(color = if (errors) Color(0xff080e19) else Color.White,
                                fontWeight = FontWeight.SemiBold))
                        if (looking) OutputAction("Actualizar", accent, ::refresh)
                    }
                }
                item("status") {
                    val status = when {
                        snapshot == null -> "Escribe para buscar en las últimas 500 líneas de la terminal principal. " +
                            "«Solo errores» muestra los que marca el launcher."
                        rows == null -> "Buscando…"
                        rows.isEmpty() -> "Sin coincidencias"
                        rows.size == 1 -> "1 línea"
                        else -> "${rows.size} líneas · Más recientes primero"
                    }
                    val skipped = snapshot?.skipped ?: 0
                    BasicText(status + if (skipped > 0) " · Se omitieron $skipped por tamaño" else "",
                        Modifier.padding(6.dp), style = hintStyle)
                }
                if (rows != null) items(rows, key = { it.number }) { row ->
                    OutputRow(row, term, selected == row.number, accent) {
                        keyboard?.hide()
                        selected = if (selected == row.number) null else row.number
                    }
                }
            }
        }
    }
}

@Composable
private fun OutputAction(label: String, accent: Color, onClick: () -> Unit) {
    Box(Modifier.clip(edge).background(accent.copy(.1f)).studioFocus(edge, accent)
        .pointerHoverIcon(PointerIcon.Hand).clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        BasicText(label, style = hintStyle.copy(color = accent, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun OutputRow(row: WorkOutputLine, term: String, expanded: Boolean, accent: Color, toggle: () -> Unit) {
    val context = LocalContext.current
    val text = remember(row, term, expanded, accent) {
        val content = if (expanded) row.text else row.preview(term)
        buildAnnotatedString {
            append(content)
            val index = content.indexOf(term, ignoreCase = true)
            if (term.isNotEmpty() && index >= 0) addStyle(
                SpanStyle(color = Color(0xff090f1a), background = accent, fontWeight = FontWeight.Bold),
                index, index + term.length
            )
        }
    }
    Column(Modifier.fillMaxWidth().clip(edge).background(Color.White.copy(.06f))
        .border(1.dp, if (expanded) accent else Color.Transparent, edge)) {
        Column(Modifier.fillMaxWidth().studioFocus(edge, accent).pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClickLabel = if (expanded) "Contraer" else "Ver línea y opciones", role = Role.Button,
                onClick = toggle).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val label = if (row.error) "Error · ${row.number}" else "Línea ${row.number}"
            BasicText(label, style = hintStyle.copy(color = if (row.error) Color(0xffffb3ac) else accent))
            BasicText(text, style = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace,
                fontSize = 14.sp, lineHeight = 20.sp), maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis)
        }
        if (expanded) {
            var message by remember { mutableStateOf("") }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                OutputAction("Copiar línea", accent) {
                    message = if (copyOutput(context, row.text)) "Línea copiada" else "No se pudo copiar la línea"
                }
                if (message.isNotEmpty()) BasicText(message,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = hintStyle)
            }
        }
    }
}

internal fun copyOutput(context: Context, text: String): Boolean = runCatching {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    val clip = ClipData.newPlainText("Penguin Shell", text)
    clip.description.extras = PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
    clipboard.setPrimaryClip(clip)
    true
}.getOrDefault(false)
