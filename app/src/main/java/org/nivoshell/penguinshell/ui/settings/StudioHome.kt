// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.ui.TerminalViewModel

private val snow = GlassInk.text
private val mist = GlassInk.soft

/** Each page keeps its own color, so it can be found before reading its name. */
private fun colors(page: StudioPage): Pair<Color, Color> = when (page) {
    StudioPage.Mobile, StudioPage.Home -> Color(0xff8ff5dc) to Color(0xff3fb7d8)
    StudioPage.Look -> Color(0xffffc39a) to Color(0xffee6fae)
    StudioPage.Type -> Color(0xffc9f58f) to Color(0xff3fb98a)
    StudioPage.Apps -> Color(0xffa9cbff) to Color(0xff7a7df2)
    StudioPage.Linux -> Color(0xffffb1b9) to Color(0xffe9577f)
    StudioPage.Documents -> Color(0xffffe39a) to Color(0xfff0a14a)
    StudioPage.Profiles -> Color(0xffdcc3ff) to Color(0xff9b78f2)
}

@Composable
internal fun PageBadge(page: StudioPage, side: Dp = 44.dp) {
    val (light, deep) = colors(page)
    val shape = RoundedCornerShape(side * .33f)
    Canvas(Modifier.size(side).background(Brush.linearGradient(listOf(light, deep)), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .65f), Color.White.copy(alpha = .08f))), shape)
        .padding(side * .25f)) { glyph(page) }
}

private fun DrawScope.glyph(section: StudioPage) {
    val ink = Color(0xff0a1322)
    val u = size.width / 24f
    val pen = Stroke(width = u * 2.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x: Int, y: Int, r: Int, b: Int) = drawLine(ink, Offset(u*x, u*y), Offset(u*r, u*b), pen.width, StrokeCap.Round)
    fun rect(x: Int, y: Int, w: Int, h: Int) = drawRoundRect(ink, Offset(u*x, u*y), Size(u*w, u*h), CornerRadius(3*u), pen)
    when (section) {
        StudioPage.Mobile -> {
            drawCircle(ink, 5f*u, Offset(7*u, 15*u), style = pen)
            drawCircle(ink, 3.5f*u, Offset(17f*u, 6f*u), style = pen)
            drawCircle(ink, 2.8f*u, Offset(19f*u, 18*u))
        }
        StudioPage.Documents -> {
            rect(2, 7, 20, 13)
            line(3, 7, 3, 4); line(3, 4, 10, 4); line(10, 4, 13, 7)
            line(8, 14, 11, 17); line(11, 17, 16, 11)
        }
        StudioPage.Apps -> for (y in listOf(2, 14)) for (x in listOf(2, 14)) rect(x, y, 8, 8)
        StudioPage.Look -> {
            drawCircle(ink, 6*u, Offset(8*u, 9*u), style = pen)
            drawCircle(ink, 6*u, Offset(16*u, 9*u), style = pen)
            drawCircle(ink, 6*u, Offset(12*u, 16*u), style = pen)
        }
        StudioPage.Type -> { line(3, 5, 10, 12); line(10, 12, 3, 19); line(13, 19, 21, 19) }
        StudioPage.Linux -> { rect(2, 3, 20, 14); line(12, 17, 12, 21); line(8, 21, 16, 21) }
        StudioPage.Profiles -> {
            rect(2, 7, 15, 14)
            line(7, 3, 20, 3); line(22, 5, 22, 16)
            line(6, 14, 9, 17); line(9, 17, 13, 11)
        }
        StudioPage.Home -> { line(15, 4, 7, 12); line(7, 12, 15, 20) }
    }
}

