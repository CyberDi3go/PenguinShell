// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.core.HomeGroups
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import org.nivoshell.penguinshell.ui.mobile.FloatingHome

/** Glass with up to four of the apps inside, drawn once per change. */
internal fun renderGroupBall(edge: Int, icons: List<Bitmap>, accent: Color): Bitmap {
    val image = Bitmap.createBitmap(edge, edge, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)
    drawWidgetGlass(canvas, lerp(accent, Color.White, .24f))
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val shown = icons.take(4)
    val size = edge * if (shown.size == 1) .46f else .29f
    val step = edge * .165f
    val box = RectF()
    shown.forEachIndexed { i, icon ->
        // Two apps share the middle row. The third stands centered below.
        val x = when { shown.size == 1 -> 0f; shown.size == 3 && i == 2 -> 0f; i % 2 == 0 -> -step; else -> step }
        val y = when { shown.size <= 2 -> 0f; i < 2 -> -step; else -> step }
        val cx = edge * .5f + x
        val cy = edge * .5f + y
        box.set(cx - size / 2, cy - size / 2, cx + size / 2, cy + size / 2)
        canvas.drawBitmap(icon, null, box, paint)
    }
    return image
}

/** Real bodies for the groups that the user keeps on Home. An empty group has no ball. */
@Composable
internal fun rememberGroupBalls(
    names: List<String>, members: Map<String, List<App>>, artwork: (App) -> Drawable,
    accent: Color, edge: Int, resources: Resources, open: (String) -> Unit
): List<WidgetBall> {
    val current by rememberUpdatedState(open)
    val balls = ArrayList<WidgetBall>(names.size)
    for (name in names) key(name) {
        val apps = members[name].orEmpty()
        if (apps.isNotEmpty()) {
            val icons = apps.take(4).mapNotNull { (artwork(it) as? BitmapDrawable)?.bitmap }
            balls.add(remember(name, icons, apps.size, accent, edge) {
                val image = BitmapDrawable(resources, renderGroupBall(edge, icons, accent)).apply { paint.isFilterBitmap = true }
                WidgetBall(FloatingHome.GROUP_PREFIX + name, image,
                    HomeGroups.title(name) + if (apps.size == 1) ", una aplicación" else ", ${apps.size} aplicaciones") { current(name) }
            })
        }
    }
    return balls
}

@Composable
private fun Sheet(accent: Color, title: String, onClose: () -> Unit, content: @Composable ColumnScope.(Boolean) -> Unit) {
    LauncherBackHandler { onClose() }
    Box(Modifier.fillMaxSize().background(GlassScrim).semantics {
        paneTitle = title
        isTraversalGroup = true
    }) {
        Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null,
            onClickLabel = "Cerrar", onClick = onClose))
        // The safe area ends where the keyboard begins. In what is left, a short
        // sheet gives up its buttons before the field or the list.
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center) {
            val short = maxHeight < 250.dp * LocalDensity.current.fontScale
            Column(Modifier.widthIn(max = 422.dp).fillMaxWidth()
                .carried(rememberSheetMotion(dismiss = onClose))
                .sheet()
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
                .padding(12.dp)) { content(short) }
        }
    }
}

@Composable
private fun NameField(text: String, hint: String, accent: Color, modifier: Modifier, onDone: () -> Unit, change: (String) -> Unit) {
    BasicTextField(text, { change(it.filterNot(Char::isISOControl).take(24)) },
        modifier.background(Color.Black.copy(.24f), RoundedCornerShape(16.dp)).semantics { contentDescription = "Nombre del grupo" },
        singleLine = true, cursorBrush = SolidColor(accent),
        textStyle = TextStyle(color = PanelInk, fontSize = 17.sp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { input ->
            Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) BasicText(hint, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = PanelQuiet, fontSize = 16.sp))
                input()
            }
        })
}

