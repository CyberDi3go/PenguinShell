// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.core.HomeGroups
import org.nivoshell.penguinshell.ui.LauncherBackHandler

internal val PanelInk = Color(0xfff3f5ff)
internal val PanelQuiet = Color(0xffbbc7dc)

/** Rounded tabs that scroll sideways when they do not fit. */
@Composable
internal fun PillTabs(labels: List<String>, selected: Int, accent: Color, modifier: Modifier = Modifier, pick: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            val on = i == selected
            Box(Modifier.studioFocus(CircleShape, accent).clip(CircleShape)
                .background(if (on) accent.copy(.24f) else Color(0x9e1a2536))
                .border(1.dp, if (on) accent.copy(.6f) else Color.White.copy(.12f), CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(role = Role.Tab) { pick(i) }
                .semantics { this.selected = on }
                .heightIn(min = 40.dp).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center) {
                BasicText(label, maxLines = 1, style = TextStyle(color = if (on) PanelInk else PanelQuiet,
                    fontSize = 14.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium))
            }
        }
    }
}

/** An app with its name. Used by the drawer with names and by the groups. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun AppTile(
    app: App, icon: Drawable, accent: Color, animated: Boolean, modifier: Modifier = Modifier,
    dimmed: Boolean = false, checked: Boolean? = null, onOptions: (() -> Unit)? = null, onClick: (Rect) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val press = animateFloatAsState(if (pressed) 1f else 0f, label = "Pulsación",
        animationSpec = if (!animated) snap() else if (pressed) tween(70) else spring(.5f, 480f))
    val fade = animateFloatAsState(if (dimmed) .22f else 1f, label = "Letra",
        animationSpec = if (animated) tween(140) else snap())
    val shape = RoundedCornerShape(20.dp)
    // Kept out of the state. Moving a list must not recompose its tiles.
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = fade.value }
        .studioFocus(shape, accent).clip(shape).pointerHoverIcon(PointerIcon.Hand)
        .combinedClickable(interactionSource = interaction, indication = null, role = if (checked == null) Role.Button else Role.Checkbox,
            onClickLabel = if (checked == null) "Abrir" else null,
            onLongClickLabel = if (onOptions != null) "Opciones de la aplicación" else null, onLongClick = onOptions) {
            val bounds = place[0]?.takeIf { it.isAttached }?.boundsInWindow()
            onClick(if (bounds == null) Rect() else Rect(bounds.left.toInt(), bounds.top.toInt(), bounds.right.toInt(), bounds.bottom.toInt()))
        }
        .semantics { if (checked != null) toggleableState = androidx.compose.ui.state.ToggleableState(checked) }
        .drawBehind { if (hovered) drawRect(accent.copy(.08f)) }
        .padding(vertical = 9.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(56.dp).onGloballyPositioned { place[0] = it }.graphicsLayer {
            val t = press.value
            scaleX = 1f - .11f * t
            scaleY = scaleX
        }.drawWithCache {
            val middle = Offset(size.width * .5f, size.height * .56f)
            val radius = size.width * .61f
            val shade = Brush.radialGradient(0f to Color.Black.copy(.5f), .74f to Color.Black.copy(.46f),
                1f to Color.Transparent, center = middle, radius = radius)
            onDrawBehind { drawCircle(shade, radius, middle) }
        }) {
            val bitmap = (icon as? BitmapDrawable)?.bitmap
            if (bitmap != null) Image(remember(bitmap) { bitmap.asImageBitmap() }, null, Modifier.matchParentSize())
            if (checked != null) CheckBadge(checked, accent, Modifier.align(Alignment.BottomEnd))
        }
        Spacer(Modifier.height(7.dp))
        BasicText(app.label, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = PanelInk, fontSize = 12.5.sp, lineHeight = 15.5.sp,
                textAlign = TextAlign.Center, fontWeight = FontWeight.Medium,
                shadow = Shadow(Color.Black.copy(.55f), Offset(0f, 1f), 4f)))
    }
}

@Composable
private fun CheckBadge(on: Boolean, accent: Color, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(22.dp)) {
        drawCircle(Color(0xff0c131f))
        if (on) {
            drawCircle(accent, size.width * .42f)
            val u = size.width / 22
            val ink = Color(0xff071019)
            drawLine(ink, Offset(6.7f*u, 11.3f*u), Offset(9.7f*u, 14.2f*u), 2.1f*u, StrokeCap.Round)
            drawLine(ink, Offset(9.7f*u, 14.2f*u), Offset(15.3f*u, 8f*u), 2.1f*u, StrokeCap.Round)
        } else drawCircle(Color.White.copy(.5f), size.width * .38f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }
}

/**
 * The drawer for whoever looks for names instead of balls. Home stays intact
 * behind it. Pulling the list down from its top puts the drawer away.
 */