/** The start mode, what can be opened right now and the Android chooser, in one place. */
@Composable
internal fun StartupCard(vm: TerminalViewModel, shortcut: DesktopShortcut?, exit: (() -> Unit)?) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun dismissInput() {
        focus.clearFocus()
        keyboard?.hide()
    }
    Glass {
        SectionTitle(StudioStart.TITLE)
        StartupTiles(vm.startupMode) { choice ->
            dismissInput()
            if (choice != vm.startupMode) vm.setStartupMode(choice)
        }
        Type("Lo que ves al abrir Penguin Shell o al pulsar Inicio.", 13, mist)
        val scale = LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val pair = maxWidth >= (60 + 190 * scale).dp
            @Composable fun Home(modifier: Modifier) {
                if (vm.mobileVisible) Chip("Ir a la terminal", modifier = modifier) { dismissInput(); vm.openTerminal() }
                else Chip("Abrir Móvil", modifier = modifier, enabled = vm.canOpenMobile()) { dismissInput(); vm.openMobile() }
            }
            val desktop = shortcut != DesktopShortcut.Manage
            if (pair) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Home(Modifier.weight(1f))
                if (desktop) OpenDesktop(vm, modifier = Modifier.weight(1f))
            } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Home(Modifier.fillMaxWidth())
                if (desktop) OpenDesktop(vm)
            }
        }
        if (exit != null) LinkRow("Elegir pantalla de inicio de Android", exit)
    }
}

@Composable
internal fun LinkRow(title: String, click: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(shape).studioFocus(shape).hand().clickable(role = Role.Button, onClick = click)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Type(title, 15, snow, FontWeight.Medium, Modifier.weight(1f).padding(end = 8.dp))
        Chevron(mist)
    }
}

