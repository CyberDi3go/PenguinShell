// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.*
import org.nivoshell.penguinshell.api.HomeEntry
import org.nivoshell.penguinshell.api.HomeListing
import org.nivoshell.penguinshell.api.HomeSpaceException
import org.nivoshell.penguinshell.ui.AppDependencies

private val fileShape = RoundedCornerShape(15.dp)
private val secondary = TextStyle(color = Color(0xffbecde2), fontSize = 14.sp, lineHeight = 19.sp)
private val primary = secondary.copy(color = Color(0xfff3f6fe), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)

/** Retain the selected directory only for this window. Never persist file or grant identities. */
private class ExchangeSession {
    var listing by mutableStateOf<HomeListing?>(null)
    var selected by mutableStateOf<HomeEntry?>(null)
    var digest by mutableStateOf<String?>(null)
    var task by mutableStateOf<ExchangeCopy?>(null)
    var message by mutableStateOf<String?>(null)
}

@Composable
internal fun WorkFiles(accent: Color, modifier: Modifier, initialVerify: Boolean = false,
                      onBusyChange: (Boolean) -> Unit = {}) {
    var verify by remember(initialVerify) { mutableStateOf(initialVerify) }
    val exchange = remember { ExchangeSession() }
    val verification = remember { VerificationState() }
    val list = rememberLazyListState()
    val busy = exchange.task != null || verification.active != null
    val writing = exchange.task?.hashing == false
    val reportBusy by rememberUpdatedState(onBusyChange)
    DisposableEffect(writing) {
        if (writing) reportBusy(true)
        onDispose { if (writing) reportBusy(false) }
    }
    val focus = LocalFocusManager.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(fileShape).background(Color.White.copy(.06f))) {
            listOf("Intercambio", "Verificar SHA-256").forEachIndexed { index, label ->
                val selected = verify == (index == 1)
                Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp).clip(fileShape)
                    .background(if (selected) accent.copy(.16f) else Color.Transparent)
                    .studioFocus(fileShape).pointerHoverIcon(PointerIcon.Hand)
                    .selectable(selected, enabled = !busy, role = Role.Tab) {
                        focus.clearFocus()
                        verify = index == 1
                    }.padding(6.dp), contentAlignment = Alignment.Center) {
                    BasicText(label, style = primary.copy(textAlign = TextAlign.Center, color = when {
                        selected -> accent
                        busy -> secondary.color.copy(alpha = .55f)
                        else -> secondary.color
                    }))
                }
            }
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        if (verify) IntegrityPanel(accent, body, verification)
        else ExchangePanel(accent, body, exchange, list) { file ->
            focus.clearFocus()
            verification.reset(file)
            verify = true
        }
    }
}

