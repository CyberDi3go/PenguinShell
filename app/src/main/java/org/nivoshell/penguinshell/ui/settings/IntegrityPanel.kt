// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.PersistableBundle
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.ui.terminal.PrivateIme

private val tile = RoundedCornerShape(16.dp)
private val caption = TextStyle(color = Color(0xffbbc7dc), fontSize = 14.sp, lineHeight = 19.sp)
private val ink = Color(0xfff3f5ff)
private val warning = Color(0xffffb3ac)
private val code = caption.copy(color = ink, fontFamily = FontFamily.Monospace, lineHeight = 21.sp)

/** In-memory only. Switching tabs should not force another read of a large file. */
internal class VerificationState {
    var first by mutableStateOf<IntegrityFile?>(null)
    var second by mutableStateOf<IntegrityFile?>(null)
    var active by mutableStateOf<IntegrityReader?>(null)
    var error by mutableStateOf<String?>(null)
    var reference by mutableStateOf("")
        private set
    var fromFile by mutableStateOf(false)
        private set
    val expected by derivedStateOf { IntegrityModel.parse(reference) }

    fun setReference(text: String, fromFile: Boolean = false) {
        reference = text
        this.fromFile = fromFile
    }

    fun reset(original: IntegrityFile? = null) {
        first = original
        second = null
        setReference("")
        error = null
    }
}

private enum class ReadTarget { Original, Comparison, Reference }

/** A verification lives only while the files window is open. Never monitor the clipboard. */
@Composable
internal fun IntegrityPanel(accent: Color, modifier: Modifier, state: VerificationState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val scroll = rememberScrollState()
    var first by state::first
    var second by state::second
    var active by state::active
    var error by state::error
    DisposableEffect(state) {
        onDispose {
            active?.cancel()
            active = null
        }
    }

    fun read(uri: Uri?, target: ReadTarget) {
        if (uri == null || active != null) return
        if (target != ReadTarget.Original && first == null) {
            error = "Vuelve a elegir el primer archivo para comparar."
            return
        }
        error = null
        when (target) {
            ReadTarget.Original -> state.reset()
            ReadTarget.Comparison -> second = null
            ReadTarget.Reference -> state.setReference("")
        }
        val reader = IntegrityReader()
        active = reader
        scope.launch { scroll.scrollTo(0) }
        scope.launch {
            try {
                if (target == ReadTarget.Reference) {
                    val result = reader.reference(context.contentResolver, uri)
                    if (active === reader) state.setReference(result, fromFile = true)
                } else {
                    val result = reader.read(context.contentResolver, uri)
                    if (active === reader) {
                        if (target == ReadTarget.Comparison) second = result else first = result
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (active === reader) error = if (target == ReadTarget.Reference)
                    "Elige un archivo de texto de hasta 4 KiB con una sola huella SHA-256."
                else "No se pudo leer el archivo completo. Vuelve a elegirlo."
            } finally {
                if (active === reader) active = null
            }
        }
    }

    val primary = rememberLauncherForActivityResult(IntegrityDocument) { read(it, ReadTarget.Original) }
    val comparison = rememberLauncherForActivityResult(IntegrityDocument) { read(it, ReadTarget.Comparison) }
    val reference = rememberLauncherForActivityResult(IntegrityDocument) { read(it, ReadTarget.Reference) }
    fun pick(target: ReadTarget) {
        focus.clearFocus()
        error = null
        try {
            val picker = when (target) {
                ReadTarget.Original -> primary
                ReadTarget.Comparison -> comparison
                ReadTarget.Reference -> reference
            }
            picker.launch(arrayOf("*/*"))
        } catch (_: RuntimeException) {
            error = "No se pudo abrir el selector de archivos de Android."
            scope.launch { scroll.scrollTo(0) }
        }
    }

    Column(
        modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BasicText("Verificar con SHA-256", Modifier.semantics { heading() },
            style = caption.copy(color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold))
        error?.let { Status(it, warning) }
        val file = first
        val other = second
        val reader = active
        if (reader != null) {
            DocumentProgress(reader, "Leyendo archivo", accent)
            Action("Cancelar lectura", accent) {
                reader.cancel()
                active = null
            }
        } else if (file == null) {
            BasicText("Calcula la huella de un archivo y compárala con la publicada por su autor o con otra copia.",
                style = caption)
            Action("Elegir archivo de Android", accent) { pick(ReadTarget.Original) }
        } else if (other != null) {
            val same = file.digest == other.digest
            Status(if (same) "Los dos archivos tienen la misma huella" else "Los archivos son diferentes",
                if (same) Color(0xff88e5bd) else warning)
        }
        if (file != null) {
            if (reader == null && state.fromFile) ReferenceResult(state)
            Fingerprint(file, if (file.fromDebian) "Original de Debian" else "Archivo original", accent)
            if (other != null) Fingerprint(other, "Segundo archivo", accent)
            if (reader == null) {
                Action(if (other == null) "Comparar con un archivo de Android" else "Cambiar segundo archivo", accent) {
                    pick(ReadTarget.Comparison)
                }
                ExpectedHash(state, accent) { pick(ReadTarget.Reference) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("Cambiar original", accent, Modifier.weight(1f)) { pick(ReadTarget.Original) }
                    Action("Limpiar todo", ink, Modifier.weight(1f)) {
                        focus.clearFocus()
                        state.reset()
                    }
                }
            }
        }
        BasicText("El cálculo se hace en el móvil, sin guardar archivos ni historial. Una coincidencia solo es útil si confías en la referencia.",
            style = caption)
    }
}

@Composable
internal fun DocumentProgress(operation: DocumentOperation, label: String, accent: Color) {
    val context = LocalContext.current
    val progress by operation.progress.collectAsState()
    val bytes = Formatter.formatFileSize(context, progress.bytes)
    if (progress.size > 0) {
        val fraction = (progress.bytes.toDouble() / progress.size).toFloat().coerceIn(0f, 1f)
        BasicText("$label · $bytes de ${Formatter.formatFileSize(context, progress.size)}", style = caption)
        Box(Modifier.fillMaxWidth().height(6.dp).clip(tile).background(Color.White.copy(alpha = .15f))
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) }) {
            Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(accent))
        }
    } else {
        BasicText("$label · $bytes", style = caption)
    }
}

