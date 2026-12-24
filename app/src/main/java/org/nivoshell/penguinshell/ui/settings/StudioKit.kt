// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.terminal.PrivateIme

private val snow = GlassInk.text
private val mist = GlassInk.soft
private val night = GlassInk.night
private val stroke = GlassInk.line
internal val LocalTint = staticCompositionLocalOf { StudioAccent.Mint.color }
private val mint: Color @Composable get() = LocalTint.current
/** One soft curve and one short duration for everything that moves in the settings. */
internal val GlassEasing = CubicBezierEasing(.4f, 0f, .2f, 1f)
internal const val GLASS_MS = 150

internal fun Modifier.hand(enabled: Boolean = true) = if (enabled) pointerHoverIcon(PointerIcon.Hand) else this

@Composable
internal fun Type(text: String, size: Int = 15, color: Color = snow, weight: FontWeight = FontWeight.Normal,
                  modifier: Modifier = Modifier, mono: Boolean = false) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size.sp, lineHeight = (size + 5).sp,
        fontWeight = weight, fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif))
}

@Composable
internal fun Glass(section: StudioSection? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().pane().studioAnchor(section, paneShape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
}

@Composable
internal fun Chip(title: String, primary: Boolean = false, modifier: Modifier = Modifier, enabled: Boolean = true, click: () -> Unit) {
    // Primary actions are buttons, never a permanent "selected" state for TalkBack.
    val accent = mint
    val color = when { !enabled -> mist.copy(alpha = .58f); primary -> night; else -> snow }
    val fill = if (!enabled) Color.White.copy(alpha = .04f) else if (primary) accent else Color.White.copy(alpha = .08f)
    Box(modifier.pressBounce(enabled).clip(chipShape).background(fill)
        .studioFocus(chipShape, if (primary) night else mint)
        .hand(enabled).clickable(enabled = enabled, role = Role.Button, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center) {
        BasicText(title, style = TextStyle(color = color, fontSize = 14.sp, lineHeight = 19.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Type(title, 17, snow, FontWeight.Medium, Modifier.semantics { heading() })
}

@Composable
internal fun Segments(labels: List<String>, selection: Int, pick: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val longest = labels.maxOf { it.length }
        val cellWidth = (21f + 7.6f * longest * LocalDensity.current.fontScale).dp
        val count = when {
            maxWidth >= cellWidth * labels.size -> labels.size
            labels.size == 4 && maxWidth >= cellWidth * 2 -> 2
            else -> 1
        }
        // On a single row the selection slides. Several rows switch in place.
        val slides = count == labels.size && selection >= 0
        val position = animateFloatAsState(selection.toFloat(),
            if (LocalAnimationsEnabled.current) spring(.68f, 520f) else snap(), label = "Selección")
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val pill = RoundedCornerShape(13.dp)
        Column(Modifier.fillMaxWidth().selectableGroup().background(GlassInk.well, RoundedCornerShape(16.dp)).padding(3.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.chunked(count).forEachIndexed { row, group ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).then(if (!slides) Modifier else Modifier.drawBehind {
                    val cell = size.width / count
                    val x = cell * if (rtl) count - 1 - position.value else position.value
                    drawRoundRect(GlassInk.chosen, Offset(x, 0f), Size(cell, size.height), CornerRadius(13.dp.toPx()))
                })) {
                    group.forEachIndexed { col, title ->
                        val index = row * count + col
                        val chosen = index == selection
                        Box(Modifier.weight(1f).fillMaxHeight().pressBounce().clip(pill)
                            .background(if (chosen && !slides) GlassInk.chosen else Color.Transparent)
                            .studioFocus(pill).hand().selectable(chosen, role = Role.RadioButton) { pick(index) }
                            .heightIn(min = 48.dp).padding(horizontal = 5.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center) {
                            BasicText(title, style = TextStyle(color = if (chosen) snow else mist, fontSize = 14.sp,
                                lineHeight = 19.sp, fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.Center))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Toggle(title: String, on: Boolean, detail: String? = null, change: (Boolean) -> Unit) {
    val accent = mint
    val position = animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = if (LocalAnimationsEnabled.current) spring(.58f, 460f) else snap(),
        label = "Interruptor"
    )
    // The padding keeps the first and last lines away from the rounded corners.
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().pressBounce(depth = .02f).clip(shape).studioFocus(shape).hand()
        .toggleable(value = on, role = Role.Switch, onValueChange = change)
        .heightIn(min = 48.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Type(title, 15, snow)
            if (detail != null) Type(detail, 13, mist)
        }
        Canvas(Modifier.size(44.dp, 26.dp)) {
            val radius = size.height / 2
            val at = position.value
            val progress = at.coerceIn(0f, 1f)
            drawRoundRect(lerp(Color(0x29ffffff), accent, progress), cornerRadius = CornerRadius(radius))
            // The knob is a drop: it stretches on the way and flattens against the end where it lands.
            val r = radius - 3.5.dp.toPx()
            val past = kotlin.math.abs(at - progress)
            val half = r * (1f + .30f * kotlin.math.sin(Math.PI.toFloat() * progress) - 1.5f * past)
            val room = size.width - 2 * (3.5.dp.toPx() + half)
            val left = 3.5.dp.toPx() + room * if (layoutDirection == LayoutDirection.Rtl) 1f - progress else progress
            val tall = r * (1f + .9f * past)
            drawRoundRect(lerp(snow, night, progress), Offset(left, radius - tall), Size(2 * half, 2 * tall), CornerRadius(minOf(half, tall)))
        }
    }
}

@Composable
internal fun Step(title: String, value: Int, unit: String, range: IntRange, step: Int = 1, change: (Int) -> Unit) {
    val label = "$value$unit"
    val longest = maxOf(range.first.toString().length, range.last.toString().length) + unit.length
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep the tap targets and the width of the value stable as its digit count changes.
        val scale = LocalDensity.current.fontScale
        val labelWidth = (longest * 9f * scale + 12f).dp
        val valueAbove = maxWidth < labelWidth + 96.dp
        val stack = valueAbove || maxWidth < labelWidth + 104.dp + (title.length * 7f * scale).dp
        val shape = RoundedCornerShape(16.dp)
        @Composable
        fun Controls() {
            Row(Modifier.background(GlassInk.well, shape),
                verticalAlignment = Alignment.CenterVertically) {
                @Composable
                fun Adjust(increase: Boolean) {
                    val enabled = if (increase) value < range.last else value > range.first
                    val ink = if (enabled) snow else mist.copy(alpha = .35f)
                    Canvas(Modifier.size(48.dp).pressBounce(enabled, .14f).clip(shape)
                        .semantics { contentDescription = if (increase) "Aumentar $title" else "Reducir $title" }
                        .studioFocus(shape).hand(enabled).clickable(enabled = enabled, role = Role.Button) {
                            change((if (increase) value + step else value - step).coerceIn(range))
                        }) {
                        val dx = Offset(7.dp.toPx(), 0f)
                        val dy = Offset(0f, 7.dp.toPx())
                        drawLine(ink, center - dx, center + dx, 2.dp.toPx(), StrokeCap.Round)
                        if (increase) drawLine(ink, center - dy, center + dy, 2.dp.toPx(), StrokeCap.Round)
                    }
                }
                Adjust(false)
                if (!valueAbove) BasicText(label, Modifier.width(labelWidth).padding(vertical = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                    style = TextStyle(color = snow, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        lineHeight = 19.sp, textAlign = TextAlign.Center))
                Adjust(true)
            }
        }
        if (stack) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Type(title, 15, snow, FontWeight.Medium)
            if (valueAbove) Type(label, 15, mint, FontWeight.SemiBold,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Controls()
        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Type(title, 15, snow, FontWeight.Medium, Modifier.weight(1f).padding(end = 8.dp))
            Controls()
        }
    }
}

@Composable
internal fun CheckMark(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val u = size.width / 18
        drawLine(color, Offset(3*u, 9*u), Offset(7*u, 13*u), 2.3f*u, StrokeCap.Round)
        drawLine(color, Offset(7*u, 13*u), Offset(15*u, 5*u), 2.3f*u, StrokeCap.Round)
    }
}

@Composable
internal fun Chevron(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val u = size.width / 18f
        val dx = if (layoutDirection == LayoutDirection.Rtl) -2.5f * u else 2.5f * u
        val tip = Offset(center.x + dx, center.y)
        drawLine(color, Offset(center.x - dx, 4*u), tip, 1.9f*u, StrokeCap.Round)
        drawLine(color, Offset(center.x - dx, 14*u), tip, 1.9f*u, StrokeCap.Round)
    }
}

@Composable
internal fun SettingField(
    label: String, value: String, next: Boolean = false, invalid: Boolean = false, change: (String) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    val area = remember { BringIntoViewRequester() }
    var width by remember { mutableIntStateOf(0) }
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    // Keep the note and the button under the field above the keyboard, not only the field.
    LaunchedEffect(focused, density) {
        if (focused) snapshotFlow { ime.getBottom(density) }.collectLatest {
            // The keyboard sends its height on every frame. Move once, when it stops.
            delay(80)
            area.bringIntoView(with(density) { Rect(0f, 0f, width.toFloat(), 140.dp.toPx()) })
        }
    }
    PrivateIme {
        BasicTextField(value, change,
            Modifier.fillMaxWidth().bringIntoViewRequester(area).onSizeChanged { width = it.width }
                .onFocusChanged { focused = it.isFocused }
                .background(GlassInk.well, shape)
                .border(1.dp, if (invalid) GlassInk.alert else if (focused) mint else stroke, shape)
                .heightIn(min = 48.dp).padding(15.dp).semantics {
                    contentDescription = label
                    if (invalid) this.error("Revisa el campo $label")
                },
            singleLine = true, cursorBrush = SolidColor(mint), textStyle = TextStyle(color = snow, fontSize = 16.sp),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false, imeAction = if (next) ImeAction.Next else ImeAction.Done
            ))
    }
}

@Composable
internal fun StatusBadge(text: String, active: Boolean) {
    val ink = if (active) mint else mist
    Row(Modifier.background(ink.copy(alpha = .12f), CircleShape).padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(ink, CircleShape))
        Type(text, 13, ink, FontWeight.Medium)
    }
}

@Composable
internal fun CautionNotice(message: String) {
    val caution = GlassInk.caution
    Row(Modifier.fillMaxWidth().background(caution.copy(alpha = .09f), RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Canvas(Modifier.padding(top = 2.dp).size(16.dp)) {
            val r = size.minDimension / 2
            drawCircle(caution, r * .9f, style = Stroke(r * .17f))
            drawLine(caution, Offset(r, r * .54f), Offset(r, r * 1.08f), r * .2f, StrokeCap.Round)
            drawCircle(caution, r * .115f, Offset(r, r * 1.46f))
        }
        Type(message, 14, caution, FontWeight.Medium)
    }
}

@Composable
internal fun ChipPair(first: String, second: String, enabled: Boolean = true, onFirst: () -> Unit, onSecond: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(first, modifier = Modifier.weight(1f), enabled = enabled, click = onFirst)
        Chip(second, true, Modifier.weight(1f), enabled = enabled, click = onSecond)
    }
}

/** The pills under a page title. They scroll sideways when the names do not fit. */
@Composable
internal fun TabPills(tabs: List<StudioTab>, selected: StudioTab, pick: (StudioTab) -> Unit) {
    val scroll = rememberScrollState()
    val starts = remember(tabs) { IntArray(tabs.size) }
    val animate = LocalAnimationsEnabled.current
    LaunchedEffect(selected, scroll.maxValue) {
        val target = (starts[tabs.indexOf(selected).coerceAtLeast(0)] - 60).coerceIn(0, scroll.maxValue)
        if (animate) scroll.animateScrollTo(target, spring(.86f, 420f)) else scroll.scrollTo(target)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(scroll).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        val widths = remember(tabs) { IntArray(tabs.size) }
        val gap = with(LocalDensity.current) { 2.dp.roundToPx() }
        tabs.forEachIndexed { i, tab ->
            Pill(tab.title, tab == selected, Modifier.onSizeChanged {
                widths[i] = it.width
                for (k in 1 until tabs.size) starts[k] = starts[k - 1] + widths[k - 1] + gap
            }) { pick(tab) }
        }
    }
}

@Composable
internal fun Pill(title: String, active: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    Box(modifier.pressBounce().clip(CircleShape).background(if (active) GlassInk.chosen else Color.Transparent)
        .studioFocus(CircleShape).hand()
        .selectable(selected = active, role = Role.Tab, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Type(title, 14, if (active) snow else mist, FontWeight.Medium)
    }
}