@Composable
private fun PanelButton(
    label: String, accent: Color, modifier: Modifier = Modifier, strong: Boolean = false,
    enabled: Boolean = true, click: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Box(modifier.pressBounce(enabled).studioFocus(shape, accent).clip(shape)
        .background(if (strong) accent.copy(if (enabled) .9f else .25f) else Color.White.copy(.08f))
        .pointerHoverIcon(PointerIcon.Hand).clickable(enabled = enabled, role = Role.Button, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        BasicText(label, style = TextStyle(color = if (strong && enabled) Color(0xff071019) else PanelInk,
            fontSize = 14.sp, fontWeight = FontWeight.SemiBold))
    }
}

/** The apps of one group. Editing shows every app with a mark to put it in or take it out. */
@Composable
internal fun MobileGroupPanel(
    name: String, members: List<App>, index: VisibleAppIndex, artwork: (App) -> Drawable, accent: Color,
    animated: Boolean, onLaunch: (App, Rect) -> Unit, onOptions: (App) -> Unit,
    onSave: (title: String, apps: List<App>) -> Unit, onUnpin: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit,
    startEditing: Boolean = false
) {
    var editing by remember(name) { mutableStateOf(startEditing) }
    var title by remember(name) { mutableStateOf(HomeGroups.title(name)) }
    val chosen = remember(name, editing) { mutableStateListOf<App>().apply { addAll(members) } }
    val everything = remember(index, editing) {
        if (!editing) emptyList() else members + AppLetters.sorted(index.apps).filterNot { it in members }
    }
    fun save() {
        if (chosen.isEmpty() || HomeGroups.slug(title) == null) return
        editing = false
        onSave(title, chosen.toList())
    }
    Sheet(accent, HomeGroups.title(name), { if (editing && !startEditing) editing = false else onClose() }) { short ->
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (editing) NameField(title, "Nombre del grupo", accent, Modifier.weight(1f), ::save) { title = it }
            else Column(Modifier.weight(1f)) {
                BasicText(HomeGroups.title(name), Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(color = PanelInk, fontSize = 21.sp, fontWeight = FontWeight.SemiBold))
                BasicText(if (members.size == 1) "Una aplicación" else "${members.size} aplicaciones",
                    style = TextStyle(color = PanelQuiet, fontSize = 13.sp))
            }
            MobileDismissButton("Cerrar", accent, animated, onClose)
        }
        val rows = if (editing) everything else members
        LazyVerticalGrid(GridCells.Adaptive(80.dp), Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 430.dp)) {
            items(rows, key = { it.packageName }) { app ->
                if (editing) AppTile(app, artwork(app), accent, animated, checked = app in chosen) {
                    if (!chosen.remove(app)) chosen.add(app)
                } else AppTile(app, artwork(app), accent, animated, onOptions = { onOptions(app) }) { onLaunch(app, it) }
            }
        }
        if (short && editing) return@Sheet
        Spacer(Modifier.height(10.dp))
        if (editing) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton("Borrar grupo", accent, Modifier.weight(1f), click = onDelete)
            PanelButton("Guardar", accent, Modifier.weight(1f), strong = true,
                enabled = chosen.isNotEmpty() && HomeGroups.slug(title) != null, click = ::save)
        } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelButton("Quitar del inicio", accent, Modifier.weight(1f), click = onUnpin)
            PanelButton("Editar", accent, Modifier.weight(1f)) { editing = true }
        }
    }
}

/** From the menu of an app: which groups it belongs to, and a field for a new one. */
@Composable
internal fun MobileGroupPicker(
    app: App, groups: Map<String, List<String>>, accent: Color, animated: Boolean,
    onToggle: (String) -> Unit, onCreate: (String) -> Unit, onClose: () -> Unit
) {
    var title by remember { mutableStateOf("") }
    val slug = HomeGroups.slug(title)
    fun create() { if (slug != null) onCreate(slug) }
    Sheet(accent, "Grupos", onClose) { short ->
        if (!short) Row(Modifier.fillMaxWidth().padding(start = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText("Grupos", Modifier.semantics { heading() },
                    style = TextStyle(color = PanelInk, fontSize = 21.sp, fontWeight = FontWeight.SemiBold))
                BasicText(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(color = PanelQuiet, fontSize = 13.sp))
            }
            MobileDismissButton("Cerrar", accent, animated, onClose)
        }
        if (groups.isNotEmpty()) Column(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((name, keys) in groups) {
                val on = app.packageName in keys
                val shape = RoundedCornerShape(18.dp)
                Row(Modifier.fillMaxWidth().studioFocus(shape, accent).clip(shape)
                    .background(if (on) Color.White.copy(.13f) else Color.White.copy(.045f)).pointerHoverIcon(PointerIcon.Hand)
                    .clickable(role = Role.Checkbox) { onToggle(name) }
                    .semantics { toggleableState = androidx.compose.ui.state.ToggleableState(on) }
                    .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText(HomeGroups.title(name), Modifier.weight(1f), style = TextStyle(color = PanelInk, fontSize = 16.sp, fontWeight = FontWeight.Medium))
                    BasicText(if (on) "Dentro" else keys.size.toString(),
                        style = TextStyle(color = if (on) accent else PanelQuiet, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            NameField(title, "Grupo nuevo", accent, Modifier.weight(1f), ::create) { title = it }
            PanelButton("Crear", accent, strong = true, enabled = slug != null, click = ::create)
        }
    }
}