@Composable
internal fun MobileNamedDrawer(
    index: VisibleAppIndex, groups: Map<String, List<String>>, artwork: (App) -> Drawable, accent: Color,
    animated: Boolean, rail: Boolean, haptic: Boolean, onLaunch: (App, Rect) -> Unit, onOptions: (App) -> Unit,
    onClose: () -> Unit
) {
    val sorted = remember(index) { AppLetters.sorted(index.apps) }
    val tabs = remember(groups, sorted) {
        groups.entries.mapNotNull { (name, keys) ->
            val set = keys.toSet()
            sorted.filter { it.packageName in set }.takeIf { it.isNotEmpty() }?.let { name to it }
        }
    }
    var tab by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val rows = remember(sorted, tabs, tab, query) {
        val page = tabs.firstOrNull { it.first == tab }?.second ?: sorted
        val text = AppMatcher.norm(query)
        if (text.isEmpty()) page else {
            // A search always looks at every app.
            val found = index.matching(text).toSet()
            sorted.filter { it in found }
        }
    }
    val letters = remember(rows) { AppLetters(rows) }
    var lit by remember(rows) { mutableStateOf<Char?>(null) }
    val state = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val pull = remember { Animatable(0f) }
    val limit = with(LocalDensity.current) { 96.dp.toPx() }
    val close by rememberUpdatedState(onClose)
    val drag = remember(limit) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull.value <= 0f || available.y >= 0f) return Offset.Zero
                val used = maxOf(available.y, -pull.value)
                scope.launch { pull.snapTo(pull.value + used) }
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch { pull.snapTo(minOf(limit * 2, pull.value + available.y * .6f)) }
                return available
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull.value <= 0f) return Velocity.Zero
                if (pull.value > limit || pull.value > limit * .2f && available.y > 1400f) {
                    keyboard?.hide()
                    close()
                } else pull.animateTo(0f, spring(.86f, 520f))
                return available
            }
        }
    }
    LauncherBackHandler { if (query.isNotEmpty()) query = "" else close() }
    LaunchedEffect(rows) { state.scrollToItem(0) }
    LaunchedEffect(lit) {
        val at = lit?.let { letter -> rows.indexOfFirst { AppLetters.of(it) == letter } } ?: -1
        if (at >= 0) state.scrollToItem(at)
    }
    Box(Modifier.fillMaxSize().background(if (LocalFrost.current) Color(0xb8080e19) else Color(0xf7080e19))
        .clickable(interactionSource = null, indication = null) { keyboard?.hide() }
        .onPreviewKeyEvent { e ->
            if (e.key != Key.Escape) false else {
                if (e.type == KeyEventType.KeyUp && !e.nativeKeyEvent.isCanceled) {
                    if (query.isNotEmpty()) query = "" else close()
                }
                true
            }
        }
        .semantics { paneTitle = "Todas las aplicaciones"; isTraversalGroup = true }) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().graphicsLayer {
            translationY = pull.value
            alpha = 1f - .45f * (pull.value / (limit * 2)).coerceIn(0f, 1f)
        }.nestedScroll(drag)) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 540.dp).fillMaxWidth().mobilePanel(accent, RoundedCornerShape(28.dp)).padding(2.dp)) {
                    MobileSearchField(query, rows.size, accent, animated, focus, onQuery = { query = it },
                        onSubmit = { if (query.isNotBlank()) rows.singleOrNull()?.let { onLaunch(it, Rect()) } },
                        onClose = {
                            if (query.isNotEmpty()) query = "" else {
                                keyboard?.hide()
                                onClose()
                            }
                        })
                }
            }
            if (tabs.isNotEmpty() && query.isBlank()) {
                PillTabs(listOf("Todas") + tabs.map { HomeGroups.title(it.first) },
                    tabs.indexOfFirst { it.first == tab } + 1, accent) { i -> tab = tabs.getOrNull(i - 1)?.first }
                Spacer(Modifier.height(6.dp))
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (rows.isEmpty()) BasicText("Ninguna aplicación coincide", Modifier.align(Alignment.TopCenter).padding(28.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }, style = TextStyle(color = PanelQuiet, fontSize = 15.sp))
                val cell = 84.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
                val strip = rail && query.isBlank() && letters.all.size >= 4
                LazyVerticalGrid(GridCells.Adaptive(cell), Modifier.fillMaxSize(), state,
                    contentPadding = PaddingValues(start = 12.dp, end = if (strip) RAIL_WIDTH + 6.dp else 12.dp, top = 4.dp, bottom = 28.dp)) {
                    items(rows, key = { it.packageName }, contentType = { 0 }) { app ->
                        AppTile(app, artwork(app), accent, animated, dimmed = lit != null && AppLetters.of(app) != lit,
                            onOptions = {
                                keyboard?.hide()
                                onOptions(app)
                            }) { bounds ->
                            keyboard?.hide()
                            onLaunch(app, bounds)
                        }
                    }
                }
                if (strip) LetterRail(letters.all, accent, animated, haptic,
                    Modifier.align(Alignment.CenterEnd).padding(end = 2.dp, top = 8.dp, bottom = 16.dp)) { lit = it }
            }
        }
    }
}
