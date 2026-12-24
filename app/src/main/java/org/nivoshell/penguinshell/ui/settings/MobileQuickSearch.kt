// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import org.nivoshell.penguinshell.core.AppMatcher
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.core.AppMatcher.App

/** Honor an explicit package choice even if the catalog reorders or removes a result. */
internal fun quickTarget(query: String, rows: List<App>, choice: SearchChoice?): App? = when {
    choice != null -> choice.resolve(query, rows)
    query.isBlank() -> null
    else -> rows.firstOrNull()
}

/** Where the typed text is in the name, ignoring accents. Null if the name matches in another way. */
internal fun matchIn(app: App, query: String): IntRange? {
    val text = AppMatcher.norm(query)
    // Only a one-to-one form keeps the same positions as the label on screen.
    if (text.isEmpty() || app.normalized.length != app.label.length) return null
    val words = app.normalized.indexOf(" $text")
    val at = when {
        app.normalized.startsWith(text) -> 0
        words >= 0 -> words + 1
        else -> app.normalized.indexOf(text)
    }
    return if (at < 0) null else at until at + text.length
}

/** Local, transient search over the same visible catalog as the drawer. */
@Composable
internal fun MobileQuickSearch(
    index: VisibleAppIndex, favorites: List<App>, artwork: (App) -> Drawable?,
    accent: Color, animated: Boolean, onLaunch: (App) -> Unit, onOptions: (App) -> Unit,
    onClose: () -> Unit, onPlace: (SearchPlace) -> Unit = {}, start: String = ""
) {
    var query by remember { mutableStateOf(start) }
    val model = index.suggestions
    val rows = remember(model, favorites, query) { model.ranked(favorites, query, 5) }
    val answers = remember(query) { MobileQuickAnswers.of(query) }
    val places = remember(query) { SearchPlaces.matching(query) }
    val context = LocalContext.current
    var copied by remember(query) { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    val browsing = query.isBlank()
    var choice by remember(query) { mutableStateOf<SearchChoice?>(null) }
    val selected = quickTarget(query, rows, choice)
    val cursor = selected?.let { rows.indexOf(it) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val currentLaunch by rememberUpdatedState(onLaunch)
    val currentClose by rememberUpdatedState(onClose)
    val currentOptions by rememberUpdatedState(onOptions)
    val currentRows by rememberUpdatedState(rows)
    fun close() {
        keyboard?.hide()
        currentClose()
    }
    fun open(app: App, options: Boolean = false) {
        if (app !in currentRows) return
        keyboard?.hide()
        if (options) currentOptions(app) else currentLaunch(app)
    }
    fun copy(answer: WorkToolsValue) {
        if (copyOutput(context, answer.text)) copied = answer.label
    }
    fun visit(place: SearchPlace) {
        keyboard?.hide()
        onPlace(place)
    }
    fun submit(options: Boolean = false) {
        // An app comes first. Without one, Enter follows the only thing on screen.
        when {
            selected != null -> open(selected, options)
            options -> Unit
            answers.isNotEmpty() -> copy(answers.first())
            else -> places.firstOrNull()?.let(::visit)
        }
    }
    LauncherBackHandler { close() }
    LaunchedEffect(rows, query, cursor) {
        if (rows.isEmpty()) return@LaunchedEffect
        // Answers stand above the apps.
        val target = cursor?.takeIf { it > 0 }?.plus(answers.size) ?: 0
        if (target == 0) {
            // A stable row key may move down when a better prediction appears.
            // Follow the new first result even if the old first key still exists.
            list.requestScrollToItem(0)
        } else {
            val viewport = list.layoutInfo
            if (viewport.visibleItemsInfo.none { it.index == target && it.offset >= 0 &&
                    it.offset + it.size <= viewport.viewportEndOffset }) {
                if (animated) list.animateScrollToItem(target) else list.scrollToItem(target)
            }
        }
    }

    // Only the editor owns these shortcuts. Enter on the clear control or on
    // a focused result must reach that control, never a different prediction.
    val editKeys = Modifier.onPreviewKeyEvent { e ->
        val down = e.type == KeyEventType.KeyDown
        when (e.key) {
            Key.DirectionUp, Key.DirectionDown -> {
                if (down) {
                    val anchor = selected?.let { SearchChoice(query, it.packageName) }
                    choice = SearchChoice.move(query, rows, anchor, e.key == Key.DirectionDown)
                }
                true
            }
            Key.Enter, Key.NumPadEnter, Key.Menu -> {
                if (down && e.nativeKeyEvent.repeatCount == 0) {
                    submit(e.key == Key.Menu || e.isShiftPressed)
                }
                true
            }
            else -> false
        }
    }
    Box(Modifier.fillMaxSize().background(GlassScrim).semantics {
        paneTitle = "Búsqueda rápida"
        isTraversalGroup = true
    }) {
        Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null,
            onClickLabel = "Cerrar búsqueda", onClick = ::close))
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp),
            contentAlignment = Alignment.TopCenter) {
            // Reserve a stable field origin while typing. The IME, not the
            // changing number of matches, determines the available viewport.
            val compact = maxHeight < 162.dp
            val large = LocalDensity.current.fontScale > 1.25f
            val outer = if (compact) 2.dp else 8.dp
            val top = maxOf(outer, (maxHeight - 362.dp) / 2)
            if (!LocalInspectionMode.current) {
                LaunchedEffect(focus) {
                    focus.requestFocus()
                    keyboard?.show()
                }
            }
            Column(
                Modifier.padding(top = top, bottom = outer)
                    .widthIn(max = 422.dp).fillMaxWidth()
                    .carried(rememberSheetMotion(dismiss = ::close))
                    .sheet(RoundedCornerShape(if (compact) 23.dp else 31.dp))
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
                    .onPreviewKeyEvent { e ->
                        if (e.key != Key.Escape) false else {
                            if (e.type == KeyEventType.KeyUp && !e.nativeKeyEvent.isCanceled) close()
                            true
                        }
                    }.padding(horizontal = 9.dp, vertical = if (compact) 3.dp else 9.dp)
            ) {
                Box(Modifier.fillMaxWidth().background(GlassInk.well, RoundedCornerShape(24.dp))) {
                    MobileSearchField(query, null, accent, animated, focus,
                        onQuery = { query = it }, onSubmit = { submit() },
                        onClose = {
                            if (query.isEmpty()) close() else {
                                query = ""
                                focus.requestFocus()
                                keyboard?.show()
                            }
                        },
                        editModifier = editKeys
                    )
                }
                Spacer(Modifier.height(if (compact) 4.dp else 7.dp))
                val resize = if (animated) Modifier.animateContentSize(tween(160)) else Modifier
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false).then(resize)
                        .drawWithCache {
                            val end = size.height
                            val depth = minOf(end / 4f, 16.dp.toPx())
                            val fade = Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xda0d141e)),
                                startY = end - depth, endY = end
                            )
                            onDrawWithContent {
                                drawContent()
                                if (list.canScrollForward && end > 0) drawRect(fade,
                                    topLeft = Offset(0f, end - depth),
                                    size = androidx.compose.ui.geometry.Size(size.width, depth))
                            }
                        },
                    state = list
                ) {
                    itemsIndexed(answers, key = { _, answer -> "answer/" + answer.label }) { _, answer ->
                        AnswerRow(answer, accent, copied == answer.label) { copy(answer) }
                    }
                    if (rows.isEmpty() && answers.isEmpty() && places.isEmpty()) item {
                        BasicText(if (browsing) "Sin aplicaciones visibles" else "No hay coincidencias",
                            Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            style = TextStyle(color = Color(0xffbbc7d7), fontSize = 15.sp))
                    }
                    itemsIndexed(rows, key = { _, app -> app.packageName }) { i, app ->
                        val item = if (animated) Modifier.animateItem(
                            fadeInSpec = tween(140), placementSpec = spring(.78f, 480f), fadeOutSpec = null
                        ) else Modifier
                        QuickChoice(app, artwork(app), index.duplicate(app), accent,
                            i == cursor, app in favorites, compact, large, animated, item,
                            { open(app) }, { open(app, true) }, matchIn(app, query))
                    }
                    if (places.isNotEmpty() && (rows.isNotEmpty() || answers.isNotEmpty())) item(key = "places") {
                        BasicText("Ir a", Modifier.padding(start = 14.dp, top = 9.dp, bottom = 3.dp).semantics { heading() },
                            style = TextStyle(color = PanelQuiet, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                    }
                    itemsIndexed(places, key = { _, place -> "place/" + place.id }) { _, place ->
                        PlaceRow(place, accent) { visit(place) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnswerRow(answer: WorkToolsValue, accent: Color, copied: Boolean, copy: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp).clip(shape).background(accent.copy(.09f))
        .studioFocus(shape, accent).pointerHoverIcon(PointerIcon.Hand)
        .clickable(onClickLabel = "Copiar", role = Role.Button, onClick = copy)
        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.Center) {
        BasicText(if (copied) answer.label + " · copiado" else answer.label,
            Modifier.semantics { if (copied) liveRegion = LiveRegionMode.Polite }, maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = if (copied) accent else Color(0xffafbbca), fontSize = 12.sp))
        BasicText(answer.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = TextStyle(color = Color(0xfff0f3f8), fontWeight = FontWeight.Medium, fontSize = 16.sp))
    }
}

@Composable
private fun PlaceRow(place: SearchPlace, accent: Color, visit: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(Modifier.fillMaxWidth().clip(shape).studioFocus(shape, accent).pointerHoverIcon(PointerIcon.Hand)
        .clickable(onClickLabel = "Abrir", role = Role.Button, onClick = visit)
        .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).background(accent.copy(.13f), CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(12.dp)) {
                val w = 1.8f.dp.toPx()
                drawLine(accent, Offset(size.width*.3f, 0f), Offset(size.width*.8f, size.height*.5f), w, StrokeCap.Round)
                drawLine(accent, Offset(size.width*.8f, size.height*.5f), Offset(size.width*.3f, size.height), w, StrokeCap.Round)
            }
        }
        Column(Modifier.weight(1f)) {
            BasicText(place.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = Color(0xfff0f3f8), fontWeight = FontWeight.Medium, fontSize = 16.sp))
            BasicText(place.detail, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = Color(0xffafbbca), fontSize = 12.sp))
        }
    }
}

