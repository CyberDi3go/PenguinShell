// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.compose.animation.core.spring
import org.nivoshell.penguinshell.ui.settings.GlassInk
import org.nivoshell.penguinshell.ui.settings.chipShape
import org.nivoshell.penguinshell.ui.settings.pressBounce
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled

internal val base = GlassInk.night
internal val panel = Color(0xff272c37)
internal val mint = Color(0xff8fe4d2)
internal val white = GlassInk.text
internal val muted = GlassInk.soft
internal val danger = GlassInk.alert
/** The card of the settings, for the bar and every panel of the desktop. */
internal val surface = Color(0xff181c24)

/** The user's accent, light enough to read on the dark glass of these panels. */
internal val LocalInk = staticCompositionLocalOf { mint }
internal fun inkOf(accent: Color): Color {
    // Pale accents stay as they are. Deep blues and reds need more white.
    val pure = accent.copy(alpha=1f)
    return (0..10).map { lerp(pure, white, it / 10f) }
        .first { it == white || (it.luminance() + .05f) / (panel.luminance() + .05f) >= 5f }
}

@Composable
internal fun Label(text: String, size: Int = 15, color: Color = white, strong: Boolean = false,
                   align: TextAlign = TextAlign.Center, modifier: Modifier = Modifier, lines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, maxLines=lines, overflow=TextOverflow.Ellipsis,
        style = TextStyle(color=color, fontSize=size.sp, lineHeight=(size+5).sp,
            textAlign=align, fontWeight=if (strong) FontWeight.SemiBold else FontWeight.Normal))
}

@Composable
internal fun Action(text: String, alert: Boolean = false, modifier: Modifier = Modifier, solid: Boolean = false, onClick: () -> Unit) {
    val ink=if (alert) danger else white
    Box(modifier.pressBounce().clip(chipShape).background(if (solid) LocalInk.current else white.copy(alpha=.06f))
        .clickable(role=Role.Button,onClick=onClick).heightIn(min=48.dp)
        .padding(horizontal=16.dp,vertical=10.dp), contentAlignment=Alignment.Center) {
        Label(text,15,if (solid) base else ink)
    }
}

/** Line icons on a grid of 24. Drawn as vectors, so no image files are needed. */
internal enum class Glyph(val path: String) {
    Home("M4 11.5 L12 4.5 L20 11.5 M6.5 9.5 V19.5 H17.5 V9.5"),
    Close("M6.5 6.5 L17.5 17.5 M17.5 6.5 L6.5 17.5"),
    Search("M10.5 4 A6.5 6.5 0 1 0 10.5 17 A6.5 6.5 0 1 0 10.5 4 M15.5 15.5 L20.5 20.5"),
    Menu("M4.5 4.5 H10 V10 H4.5 Z M14 4.5 H19.5 V10 H14 Z M4.5 14 H10 V19.5 H4.5 Z M14 14 H19.5 V19.5 H14 Z"),
    Folder("M3.5 6 H9.5 L12 8.5 H20.5 V18.5 H3.5 Z"),
    Terminal("M3.5 5 H20.5 V19 H3.5 Z M7 9.5 L10 12 L7 14.5 M12.5 15 H16.5"),
    Quad("M3.5 4.5 H20.5 V19.5 H3.5 Z M12 4.5 V19.5 M3.5 12 H20.5"),
    Camera("M3.5 8 H8 L9.5 5.5 H14.5 L16 8 H20.5 V18.5 H3.5 Z M12 9.8 A3.2 3.2 0 1 0 12 16.2 A3.2 3.2 0 1 0 12 9.8"),
    Server("M4 5 H20 V11 H4 Z M4 13 H20 V19 H4 Z M7.5 8 H7.6 M7.5 16 H7.6 M12 8 H16.5 M12 16 H16.5"),
    Kits("M12 4 V13.5 M8 10 L12 14 L16 10 M4.5 15.5 V19.5 H19.5 V15.5"),
    Activity("M3 12.5 H7 L10 5.5 L14 18.5 L16.8 12.5 H21"),
    Sound("M4 9.5 H7.5 L12 5.5 V18.5 L7.5 14.5 H4 Z M15.5 9 A4.5 4.5 0 0 1 15.5 15 M18 6.5 A8 8 0 0 1 18 17.5"),
    Pad("M8 6.5 H16 A5.5 5.5 0 0 1 21.4 13 L20.6 17 A2.2 2.2 0 0 1 16.8 18 L14.8 15.5 H9.2 L7.2 18 A2.2 2.2 0 0 1 3.4 17 L2.6 13 A5.5 5.5 0 0 1 8 6.5 M8.5 9.2 V12.8 M6.7 11 H10.3 M14.5 11.8 H14.6 M17 10.2 H17.1"),
    Copy("M8.5 8.5 H19.5 V19.5 H8.5 Z M15.5 8.5 V4.5 H4.5 V15.5 H8.5"),
    Paste("M8.5 6 H5.5 V20 H18.5 V6 H15.5 M8.5 4 H15.5 V8 H8.5 Z M9 12 H15 M9 15.5 H13"),
    Texts("M4.5 6 H19.5 M4.5 10.5 H19.5 M4.5 15 H12 M17 13.5 V19.5 M14 16.5 H20"),
    Windows("M3.5 8.5 H14.5 V18.5 H3.5 Z M8 8.5 V4.5 H20.5 V14.5 H14.5"),
    Pin("M8 4.5 H16 L15 11 L18 14 H6 L9 11 Z M12 14 V20"),
    Shrink("M5 18 H19"),
    Grow("M4.5 5.5 H19.5 V18.5 H4.5 Z M4.5 9 H19.5"),
    Resize("M19.5 9 V19.5 H9 M19.5 19.5 L12.5 12.5 M4.5 11 V4.5 H11"),
    Move("M12 3.5 V20.5 M3.5 12 H20.5 M9.5 6 L12 3.5 L14.5 6 M9.5 18 L12 20.5 L14.5 18 M6 9.5 L3.5 12 L6 14.5 M18 9.5 L20.5 12 L18 14.5"),
    Previous("M14.5 6 L8.5 12 L14.5 18"),
    Next("M9.5 6 L15.5 12 L9.5 18"),
    Zoom("M10.5 4 A6.5 6.5 0 1 0 10.5 17 A6.5 6.5 0 1 0 10.5 4 M15.5 15.5 L20.5 20.5 M10.5 7.8 V13.2 M7.8 10.5 H13.2"),
    Settings("M3.5 7 H7 M12 7 H20.5 M3.5 17 H12 M17 17 H20.5 M9.5 4.5 A2.5 2.5 0 1 0 9.5 9.5 A2.5 2.5 0 1 0 9.5 4.5 M14.5 14.5 A2.5 2.5 0 1 0 14.5 19.5 A2.5 2.5 0 1 0 14.5 14.5"),
}

