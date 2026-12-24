// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.ui.TerminalViewModel

private val snow = GlassInk.text
private val mist = GlassInk.soft

@Composable
internal fun PageBadge(page: StudioPage) {
    Canvas(Modifier.size(22.dp)) { glyph(page) }
}

private fun DrawScope.glyph(section: StudioPage) {
    val ink = mist
    val u = size.width / 24f
    val pen = Stroke(width = u * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun line(x: Int, y: Int, r: Int, b: Int) = drawLine(ink, Offset(u*x, u*y), Offset(u*r, u*b), pen.width, StrokeCap.Round)
    fun rect(x: Int, y: Int, w: Int, h: Int) = drawRoundRect(ink, Offset(u*x, u*y), Size(u*w, u*h), CornerRadius(3*u), pen)
    when (section) {
        StudioPage.Mobile -> {
            drawCircle(ink, 5f*u, Offset(7*u, 15*u), style = pen)
            drawCircle(ink, 3.5f*u, Offset(17f*u, 6f*u), style = pen)
            drawCircle(ink, 2.8f*u, Offset(19f*u, 18*u))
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
        StudioPage.General -> for ((y, x) in listOf(5 to 16, 12 to 8, 19 to 14)) {
            line(2, y, x - 3, y); line(x + 3, y, 22, y)
            drawCircle(ink, 2.6f*u, Offset(u*x, u*y), style = pen)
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
        // Choosing one only saves the next launch mode. It never starts Debian.
        Segments(StartMode.entries.map { it.title }, vm.startupMode.ordinal) { i ->
            dismissInput()
            val choice = StartMode.entries[i]
            if (choice != vm.startupMode) vm.setStartupMode(choice)
        }
        Column {
            if (vm.mobileVisible) LinkRow("Ir a la terminal") { dismissInput(); vm.openTerminal() }
            else if (vm.canOpenMobile()) LinkRow("Abrir Móvil") { dismissInput(); vm.openMobile() }
            if (shortcut != DesktopShortcut.Manage) OpenDesktop(vm) { label, enabled, open -> LinkRow(label, enabled, open) }
            if (exit != null) LinkRow("Elegir pantalla de inicio de Android", click = exit)
        }
    }
}

@Composable
internal fun LinkRow(title: String, enabled: Boolean = true, click: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().pressBounce(enabled, .02f).clip(shape).studioFocus(shape).hand(enabled).clickable(enabled = enabled, role = Role.Button, onClick = click)
        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Type(title, 15, if (enabled) snow else mist, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Chevron(mist)
    }
}

/** The landing page and the search results are the same quiet list. */
@Composable
internal fun SectionLinks(categories: List<StudioSearch.Result>, go: (StudioSearch.Result) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().pane().padding(vertical = 6.dp)) {
        val narrow = maxWidth < (110 + 128 * LocalDensity.current.fontScale).dp
        Column {
            for (result in categories) {
                Row(Modifier.fillMaxWidth().pressBounce(depth = .025f).studioFocus(paneShape).hand().clickable(role = Role.Button) { go(result) }
                    .heightIn(min = 64.dp).padding(horizontal = if (narrow) 14.dp else 20.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 6.dp else 18.dp)) {
                    if (!narrow) PageBadge(result.page)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Type(result.page.title, 16)
                        Type(result.detail, 13, mist)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RoundAction(description: String, tint: Color? = null, click: () -> Unit, mark: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).pressBounce(depth = .10f).clip(CircleShape).background(tint ?: Color.Transparent)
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
