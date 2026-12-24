// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The clear button and the dismiss control have a full-size, stationary hit area. */
@Composable
internal fun MobileDismissButton(label: String, accent: Color, animated: Boolean, click: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val compression = animateFloatAsState(
        if (pressed) 1f else 0f, label = "Cerrar",
        animationSpec = if (!animated) snap() else if (pressed) tween(65)
            else spring(dampingRatio = .5f, stiffness = 620f)
    )
    Canvas(Modifier.size(48.dp).studioFocus(CircleShape, accent)
        .semantics { contentDescription = label }
        .pointerHoverIcon(PointerIcon.Hand)
        .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = click)
    ) {
        val t = compression.value
        val radius = 14.dp.toPx() * (1f - .14f * t)
        val ink = lerp(Color(0xffdce5ef), accent, t.coerceIn(0f, 1f))
        drawCircle(ink.copy(((if (hovered) .17f else .09f) + .11f * t).coerceIn(0f, 1f)), radius)
        val d = radius * .305f
        val a = Offset(d, d)
        val b = Offset(d, -d)
        val w = 1.65f.dp.toPx()
        drawLine(ink, center - a, center + a, w, StrokeCap.Round)
        drawLine(ink, center - b, center + b, w, StrokeCap.Round)
    }
}

// Both editors cap the stored text at 100 UTF-16 units. Copy only the needed
// prefix of a paste, keeping supplementary code points intact at the cutoff.
internal fun mobileSearchText(text: String): String {
    val limit = 100
    if (text.length <= limit && text.none { it.isISOControl() || it.isSurrogate() }) return text
    return buildString(minOf(limit, text.length)) {
        var index = 0
        while (index < text.length && length < limit) {
            val point = text.codePointAt(index)
            val width = Character.charCount(point)
            index += width
            if (Character.isISOControl(point) || point in 0xD800..0xDFFF) continue
            if (length + width > limit) break
            appendCodePoint(point)
        }
    }
}

/** A null count means ranked suggestions. A drawer count is the actual number of matches. */
@Composable
internal fun MobileSearchField(
    query: String, count: Int?, accent: Color, animated: Boolean, focus: FocusRequester,
    onQuery: (String) -> Unit, onSubmit: () -> Unit, onClose: () -> Unit,
    editModifier: Modifier = Modifier, closable: Boolean = true
) {
    val muted = GlassInk.soft
    val quiet = query.isBlank()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val compact = maxWidth < 270.dp * scale || count != null && maxWidth < 334.dp * scale
        val showLens = maxWidth >= 148.dp + (if (count != null) 50.dp * scale else 0.dp)
        Row(Modifier.fillMaxWidth().padding(start = if (showLens) 14.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (showLens) {
                Canvas(Modifier.size(21.dp)) {
                    val stroke = 1.9.dp.toPx()
                    val c = Offset(size.width * .42f, size.height * .42f)
                    drawCircle(accent, size.width * .32f, c, style = Stroke(stroke))
                    drawLine(accent, Offset(size.width * .65f, size.height * .65f),
                        Offset(size.width * .92f, size.height * .92f), stroke, StrokeCap.Round)
                }
                Spacer(Modifier.width(11.dp))
            }
            BasicTextField(
                value = query,
                onValueChange = { onQuery(mobileSearchText(it)) },
                modifier = Modifier.weight(1f).then(editModifier).focusRequester(focus)
                    .semantics { contentDescription = "Buscar aplicaciones" },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { input ->
                    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) BasicText(if (compact) "Buscar" else "Buscar aplicación",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = TextStyle(color = muted, fontSize = 17.sp))
                        input()
                    }
                }
            )
            if (count != null) {
                val ink = if (quiet || count == 0) muted else accent
                BasicText(count.toString(),
                    Modifier.padding(start = 4.dp)
                        .background(ink.copy(.11f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp)
                        .clearAndSetSemantics {
                            liveRegion = LiveRegionMode.Polite
                            contentDescription = if (count == 1) "Una aplicación" else "$count aplicaciones"
                        },
                    maxLines = 1,
                    style = TextStyle(color = ink, fontWeight = FontWeight.Medium, fontSize = 13.sp))
            }
            if (closable) MobileDismissButton(if (query.isEmpty()) "Cerrar búsqueda" else "Borrar búsqueda",
                accent, animated, onClose)
        }
    }
}

/**
 * The search bar of the drawer. It is always in sight, next to the thumb, and rides on top of the
 * keyboard. The balls that match stay in the same live simulation. [ask] grows when a gesture or
 * a key wants to write without touching the bar.
 */
@Composable
internal fun MobileDrawerBar(
    query: String, count: Int, accent: Color, ask: Int, onFocus: (Boolean) -> Unit, onQuery: (String) -> Unit,
    onSubmit: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier, animated: Boolean = true,
    handy: @Composable (() -> Unit)? = null
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val owner = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val entry = remember(animated) { Animatable(if (animated) 0f else 1f) }
    val lift = animateFloatAsState(if (focused) 1f else 0f, if (animated) GlassMotion.arrive() else snap(), label = "Barra")
    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 540.dp).fillMaxWidth().sheet(RoundedCornerShape(28.dp)) {
            val t = entry.value
            alpha = t.coerceIn(0f, 1f)
            translationY = 34.dp.toPx() * (1f - t)
            scaleX = .92f + .08f * t + .012f * lift.value
            scaleY = scaleX
        }.background(Color.White.copy(alpha = .05f)).padding(2.dp)) {
            if (handy != null && query.isBlank()) handy()
            if (count == 0 && query.isNotBlank()) BasicText("Ninguna aplicación coincide",
                Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 20.dp),
                style = TextStyle(color = GlassInk.soft, fontSize = 14.sp))
            MobileSearchField(query, count.takeIf { query.isNotBlank() }, accent, animated, focus, onQuery, onSubmit,
                closable = focused || query.isNotEmpty(),
                editModifier = Modifier.onFocusChanged {
                    focused = it.isFocused
                    onFocus(it.isFocused)
                },
                onClose = {
                    if (query.isEmpty()) {
                        keyboard?.hide()
                        owner.clearFocus()
                    }
                    onClose()
                })
        }
    }
    if (!LocalInspectionMode.current) LaunchedEffect(ask) {
        if (ask > 0) {
            focus.requestFocus()
            keyboard?.show()
        }
    }
    LaunchedEffect(entry) {
        if (animated) {
            delay(70)
            entry.animateTo(1f, GlassMotion.arrive())
        }
    }
}