@Composable
internal fun GlyphIcon(glyph: Glyph, ink: Color, extent: Dp, modifier: Modifier = Modifier) {
    Spacer(modifier.size(extent).drawWithCache {
        val path=PathParser().parsePathString(glyph.path).toPath()
        val line=Stroke(1.75f,cap=StrokeCap.Round,join=StrokeJoin.Round)
        val factor=size.width/24f
        onDrawBehind { scale(factor,Offset.Zero) { drawPath(path,ink,style=line) } }
    })
}

internal class TileSpec(val glyph: Glyph, val label: String, val run: () -> Unit)

@Composable
internal fun Tile(spec: TileSpec, modifier: Modifier = Modifier) {
    Column(modifier.pressBounce(depth=.07f).clip(chipShape).clickable(role=Role.Button,onClick=spec.run)
        .heightIn(min=72.dp).padding(horizontal=5.dp,vertical=9.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(7.dp)) {
        GlyphIcon(spec.glyph,white,23.dp)
        Label(spec.label,13,muted,lines=2)
    }
}

/** Equal columns that keep every word readable with large system fonts. */
@Composable
internal fun Tiles(vararg items: TileSpec) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val least=94*LocalDensity.current.fontScale.coerceAtMost(1.6f)
    val columns=(maxWidth.value/least).toInt().coerceIn(2,if (items.size==4) 4 else 6).coerceAtMost(items.size)
    // Four options in three columns leave a lonely one below.
    val across=if (items.size==4 && columns==3) 2 else columns
    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
        items.toList().chunked(across).forEach { line ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                line.forEach { Tile(it,Modifier.weight(1f).fillMaxHeight()) }
                repeat(across-line.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
internal fun Section(title: String, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top=6.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Label(title,13,muted,align=TextAlign.Start,modifier=Modifier.padding(start=4.dp).semantics { heading() })
        content()
        if (detail!=null) Label(detail,13,muted,align=TextAlign.Start,modifier=Modifier.padding(horizontal=3.dp))
    }
}

/** One choice of several. The mark moves in the draw phase, without layout or recomposition. */
@Composable
internal fun Choices(labels: List<String>, selected: Int, tabs: Boolean = false, onPick: (Int) -> Unit) {
    val view=LocalView.current
    val position=animateFloatAsState(selected.toFloat(),
        if (LocalAnimationsEnabled.current) spring(.72f,520f) else snap(),label="Selección")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(GlassInk.well).padding(3.dp)
        .drawBehind {
            val cell=size.width/labels.size
            drawRoundRect(GlassInk.chosen,Offset(cell*position.value,0f),Size(cell,size.height),CornerRadius(12.dp.toPx()))
        }) {
        labels.forEachIndexed { index, text ->
            val current=index==selected
            Box(Modifier.weight(1f).pressBounce(tick=false).clip(RoundedCornerShape(12.dp)).semantics { this.selected=current }
                .clickable(role=if (tabs) Role.Tab else Role.RadioButton) {
                    if (!current) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); onPick(index) }
                }.heightIn(min=48.dp).padding(horizontal=3.dp,vertical=4.dp),contentAlignment=Alignment.Center) {
                Label(text,if (labels.size>3) 13 else 14,if (current) white else muted)
            }
        }
    }
}

@Composable
internal fun Toggle(title: String, detail: String, on: Boolean, set: (Boolean) -> Unit) {
    val ink=LocalInk.current
    val view=LocalView.current
    val position=animateFloatAsState(if (on) 1f else 0f,
        if (LocalAnimationsEnabled.current) spring(.72f,520f) else snap(),label=title)
    Row(Modifier.fillMaxWidth().pressBounce(depth=.02f,tick=false).clip(chipShape)
        .toggleable(on,role=Role.Switch) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); set(it) }
        .heightIn(min=52.dp).padding(horizontal=3.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end=12.dp),verticalArrangement=Arrangement.spacedBy(1.dp)) {
            Label(title,15,white,align=TextAlign.Start)
            Label(detail,13,muted,align=TextAlign.Start)
        }
        Canvas(Modifier.size(46.dp,27.dp)) {
            val at=position.value
            val radius=size.height/2
            drawRoundRect(lerp(Color(0xff39404d),ink,at),cornerRadius=CornerRadius(radius))
            drawCircle(lerp(muted,base,at),radius-4.dp.toPx(),Offset(radius+(size.width-2*radius)*at,radius))
        }
    }
}
