// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.ui.Screen
import org.nivoshell.penguinshell.ui.TerminalViewModel

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.text.style.TextOverflow
import org.nivoshell.penguinshell.BuildConfig

private val card = RoundedCornerShape(26.dp)
private val tile = RoundedCornerShape(16.dp)
private val white = Color(0xfff3f6fe)
private val quiet = Color(0xffbac9dd)

/** Only the active editor can have an IME connection. Keep drafts off saved-state bundles. */
@Composable
internal fun DesktopAppSearch(
    vm: TerminalViewModel,
    accent: Color,
    level: Int,
    onDismiss: () -> Unit,
    initial: WorkPage = WorkPage.Apps,
    fromDesktop: Boolean = true
) {
    // Settings opens only the private file window. The terminal shortcut and
    // the Xfce magnifier retain their tools and existing keyboard shortcuts.
    val filesOnly = remember(initial, fromDesktop) {
        initial == WorkPage.Verify ||
            (initial == WorkPage.Files && !fromDesktop && vm.screen != Screen.Terminal)
    }
    var page by remember(initial) { mutableStateOf(initial) }
    val draft by remember { lazy(LazyThreadSafetyMode.NONE, ::NotebookDraft) }
    val calculation by remember { lazy(LazyThreadSafetyMode.NONE, ::CalculationDraft) }
    val context = LocalContext.current
    var copying by remember(initial) { mutableStateOf(false) }
    fun dismiss() {
        if (copying) {
            android.widget.Toast.makeText(context,
                "Espera a que termine la copia o pulsa Cancelar para salir.",
                android.widget.Toast.LENGTH_SHORT).show()
        } else onDismiss()
    }
    Dialog(
        onDismissRequest = ::dismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
            securePolicy = if (page.privateContent) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit
        )
    ) {
        org.nivoshell.penguinshell.LauncherDialogBars()
        CompositionLocalProvider(LocalTint provides accent) {
            val keyboard = LocalSoftwareKeyboardController.current
            val focus = LocalFocusManager.current
            fun close() {
                keyboard?.hide()
                dismiss()
            }
            fun select(next: WorkPage) {
                if (copying || page == next) return
                focus.clearFocus()
                keyboard?.hide()
                page = next
            }
            val fill = remember(accent, level) {
                val opacity = if (level > 0 && android.os.Build.VERSION.SDK_INT >= 31) .97f else 1f
                Brush.linearGradient(listOf(
                    lerp(Color(0xff152337), accent, .09f).copy(alpha = opacity),
                    Color(0xff090f1a).copy(alpha = opacity)
                ))
            }
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(),
                contentAlignment = Alignment.Center) {
                val scale = LocalDensity.current.fontScale
                val width = maxWidth
                val compact = StudioLayout.compactSearch(maxWidth.value, maxHeight.value, scale)
                val space = if (compact) 4.dp else 12.dp
                val showInitial = StudioLayout.showInitial(maxWidth.value.coerceAtMost(660f), scale)
                Box(Modifier.matchParentSize().clearAndSetSemantics { }
                    .clickable(remember { MutableInteractionSource() }, indication = null) { close() })
                Column(
                    Modifier.padding(space).widthIn(max = 660.dp).heightIn(max = 700.dp)
                        .fillMaxSize().clip(card).background(fill).border(1.dp, accent.copy(.24f), card)
                        .semantics { paneTitle = if (filesOnly) "Archivos" else page.label }
                        .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
                        .onPreviewKeyEvent { event ->
                            val n = event.nativeKeyEvent
                            val index = n.keyCode - android.view.KeyEvent.KEYCODE_1
                            if (!filesOnly && n.isCtrlPressed && !n.isAltPressed && !n.isMetaPressed &&
                                !n.isShiftPressed && index in WorkPage.shortcuts.indices) {
                                if (event.type == KeyEventType.KeyDown && n.repeatCount == 0) select(WorkPage.shortcuts[index])
                                true
                            } else if (event.key == Key.Escape) {
                                if (event.type == KeyEventType.KeyUp) close()
                                true
                            } else false
                        }
                        .padding(space),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 9.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CloseSearch(accent, ::close)
                        if (filesOnly) {
                            BasicText("Archivos", Modifier.weight(1f).semantics { heading() },
                                style = TextStyle(color = white, fontWeight = FontWeight.SemiBold, fontSize = 20.sp))
                            return@Row
                        }
                        val tabs = rememberScrollState()
                        LaunchedEffect(page, tabs.maxValue) {
                            if (tabs.maxValue != Int.MAX_VALUE) tabs.scrollTo(when (page) {
                                WorkPage.Files, WorkPage.Output -> tabs.maxValue
                                WorkPage.Tools -> tabs.maxValue / 2
                                else -> 0
                            })
                        }
                        Row(Modifier.weight(1f).horizontalScroll(tabs),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            WorkPage.shortcuts.forEach { tab ->
                                val active = tab == page
                                Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(tile)
                                    .background(if (active) accent else Color.Transparent)
                                    .studioFocus(tile).pointerHoverIcon(PointerIcon.Hand)
                                    .selectable(active, enabled = !copying, role = Role.Tab) { select(tab) }
                                    .padding(horizontal = when { width < 380.dp -> 4.dp; width < 445.dp -> 8.dp; else -> 13.dp }, vertical = 6.dp),
                                    contentAlignment = Alignment.Center) {
                                    BasicText(tab.label, maxLines = 1, style = TextStyle(
                                        fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                        color = if (active) Color(0xff071525) else if (copying) quiet.copy(.5f) else white))
                                }
                            }
                        }
                    }
                    val body = Modifier.weight(1f).fillMaxWidth()
                    when (page) {
                        WorkPage.Apps -> AppSearchPanel(vm, accent, fromDesktop, compact, showInitial, body, ::close)
                        WorkPage.Notes -> WorkNotes(vm, accent, body, draftState = draft)
                        WorkPage.Tools -> WorkTools(accent, calculation, body)
                        WorkPage.Output -> WorkOutput(vm, accent, body)
                        WorkPage.Files, WorkPage.Verify -> WorkFiles(accent, body,
                            initialVerify = page == WorkPage.Verify, onBusyChange = { copying = it })
                    }
                }
            }
        }
    }
}