/** Choosing one only saves the next launch mode. It never starts Debian. */
@Composable
internal fun StartupTiles(selected: StartMode, onSelect: (StartMode) -> Unit) {
    val accent = LocalTint.current
    val shape = RoundedCornerShape(18.dp)
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        val across = maxWidth >= (124 + 168 * LocalDensity.current.fontScale).dp
        @Composable fun Choice(mode: StartMode, modifier: Modifier) {
            val chosen = mode == selected
            val ink = if (chosen) accent else mist
            val frame = modifier.clip(shape)
                .background(if (chosen) accent.copy(alpha = .17f) else GlassInk.well)
                .border(if (chosen) 1.5.dp else 1.dp, if (chosen) accent.copy(alpha = .7f) else Color.White.copy(alpha = .08f), shape)
                .studioFocus(shape).hand().selectable(chosen, role = Role.RadioButton) { onSelect(mode) }
            if (across) Column(frame.padding(vertical = 13.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeGlyph(mode, ink)
                Type(mode.title, 14, if (chosen) accent else snow, FontWeight.SemiBold)
            } else Row(frame.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeGlyph(mode, ink)
                Type(mode.title, 15, if (chosen) accent else snow, FontWeight.SemiBold, Modifier.weight(1f))
                if (chosen) CheckMark(accent)
            }
        }
        if (across) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (mode in StartMode.entries) Choice(mode, Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (mode in StartMode.entries) Choice(mode, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ModeGlyph(mode: StartMode, ink: Color) {
    Canvas(Modifier.size(28.dp)) {
        val u = size.width / 24f
        val pen = Stroke(1.8f*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (mode) {
            StartMode.TERMINAL -> {
                drawRoundRect(ink, Offset(2*u, 4*u), Size(20*u, 16*u), CornerRadius(4*u), pen)
                drawLine(ink, Offset(6.5f*u, 9*u), Offset(9.5f*u, 12*u), pen.width, StrokeCap.Round)
                drawLine(ink, Offset(9.5f*u, 12*u), Offset(6.5f*u, 15*u), pen.width, StrokeCap.Round)
                drawLine(ink, Offset(12.5f*u, 15*u), Offset(17*u, 15*u), pen.width, StrokeCap.Round)
            }
            StartMode.MOBILE -> {
                drawRoundRect(ink, Offset(6*u, 2*u), Size(12*u, 20*u), CornerRadius(3.5f*u), pen)
                drawCircle(ink, 2f*u, Offset(10*u, 14.5f*u))
                drawCircle(ink, 1.6f*u, Offset(14.3f*u, 9*u))
            }
            StartMode.XFCE -> {
                drawRoundRect(ink, Offset(2*u, 3.5f*u), Size(20*u, 13*u), CornerRadius(3*u), pen)
                drawLine(ink, Offset(12*u, 16.5f*u), Offset(12*u, 20.5f*u), pen.width, StrokeCap.Round)
                drawLine(ink, Offset(8*u, 20.5f*u), Offset(16*u, 20.5f*u), pen.width, StrokeCap.Round)
            }
        }
    }
}

/** The landing page. The touch home gets the wide tile and the rest go in pairs. */
@Composable
internal fun PageTiles(categories: List<StudioSearch.Result>, summary: (StudioPage) -> String, go: (StudioSearch.Result) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val single = maxWidth < (96 + 206 * LocalDensity.current.fontScale).dp
        if (single) return@BoxWithConstraints SectionLinks(categories.map { it.copy(detail = summary(it.page)) }, go)
        val wide = categories.filter { it.page == StudioPage.Mobile }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (entry in wide) WideTile(entry, summary(entry.page)) { go(entry) }
            (categories - wide.toSet()).chunked(2).forEach { pair ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (entry in pair) Column(Modifier.weight(1f).fillMaxHeight().pane().studioFocus(paneShape).hand()
                        .clickable(role = Role.Button) { go(entry) }.padding(15.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PageBadge(entry.page)
                        Spacer(Modifier.height(5.dp))
                        Type(entry.page.title, 16, snow, FontWeight.SemiBold)
                        Type(summary(entry.page), 13, mist)
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WideTile(entry: StudioSearch.Result, detail: String, click: () -> Unit) {
    val accent = LocalTint.current
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).pane(tint = accent).studioFocus(paneShape).hand()
        .clickable(role = Role.Button, onClick = click), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(17.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            PageBadge(entry.page)
            Spacer(Modifier.height(5.dp))
            Type(entry.page.title, 19, snow, FontWeight.Bold)
            Type(detail, 13, mist)
        }
        Canvas(Modifier.width(126.dp).fillMaxHeight()) {
            fun ball(x: Float, y: Float, r: Float, color: Color) {
                val at = Offset(size.width * x, size.height * y)
                val radius = r.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(lerp(color, Color.White, .55f), color, lerp(color, Color.Black, .45f)),
                    at - Offset(radius * .38f, radius * .45f), radius * 1.55f), radius, at)
                drawCircle(Color.White.copy(alpha = .4f), radius, at, style = Stroke(1.dp.toPx()))
            }
            ball(.30f, .66f, 21f, accent)
            ball(.70f, .34f, 25f, Color(0xff7aa7ff))
            ball(.76f, .78f, 13f, Color(0xffffa6c9))
            ball(.24f, .22f, 9f, Color(0xffffd98a))
        }
    }
}

@Composable
internal fun SectionLinks(categories: List<StudioSearch.Result>, go: (StudioSearch.Result) -> Unit) {
    val accent = LocalTint.current
    BoxWithConstraints(Modifier.fillMaxWidth().pane()) {
        val narrow = maxWidth < (110 + 128 * LocalDensity.current.fontScale).dp
        val inset = if (narrow) 12.dp else 15.dp
        Column {
            for ((i, result) in categories.withIndex()) {
                if (i > 0) Spacer(Modifier.padding(start = if (narrow) inset else 72.dp, end = inset)
                    .fillMaxWidth().height(1.dp).background(GlassInk.line))
                Row(Modifier.fillMaxWidth().studioFocus().hand().clickable(role = Role.Button) { go(result) }
                    .heightIn(min = 60.dp).padding(horizontal = inset, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 13.dp)) {
                    if (!narrow) PageBadge(result.page)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Type(result.page.title, 16, snow, FontWeight.SemiBold)
                        Type(result.detail, 13, if (result.section == null) mist else accent)
                    }
                    Chevron(mist)
                }
            }
        }
    }
}

@Composable
internal fun RoundAction(description: String, tint: Color? = null, click: () -> Unit, mark: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(tint ?: Color.White.copy(alpha = .1f))
        .border(1.dp, Color.White.copy(alpha = if (tint == null) .12f else .35f), CircleShape)
        .studioFocus(CircleShape, if (tint == null) null else GlassInk.night)
        .semantics { contentDescription = description }.hand().clickable(role = Role.Button, onClick = click),
        contentAlignment = Alignment.Center) { mark() }
}

@Composable
internal fun BackMark() {
    val ink = snow
    Canvas(Modifier.size(20.dp)) {
        val u = size.width / 20f
        val side = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
        val tip = Offset(center.x - 3f*u*side, center.y)
        drawLine(ink, Offset(center.x + 3f*u*side, 4*u), tip, 2.1f*u, StrokeCap.Round)
        drawLine(ink, Offset(center.x + 3f*u*side, 16*u), tip, 2.1f*u, StrokeCap.Round)
    }
}
