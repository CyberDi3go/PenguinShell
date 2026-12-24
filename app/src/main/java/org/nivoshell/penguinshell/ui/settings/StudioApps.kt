// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.drawscope.Stroke
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppKey
import org.nivoshell.penguinshell.ui.palette.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.key
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.*

private val snow = GlassInk.text
private val mist = GlassInk.soft
private val night = GlassInk.night
private val mint: Color @Composable get() = LocalTint.current

@Composable
internal fun AppRow(
    app: AppMatcher.App,
    vm: TerminalViewModel,
    s: TerminalSettings,
    catalog: VisibleAppIndex,
    showInitial: Boolean,
    compact: Boolean = false,
    launch: (AppMatcher.App) -> Unit = vm::launchVisibleApp
) {
    val duplicate = catalog.duplicate(app)
    val favorite = remember(catalog, app, s.favorites) { s.favorites.any { catalog.favorite(it) == app } }
    val canPin = remember(catalog, app, s.favorites) {
        favorite || (s.favorites.size < FavoriteValidator.MAX_COUNT && app.packageName.length <= 200 &&
            AppKey.isValid(app.packageName)) || catalog.pinKey(app, s.favorites) != null
    }
    Row(Modifier.fillMaxWidth().pane(RoundedCornerShape(20.dp)).padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).pressBounce(depth = .025f).studioFocus().hand().clickable(role = Role.Button) { launch(app) }
            .heightIn(min = if (compact) 48.dp else 58.dp).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (showInitial) Box(
                Modifier.size(34.dp).background(GlassInk.well, CircleShape).clearAndSetSemantics { },
                contentAlignment = Alignment.Center
            ) {
                val initial = app.label.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '•'
                Type(initial.toString(), 15, mist, FontWeight.Medium)
            }
            Column(Modifier.weight(1f)) {
                Type(app.label, 16, snow, FontWeight.Medium)
                if (duplicate) Type(app.packageName, 12, mist)
            }
        }
        if (canPin) {
            val ink = if (favorite) mint else mist
            val label = if (duplicate) app.label + ", " + app.packageName else app.label
            Canvas(Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape).hand().semantics {
                selected = favorite
                contentDescription = (if (favorite) "Desfijar " else "Fijar ") + label
            }.clickable(role = Role.Button) {
                vm.updateSettings { current ->
                    val keys = current.favorites
                    val changed = catalog.toggleMobile(app, keys)
                    current.copy(favorites = if (changed != keys) changed else catalog.toggle(app, keys))
                }
            }.padding(13.dp)) {
                val u = size.minDimension / 24f
                val star = Path().apply {
                    moveTo(12*u, 2*u)
                    lineTo(15*u, 8.5f*u)
                    lineTo(22*u, 9.5f*u)
                    lineTo(17*u, 14.5f*u)
                    lineTo(18.2f*u, 21.5f*u)
                    lineTo(12*u, 18*u)
                    lineTo(5.8f*u, 21.5f*u)
                    lineTo(7*u, 14.5f*u)
                    lineTo(2*u, 9.5f*u)
                    lineTo(9*u, 8.5f*u)
                    close()
                }
                if (favorite) drawPath(star, ink)
                else drawPath(star, ink, style = Stroke(width = 1.8f*u, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
internal fun rememberVisibleApps(
    vm: TerminalViewModel,
    enabled: Boolean = true,
    order: String? = null
): VisibleAppIndex? {
    val index by produceState<VisibleAppIndex?>(null, vm, enabled, order) {
        value = null
        if (enabled) {
            val apps = vm.visibleApps()
            value = withContext(Dispatchers.Default) { VisibleAppIndex(apps) }
        }
    }
    return index
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppGroups(selected: AppGroup, change: (AppGroup) -> Unit) {
    // Keep every group reachable with enlarged text.
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        AppGroup.entries.forEach { group -> Pill(group.title, group == selected) { change(group) } }
    }
}

@Composable
private fun FavoriteControl(description: String, delta: Int, enabled: Boolean, click: () -> Unit) {
    val ink = if (!enabled) mist.copy(alpha = .35f) else if (delta == 0) mist else mint
    Canvas(Modifier.size(48.dp).pressBounce(enabled, .10f).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = .065f))
        .studioFocus().hand(enabled).semantics { contentDescription = description }
        .clickable(enabled = enabled, role = Role.Button, onClick = click)) {
        val pen = 2.dp.toPx()
        val x = Offset(6.dp.toPx(), 0f)
        val y = Offset(0f, 6.dp.toPx())
        if (delta == 0) {
            drawLine(ink, center - x - y, center + x + y, pen, StrokeCap.Round)
            drawLine(ink, center - x + y, center + x - y, pen, StrokeCap.Round)
        } else {
            val dy = y * delta.toFloat()
            val tip = center + dy
            drawLine(ink, center - dy, tip, pen, StrokeCap.Round)
            drawLine(ink, center - x, tip, pen, StrokeCap.Round)
            drawLine(ink, center + x, tip, pen, StrokeCap.Round)
        }
    }
}

@Composable
internal fun FavoriteRow(
    entry: AppMatcher.App?, duplicate: Boolean, position: Int, count: Int, stacked: Boolean,
    launch: (AppMatcher.App) -> Unit, move: (Int) -> Unit, remove: () -> Unit
) {
    val label = entry?.label ?: "Favorita " + (position + 1)
    @Composable fun Name(modifier: Modifier) {
        Column(modifier.clip(RoundedCornerShape(14.dp)).studioFocus().hand(entry != null)
            .clickable(enabled = entry != null, role = Role.Button) { entry?.let(launch) }
            .heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalArrangement = Arrangement.Center) {
            Type(entry?.label ?: "No disponible", 14, snow)
            if (duplicate && entry != null) Type(entry.packageName, 12, mist)
        }
    }
    @Composable fun Controls() {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FavoriteControl("Subir $label", -1, position > 0) { move(-1) }
            FavoriteControl("Bajar $label", 1, position < count - 1) { move(1) }
            FavoriteControl("Quitar $label de favoritas", 0, true, remove)
        }
    }
    if (stacked) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Name(Modifier.fillMaxWidth())
        Controls()
    } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Name(Modifier.weight(1f))
        Controls()
    }
}