@Composable
private fun Fingerprint(file: IntegrityFile, title: String, accent: Color) {
    val context = LocalContext.current
    var notice by remember(file) { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(1800)
            notice = null
        }
    }
    Column(
        Modifier.fillMaxWidth().background(Color.White.copy(alpha = .06f), tile).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        BasicText("$title · ${Formatter.formatFileSize(context, file.digest.bytes)}", style = caption)
        file.name?.let {
            BasicText(it, style = caption.copy(color = ink, fontWeight = FontWeight.SemiBold),
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BasicText(file.digest.hex.chunked(8).joinToString(" "), style = code)
        Action(notice ?: "Copiar SHA-256", accent, Modifier.semantics {
            contentDescription = "$title · ${notice ?: "Copiar SHA-256"}"
            liveRegion = LiveRegionMode.Polite
        }) {
            val copied = try {
                context.getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                    val clip = ClipData.newPlainText("SHA-256", file.digest.hex)
                    clip.description.extras = PersistableBundle().apply {
                        putBoolean("android.content.extra.IS_SENSITIVE", true)
                    }
                    clipboard.setPrimaryClip(clip)
                } != null
            } catch (_: RuntimeException) {
                false
            }
            notice = if (copied) "Huella copiada" else "No se pudo copiar"
        }
    }
}

@Composable
private fun ExpectedHash(state: VerificationState, accent: Color, pick: () -> Unit) {
    val focus = LocalFocusManager.current
    val query = state.reference
    var rejected by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    BasicText("Huella de referencia del original", style = caption.copy(color = ink, fontWeight = FontWeight.SemiBold))
    PrivateIme {
        BasicTextField(
            value = query,
            onValueChange = {
                rejected = it.length > IntegrityModel.MAX_INPUT
                state.setReference(if (rejected) "" else it)
            },
            modifier = Modifier.fillMaxWidth().background(GlassInk.well, tile)
                .border(1.dp, if (focused) accent else accent.copy(alpha = .42f), tile)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Huella SHA-256 de referencia" }.padding(12.dp),
            minLines = 2, maxLines = 4,
            textStyle = code,
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) BasicText("Pega 64 dígitos hexadecimales o una línea de sha256sum", style = caption)
                    input()
                }
            }
        )
    }
    when {
        rejected -> Status("Entrada demasiado larga. Pega una sola huella.", warning)
        query.isEmpty() -> Unit
        state.expected == null -> Status("Se necesitan 64 dígitos del 0 al 9 o de la A a la F.", warning)
        !state.fromFile -> ReferenceResult(state)
        else -> Unit
    }
    Action("Abrir archivo .sha256", accent, click = pick)
    if (query.isNotEmpty() || rejected) {
        Action("Borrar referencia", ink) {
            state.setReference("")
            rejected = false
        }
    }
}

@Composable
private fun ReferenceResult(state: VerificationState) {
    val file = state.first ?: return
    val expected = state.expected ?: return
    val matches = expected == file.digest.hex
    Status(if (matches) "La referencia coincide con el original" else "La referencia no coincide con el original",
        if (matches) Color(0xff88e5bd) else warning)
}

@Composable
private fun Status(message: String, color: Color) {
    BasicText(message, Modifier.fillMaxWidth().background(color.copy(alpha = .12f), tile)
        .padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = caption.copy(color = color, fontWeight = FontWeight.SemiBold))
}

@Composable
private fun Action(text: String, color: Color, modifier: Modifier = Modifier, click: () -> Unit) {
    Box(modifier.fillMaxWidth().pressBounce(depth = .025f).clip(tile).background(color.copy(alpha = .11f))
        .studioFocus(tile, color).pointerHoverIcon(PointerIcon.Hand)
        .clickable(role = Role.Button, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center) {
        BasicText(text, style = caption.copy(color = color, fontWeight = FontWeight.SemiBold))
    }
}
