// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.nivoshell.penguinshell.ui.terminal.PrivateIme

private val paper = Color(0xfff3f5ff)
private val caption = Color(0xffbbc7dc)
private val toolShape = RoundedCornerShape(16.dp)
private val smallType = TextStyle(color = caption, fontSize = 14.sp, lineHeight = 19.sp)
private val codeType = TextStyle(color = paper, fontSize = 16.sp, lineHeight = 22.sp,
    fontFamily = FontFamily.Monospace)

/** Keep the calculation when consulting another tab, but never in saved state or shell history. */
internal class CalculationDraft {
    val value = mutableStateOf(TextFieldValue())
    val rejected = mutableStateOf(false)
}

@Composable
internal fun WorkTools(accent: Color, draft: CalculationDraft, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val requester = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var focused by remember { mutableStateOf(false) }
    var field by draft.value
    var rejected by draft.rejected
    DisposableEffect(draft) {
        onDispose {
            val value = draft.value.value
            if (value.composition != null) draft.value.value = value.copy(composition = null)
        }
    }
    val answer = remember(field.text, rejected) {
        if (rejected) WorkToolsAnswer(hint = "La entrada supera los ${WorkToolsEngine.LIMIT} caracteres. Se conserva el texto anterior.")
        else WorkToolsEngine.query(field.text)
    }
    var feedback by remember(field.text, rejected) { mutableStateOf<Pair<Int, Boolean>?>(null) }
    LaunchedEffect(field.text, rejected) { scroll.scrollTo(0) }
    LaunchedEffect(feedback) {
        if (feedback != null) {
            delay(1800)
            feedback = null
        }
    }
    fun insert(text: String) {
        rejected = false
        field = TextFieldValue(text, TextRange(text.length))
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().background(GlassInk.well, toolShape)
                .border(1.dp, if (focused) accent else accent.copy(alpha = .42f), toolShape)
                .padding(start = 14.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PrivateIme {
                BasicTextField(
                    value = field,
                    onValueChange = { edit ->
                        rejected = edit.text.length > WorkToolsEngine.LIMIT
                        if (!rejected) field = edit
                    },
                    modifier = Modifier.weight(1f).focusRequester(requester)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = "Cálculo, unidades, permisos o fecha" }
                        .heightIn(min = 50.dp).padding(vertical = 12.dp),
                    singleLine = true,
                    cursorBrush = SolidColor(accent),
                    textStyle = codeType,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide(); focus.clearFocus() }),
                    decorationBox = { input ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (field.text.isEmpty()) BasicText(
                                "12 GiB / 100 Mbps", style = codeType.copy(color = caption),
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            input()
                        }
                    }
                )
            }
            if (field.text.isNotEmpty() || rejected) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape, accent)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = "Borrar entrada" }
                        .clickable(role = Role.Button) { insert(""); requester.requestFocus() },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.size(14.dp)) {
                        drawLine(caption, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx())
                        drawLine(caption, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx())
                    }
                }
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            answer.values.forEachIndexed { index, result ->
                val copied = feedback?.takeIf { it.first == index }?.second
                val label = when (copied) {
                    true -> "Copiado · ${result.label}"
                    false -> "No se pudo copiar"
                    null -> result.label
                }
                ToolCard(label, result.text, accent, primary = index == 0, copy = true, announce = copied != null) {
                    val success = try {
                        context.getSystemService(ClipboardManager::class.java)?.let { clipboard ->
                            val clip = ClipData.newPlainText("Penguin Shell", result.text)
                            clip.description.extras = android.os.PersistableBundle().apply {
                                putBoolean("android.content.extra.IS_SENSITIVE", true)
                            }
                            clipboard.setPrimaryClip(clip)
                        } != null
                    } catch (_: RuntimeException) {
                        false
                    }
                    feedback = index to success
                }
            }
            if (answer.values.isEmpty() && answer.hint == null) {
                BasicText("Escribe o toca un ejemplo. El cálculo es local y no se guarda en el historial.",
                    style = smallType)
            }
            answer.hint?.let { BasicText(it, style = smallType) }
            BasicText("Ejemplos editables", Modifier.padding(top = 6.dp).semantics { heading() },
                style = smallType.copy(color = paper, fontWeight = FontWeight.SemiBold))
            WorkToolsEngine.examples.forEach { (title, example) ->
                ToolCard(title, example, accent) { insert(example) }
            }
        }
    }
}

@Composable
private fun ToolCard(
    title: String, text: String, accent: Color, primary: Boolean = false,
    copy: Boolean = false, announce: Boolean = false, click: () -> Unit
) {
    val fill = if (primary) accent.copy(alpha = .13f) else Color.White.copy(alpha = .06f)
    Row(
        Modifier.fillMaxWidth().pressBounce(depth = .025f).clip(toolShape).background(fill).studioFocus(toolShape, accent)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(role = Role.Button, onClickLabel = if (copy) "Copiar resultado" else "Usar ejemplo", onClick = click)
            .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(title, Modifier.semantics { if (announce) liveRegion = LiveRegionMode.Polite },
                style = smallType.copy(color = if (primary || announce) accent else caption))
            BasicText(text, style = if (primary) codeType.copy(
                fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold
            ) else codeType)
        }
        Canvas(Modifier.size(20.dp)) {
            val u = size.width / 20
            if (copy) {
                drawRoundRect(accent, Offset(2*u, 2*u), Size(11*u, 12*u), CornerRadius(2*u), style = Stroke(1.6f*u))
                drawRoundRect(accent, Offset(7*u, 6*u), Size(11*u, 12*u), CornerRadius(2*u), style = Stroke(1.6f*u))
            } else {
                drawLine(caption, Offset(4*u, 16*u), Offset(16*u, 4*u), 1.8f*u)
                drawLine(caption, Offset(6*u, 4*u), Offset(16*u, 4*u), 1.8f*u)
                drawLine(caption, Offset(16*u, 4*u), Offset(16*u, 14*u), 1.8f*u)
            }
        }
    }
}