@Composable
private fun AppSearchPanel(
    vm: TerminalViewModel, accent: Color, fromDesktop: Boolean, compact: Boolean,
    showInitial: Boolean, modifier: Modifier, close: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var launching by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val catalog = rememberVisibleApps(vm, order = settings.appSort)
    val currentCatalog = rememberUpdatedState(catalog)
    var choice by remember { mutableStateOf<WorkPick?>(null) }
    val scope = rememberCoroutineScope()
    val desktop = BuildConfig.FLAVOR == "full"
    fun rows(text: String) = WorkResults.build(text, currentCatalog.value, settings.favorites, desktop)
    val matches = remember(catalog, query, settings.favorites) { rows(query) }
    val list = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val strip = desktop && query.isBlank()
    val position = matches.chosen(choice)?.let { matches.ids.indexOf(it) } ?: -1
    val target = if (position < 0 || error != null) 0 else position + if (strip) 1 else 0
    fun open(app: AppMatcher.App) {
        if (launching) return
        launching = true
        scope.launch {
            error = vm.tryLaunchVisibleApp(app)
            if (error == null) {
                if (!fromDesktop) vm.closePanels()
                close()
            } else launching = false
        }
    }
    fun program(item: WorkLinux) {
        if (launching) return
        launching = true
        error = vm.openWorkProgram(item, fromDesktop)
        if (error == null) close() else launching = false
    }
    fun submit(text: String) {
        val result = rows(text)
        val chosen = result.chosen(choice)
        // Arrow selection is explicit. Otherwise Android alone can open on Enter
        // and only if a single literal result has no competing desktop match.
        if (chosen != null) {
            result.apps.firstOrNull { it.packageName == chosen }?.let { open(it); return }
            result.linux.firstOrNull { "linux/" + it.verb == chosen }?.let { program(it); return }
        } else if (choice == null && result.linux.isEmpty()) {
            currentCatalog.value?.forEnter(text)?.let { open(it); return }
        }
        keyboard?.hide()
    }
    LaunchedEffect(query, target, error) {
        // Avoid forcing an extra synchronous measurement for every character at the top.
        if (target == 0) {
            if (list.canScrollBackward) list.scrollToItem(0)
        } else {
            val layout = list.layoutInfo
            val row = layout.visibleItemsInfo.firstOrNull { it.index == target }
            if (row == null || row.offset < layout.viewportStartOffset ||
                row.offset + row.size > layout.viewportEndOffset) list.scrollToItem(target)
        }
    }
    val byPackage = remember(catalog) { catalog?.apps?.associateBy { it.packageName }.orEmpty() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 9.dp)) {
        PhoneSearchField(accent, query.isNotEmpty(),
            onEdit = { text ->
                if (query != text) {
                    choice = null
                    error = null
                    query = text
                }
            }, onSubmit = ::submit, onMove = { text, down ->
                error = null
                choice = WorkPick.move(text, rows(text).ids, choice, down)
            }, onClose = close
        )
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)) {
            val message = error ?: when {
                matches.ids.isNotEmpty() -> null
                catalog == null -> "Cargando aplicaciones…"
                query.isBlank() -> "No hay aplicaciones del móvil visibles."
                else -> "Sin coincidencias"
            }
            if (message != null) item(key = "status") {
                BasicText(message, Modifier.padding(10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = TextStyle(color = if (error == null) quiet else Color(0xffffb3ac), fontSize = 15.sp))
            }
            if (strip) item("desktop") {
                LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(WorkLinux.entries, key = { it.verb }) { item ->
                        ProgramTile(item, accent, true) { program(item) }
                    }
                }
            }
            items(matches.ids, key = { "app-" + it }) { id ->
                val highlighted = id == choice?.id
                val highlight = if (highlighted) Modifier.border(2.dp, accent, tile)
                    .semantics { selected = true } else Modifier
                Box(highlight) {
                    val app = byPackage[id]
                    if (app != null && catalog != null) {
                        AppRow(app, vm, settings, catalog, showInitial, compact, ::open)
                    } else {
                        matches.linux.firstOrNull { "linux/" + it.verb == id }?.let { item ->
                            ProgramTile(item, accent, false) { program(item) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramTile(item: WorkLinux, accent: Color, short: Boolean, open: () -> Unit) {
    val tint = when (item) {
        WorkLinux.Writer, WorkLinux.Docs -> Color(0xff92ccff)
        WorkLinux.Calc, WorkLinux.Console -> Color(0xff81e7ba)
        WorkLinux.Slides, WorkLinux.Draw, WorkLinux.Pdf -> Color(0xffffbc96)
        else -> accent
    }
    val width = if (short) Modifier.widthIn(min = 104.dp, max = 208.dp) else Modifier.fillMaxWidth()
    Column(width.clip(tile).background(tint.copy(.10f)).border(1.dp, tint.copy(.18f), tile)
        .studioFocus(tile).pointerHoverIcon(PointerIcon.Hand)
        .clickable(role = Role.Button, onClick = open).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        BasicText(if (!short) "Xfce · " + item.detail else if (item.detail.startsWith("LibreOffice")) "Xfce · Opcional" else "Xfce",
            style = TextStyle(color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(item.title, style = TextStyle(color = white, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun CloseSearch(accent: Color, dismiss: () -> Unit) {
    Canvas(Modifier.size(48.dp).clip(CircleShape).studioFocus(CircleShape).pointerHoverIcon(PointerIcon.Hand)
        .semantics { contentDescription = "Cerrar panel" }
        .clickable(role = Role.Button, onClick = dismiss).padding(13.dp)) {
        val u = size.width / 24f
        drawLine(accent, Offset(4*u, 12*u), Offset(20*u, 12*u), 2*u, StrokeCap.Round)
        drawLine(accent, Offset(4*u, 12*u), Offset(11*u, 5*u), 2*u, StrokeCap.Round)
        drawLine(accent, Offset(4*u, 12*u), Offset(11*u, 19*u), 2*u, StrokeCap.Round)
    }
}