/** Hidden package names stay out of the panel until the owner opens this list. */
@Composable
internal fun HiddenApps(query: String) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<Map<String, String>?>(null) }
    var page by remember(query) { mutableIntStateOf(0) }
    LaunchedEffect(context) {
        rows = withContext(Dispatchers.IO) {
            val hidden = org.nivoshell.penguinshell.data.LocalStore.get(context).hidden()
            if (hidden.isEmpty()) return@withContext emptyMap()
            val apps = runCatching { org.nivoshell.penguinshell.system.AndroidController(context).listApps() }
                .getOrDefault(emptyList()).associate { it.packageName to it.label }
            hidden.sortedBy { AppMatcher.norm(apps[it] ?: it) }.associateWith { key -> apps[key] ?: key }
        }
    }
    val list = remember(rows, query) {
        rows?.filter { (id, name) ->
            query.isEmpty() || query in AppMatcher.norm(name) || id.contains(query, ignoreCase = true)
        }
    }
    val duplicates = remember(rows) {
        rows?.values?.groupingBy { AppMatcher.norm(it) }?.eachCount()?.filterValues { it > 1 }?.keys.orEmpty()
    }
    when {
        list == null -> Type("Cargando…", 14, mist)
        list.isEmpty() && query.isNotEmpty() -> Type("Sin coincidencias entre las ocultas.", 14, mist)
        list.isEmpty() -> Type(if (BuildConfig.FLAVOR == "full")
            "No hay aplicaciones ocultas. Para ocultar una, mantén pulsado su icono en Móvil."
            else "No hay aplicaciones ocultas.", 14, mist)
        else -> {
            Type("Al mostrar una app volverá a aparecer en Penguin Shell.", 14, mist)
            val current = minOf(page, (list.size - 1) / 6)
            val shown = list.entries.drop(current * 6).take(6)
            for ((id, name) in shown) androidx.compose.runtime.key(id) {
                val label = if (AppMatcher.norm(name) in duplicates) "$name · $id" else name
                Chip("Mostrar $label", modifier = Modifier.fillMaxWidth()) {
                    scope.launch {
                        val left = withContext(Dispatchers.IO) {
                            val store = org.nivoshell.penguinshell.data.LocalStore.get(context)
                            store.unhide(id)
                            store.hidden()
                        }
                        rows = rows?.filterKeys { it in left }
                    }
                }
            }
            if (list.size > 6) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Anterior", modifier = Modifier.weight(1f), enabled = current > 0) { page = current - 1 }
                Chip("Siguiente", modifier = Modifier.weight(1f), enabled = (current + 1) * 6 < list.size) { page = current + 1 }
            }
        }
    }
}