@Composable
private fun QuickChoice(
    app: App, icon: Drawable?, duplicate: Boolean, accent: Color, current: Boolean,
    favorite: Boolean, compact: Boolean, large: Boolean, animated: Boolean,
    modifier: Modifier, launch: () -> Unit, options: () -> Unit, match: IntRange? = null
) {
    val label = remember(app) {
        app.label.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
            .trim().ifEmpty { app.packageName }
    }
    val shape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovered by interaction.collectIsHoveredAsState()
    val down = animateFloatAsState(
        if (pressed) 1f else 0f, label = "Pulsación de resultado",
        animationSpec = if (!animated) snap() else if (pressed) tween(80) else spring(.46f, 560f)
    )
    val selection = animateFloatAsState(if (current) 1f else 0f, label = "Selección de resultado",
        animationSpec = if (animated) tween(125) else snap())
    Row(modifier.fillMaxWidth().clip(shape).studioFocus(shape, accent)
        .semantics {
            selected = current
            if (favorite) stateDescription = "Favorita"
        }
        .pointerHoverIcon(PointerIcon.Hand)
        .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button,
            onClickLabel = "Abrir", onClick = launch,
            onLongClickLabel = "Opciones de la aplicación", onLongClick = options)
        .drawWithCache {
            val glow = Brush.horizontalGradient(listOf(Color.White.copy(.09f), Color.White.copy(.09f)))
            onDrawBehind {
                if (selection.value > 0f) drawRect(glow, alpha = selection.value)
                if (pressed || hovered || down.value > 0f) {
                    drawRect(accent.copy((if (hovered) .06f else 0f) + .11f * down.value.coerceAtLeast(0f)))
                }
            }
        }
        .heightIn(min = if (compact) 48.dp else 56.dp)
        .padding(horizontal = 12.dp, vertical = if (compact) 1.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (large) 9.dp else 12.dp)) {
        val bitmap = (icon as? BitmapDrawable)?.bitmap
        val disc = Modifier.size(if (large && compact) 30.dp else 36.dp).graphicsLayer {
            scaleX = 1f - .13f * down.value
            scaleY = scaleX
        }
        if (bitmap != null) {
            Image(remember(bitmap) { bitmap.asImageBitmap() }, null, disc)
        } else {
            Box(disc.background(accent.copy(.13f), CircleShape), contentAlignment = Alignment.Center) {
                val initial = remember(label) {
                    if (label.isEmpty()) "?" else label.substring(0, label.offsetByCodePoints(0, 1))
                }
                BasicText(initial, Modifier.clearAndSetSemantics {},
                    style = TextStyle(color = accent, fontSize = 16.sp))
            }
        }
        Column(Modifier.weight(1f)) {
            val name = remember(label, match, accent) {
                buildAnnotatedString {
                    append(label)
                    // Cleaning the label can shorten it. Then the match points nowhere.
                    if (match != null && label == app.label) addStyle(
                        SpanStyle(color = accent, fontWeight = FontWeight.Bold), match.first, match.last + 1)
                }
            }
            BasicText(name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = TextStyle(color = if (current) Color.White else Color(0xfff0f3f8),
                    fontWeight = FontWeight.Medium, fontSize = 16.sp))
            if (duplicate) BasicText(app.packageName, maxLines = 1, overflow = TextOverflow.StartEllipsis,
                style = TextStyle(color = Color(0xffafbbca), fontSize = 12.sp))
        }
        // Keep the text column and its ellipsis steady while arrowing through matches.
        Box(Modifier.size(17.dp), contentAlignment = Alignment.Center) {
            if (favorite) Box(Modifier.graphicsLayer { alpha = 1f - selection.value }) {
                FavoriteMark(accent.copy(.82f), 15.dp, true)
            }
            Canvas(Modifier.matchParentSize()) {
                if (selection.value <= 0f) return@Canvas
                val color = accent.copy(alpha = selection.value)
                val d = 4.dp.toPx()
                val w = 1.65f.dp.toPx()
                val origin = center + Offset(-1.5f*d, .5f*d)
                val elbow = center + Offset(1.5f*d, .5f*d)
                drawLine(color, origin, elbow, w, StrokeCap.Round)
                drawLine(color, elbow, elbow - Offset(0f, 1.65f*d), w, StrokeCap.Round)
                drawLine(color, origin, origin + Offset(d, d), w, StrokeCap.Round)
                drawLine(color, origin, origin + Offset(d, -d), w, StrokeCap.Round)
            }
        }
    }
}