@Composable
private fun ExchangePanel(accent: Color, modifier: Modifier, session: ExchangeSession, list: LazyListState,
                          compare: (IntegrityFile) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var listing by session::listing
    var selected by session::selected
    val picker = remember { ExchangePicker() }
    var choosingExport by remember { mutableStateOf(false) }
    var message by session::message
    var digest by session::digest
    var loading by remember { mutableStateOf(false) }
    var task by session::task
    val enabled = task == null && !loading && !picker.active
    DisposableEffect(Unit) { onDispose { task?.cancel() } }

    fun load(path: List<HomeEntry> = emptyList(), key: Any? = null, feedback: String? = null) {
        if (loading || picker.active) return
        loading = true
        selected = null
        digest = null
        message = feedback
        scope.launch {
            try {
                listing = withContext(Dispatchers.IO) {
                    AppDependencies.linuxProvider.withDocuments { it.list(path, key) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                listing = null
                message = feedback ?: if (key == null)
                    "Abre Debian y completa la configuración de tu usuario. Si hay una copia en curso, espera a que termine."
                else "La carpeta ya no está disponible. Vuelve a tu carpeta personal."
            } finally { loading = false }
            list.scrollToItem(0)
        }
    }
    LaunchedEffect(Unit) { if (listing == null) load() }

    fun transfer(folder: HomeListing, file: HomeEntry?, uri: Uri?) {
        if (task != null || loading) return
        val op = ExchangeCopy(folder, file, uri)
        val previousHash = if (op.outgoing && file == selected) digest else null
        message = null
        digest = null
        task = op
        scope.launch { list.scrollToItem(0) }
        scope.launch {
            try {
                val result = op.perform(context.contentResolver)
                when {
                    op.hashing -> digest = result
                    op.outgoing -> {
                        choosingExport = false
                        digest = previousHash
                        message = "Copia guardada en Android."
                    }
                    else -> load(folder.path, folder.homeKey, "Copiado a Debian · $result")
                }
            } catch (e: CancellationException) {
                if (!isActive) throw e
                message = if (op.outgoing) "Copia cancelada. Revisa el archivo de destino en Android." else "Operación cancelada."
            } catch (_: HomeSpaceException) {
                message = "Queda poco espacio en el móvil. Libera espacio y vuelve a intentarlo."
            } catch (_: Exception) {
                message = when {
                    op.outgoing -> "Copia incompleta. Revisa el destino en Android y actualiza la lista."
                    op.hashing -> "No se pudo leer el archivo completo. Actualiza la lista."
                    else -> "No se pudo copiar. Comprueba el nombre, el espacio disponible y la carpeta de destino."
                }
            } finally { task = null }
        }
    }

    fun picked(uri: Uri?, export: Boolean) {
        // Cancellation leaves the user in the same folder, ready to retry.
        val request = picker.finish(listing, export, cancelled = uri == null)
        if (uri != null && request != null) transfer(request.folder, request.source, uri)
    }
    val open = rememberLauncherForActivityResult(IntegrityDocument) { picked(it, false) }
    val create = rememberLauncherForActivityResult(SaveInAndroid) { picked(it, true) }
    fun choose(file: HomeEntry?) {
        if (task != null || loading || !picker.start(listing, file)) return
        try {
            if (file == null) open.launch(arrayOf("*/*")) else create.launch(file.name)
        } catch (_: RuntimeException) {
            picker.finish(listing, export = file != null, cancelled = true)
            message = "No se pudo abrir el selector de Android."
            scope.launch { list.scrollToItem(0) }
        }
    }
    fun copy(value: String) {
        message = if (copyOutput(context, value)) "Copiado al portapapeles" else "No se pudo copiar"
        scope.launch { list.scrollToItem(0) }
    }
    val folder = listing
    val path = folder?.path.orEmpty()
    val current = task
    val hash = digest
    fun reload() = load(path, folder?.homeKey)
    LazyColumn(modifier.onPreviewKeyEvent { e ->
        if (e.key != Key.F5 || !enabled) false else {
            if (e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0) reload()
            true
        }
    }, state = list, verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 10.dp)) {
        item("location") {
            Column(Modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                BasicText(if (choosingExport) "Guardar en Android" else "Carpeta personal de Debian",
                    Modifier.semantics { heading() }, style = primary)
                BasicText(if (path.isEmpty()) "~/" else "~/" + path.joinToString("/") { it.name },
                    style = secondary.copy(color = accent, fontFamily = FontFamily.Monospace),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (current == null && folder != null)
                    BasicText(if (choosingExport)
                        "Toca un archivo de Debian y elige dónde guardar la copia en Android."
                    else "La terminal y Xfce comparten esta carpeta. Tú eliges qué archivo copiar.",
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = secondary)
                message?.let {
                    BasicText(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = secondary.copy(color = accent))
                }
                if (loading) BasicText("Leyendo carpeta…", style = secondary)
                if (current != null) {
                    val label = when {
                        current.hashing -> "Calculando SHA-256"
                        current.outgoing -> "Guardando en Android"
                        else -> "Copiando a Debian"
                    }
                    DocumentProgress(current, label, accent)
                    DocumentButton("Cancelar", accent, true, Modifier.fillMaxWidth()) { current.cancel() }
                }
                val original = selected
                if (hash != null && original != null) {
                    BasicText("SHA-256 · " + original.name, style = primary)
                    BasicText(hash.chunked(8).joinToString(" "), style = secondary.copy(fontFamily = FontFamily.Monospace))
                    DocumentButton("Comparar con Android o una huella", accent, enabled, Modifier.fillMaxWidth(), true) {
                        compare(IntegrityFile(original.name, IntegrityDigest(hash, original.size), fromDebian = true))
                    }
                    DocumentButton("Copiar SHA-256", accent, enabled, Modifier.fillMaxWidth()) { copy(hash) }
                }
            }
        }
        if (current == null) {
            item("actions") {
                if (choosingExport) {
                    DocumentButton("Cancelar selección", accent, enabled, Modifier.fillMaxWidth()) {
                        choosingExport = false
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val button = Modifier.weight(1f).fillMaxHeight()
                        DocumentButton("Importar desde Android", accent, enabled && folder != null, button, true) { choose(null) }
                        DocumentButton("Guardar en Android", accent, enabled && folder != null, button, true) {
                            selected = null
                            digest = null
                            message = null
                            choosingExport = true
                            scope.launch { list.scrollToItem(0) }
                        }
                    }
                }
            }
            item("navigate") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (folder != null && path.isNotEmpty()) {
                        DocumentButton("Subir", accent, enabled, Modifier.weight(1f)) { load(path.dropLast(1), folder.homeKey) }
                        DocumentButton("Inicio", accent, enabled, Modifier.weight(1f)) { load() }
                    }
                    DocumentButton(if (folder == null) "Reintentar" else "Actualizar", accent, enabled, Modifier.weight(1.5f)) { reload() }
                }
            }
        }
        if (folder != null && !loading) {
            if (folder.limited || folder.entries.isEmpty()) item("notice") {
                BasicText(if (folder.limited) "Lista parcial. Usa una carpeta con menos archivos."
                    else "Esta carpeta no tiene archivos visibles.", Modifier.padding(8.dp), style = secondary)
            }
            items(folder.entries, key = { "doc/" + it.name }) { row ->
                val expanded = selected == row
                Column(Modifier.fillMaxWidth().clip(fileShape)
                    .background(if (expanded) accent.copy(.12f) else Color.White.copy(.055f))) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
                        .studioFocus(fileShape).pointerHoverIcon(PointerIcon.Hand)
                        .clickable(enabled = enabled, role = Role.Button,
                            onClickLabel = if (choosingExport && !row.folder) "Guardar en Android" else null) {
                            if (row.folder) load(path + row, folder.homeKey)
                            else if (choosingExport) choose(row)
                            else {
                                selected = if (expanded) null else row
                                message = null
                                digest = null
                            }
                        }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val ext = row.name.substringAfterLast('.', "").take(4).uppercase()
                        BasicText(if (row.folder) "DIR" else ext.ifEmpty { "•" }, Modifier.width(42.dp),
                            style = secondary.copy(color = if (row.folder) accent else Color(0xffa5cbff),
                                fontSize = 12.sp, fontFamily = FontFamily.Monospace), maxLines = 1)
                        BasicText(row.name, Modifier.weight(1f), style = primary, maxLines = if (expanded) 10 else 2,
                            overflow = TextOverflow.Ellipsis)
                        BasicText(if (row.folder) "›" else Formatter.formatShortFileSize(context, row.size), style = secondary)
                    }
                    if (expanded) Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        DocumentButton("Guardar en Android", accent, enabled, Modifier.fillMaxWidth(), true) { choose(row) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            DocumentButton("Copiar ruta", accent, enabled, Modifier.weight(1f)) { copy(homeArgument(path, row)) }
                            DocumentButton("SHA-256", accent, enabled, Modifier.weight(1f)) { transfer(folder, row, null) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentButton(label: String, accent: Color, enabled: Boolean, modifier: Modifier = Modifier,
                           prominent: Boolean = false, click: () -> Unit) {
    val foreground = when { !enabled -> secondary.color.copy(.58f); prominent -> Color(0xff071525); else -> accent }
    Box(modifier.heightIn(min = 48.dp).pressBounce(enabled).clip(fileShape)
        .background(if (prominent && enabled) accent else accent.copy(if (enabled) .12f else .045f))
        .studioFocus(fileShape).pointerHoverIcon(PointerIcon.Hand)
        .clickable(enabled, role = Role.Button, onClick = click).padding(8.dp), contentAlignment = Alignment.Center) {
        BasicText(label, style = primary.copy(color = foreground, fontSize = 14.sp, textAlign = TextAlign.Center))
    }
}
