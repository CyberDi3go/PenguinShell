// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.drawscope.Stroke
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.ui.palette.*
import org.nivoshell.penguinshell.ui.Screen
import org.nivoshell.penguinshell.ui.terminal.PrivateIme
import org.nivoshell.penguinshell.ui.terminal.PromptInput
import org.nivoshell.penguinshell.ui.terminal.keypadEnter
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.launch
import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.theme.*

private val snow = GlassInk.text
private val mist = GlassInk.soft
private val night = GlassInk.night
private val stroke = GlassInk.line
private val mint: Color @Composable get() = LocalTint.current

// Keep terminal utilities searchable without a second list of settings.
// Keep terminal utilities searchable without a second list of settings.
private val descriptions = mapOf(
    "Ctrl+R" to "Buscar en el historial", "help" to "Ayuda", "man" to "Manual",
    "hide" to "Ocultar una aplicación", "unhide" to "Mostrar una aplicación oculta",
    "clear" to "Limpiar pantalla", "doctor" to "Diagnóstico"
)

private val commands by lazy {
    (PaletteCatalog.uiEntries() + PaletteCatalog.common).mapNotNull { entry ->
        descriptions[entry.command]?.let { label -> entry to AppMatcher.norm(entry.command + " " + label) }
    }
}

@Composable
private fun SearchField(
    value: String,
    hint: String,
    requester: FocusRequester,
    compact: Boolean,
    onSubmit: () -> Unit,
    edit: (String) -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    var focused by remember { mutableStateOf(false) }
    val outline = if (focused) mint.copy(alpha = .82f) else stroke
    val icon = if (focused) mint else mist
    Row(Modifier.fillMaxWidth().clip(shape).background(GlassInk.well)
        .border(if (focused) 2.dp else 1.dp, outline, shape)
        .heightIn(min = if (compact) 48.dp else 54.dp)
        .padding(start = if (compact) 8.dp else 15.dp, end = if (value.isEmpty()) 12.dp else 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
        if (!compact || value.isEmpty()) Canvas(Modifier.size(19.dp)) {
            val u = size.width / 20
            drawCircle(icon, 6.6f * u, Offset(8.7f * u, 8.7f * u), style = Stroke(u * 1.8f))
            drawLine(icon, Offset(14 * u, 14 * u), Offset(19 * u, 19 * u), u * 2f, StrokeCap.Round)
        }
        PrivateIme {
            BasicTextField(
                value, { edit(PromptInput.singleLine(it.take(80))) },
                Modifier.weight(1f).focusRequester(requester).onFocusChanged { focused = it.isFocused }
                    .semantics { contentDescription = hint }
                    .keypadEnter(submit = onSubmit)
                    .onPreviewKeyEvent { event ->
                        if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.repeatCount == 0)
                            onSubmit()
                        true
                    }
                    .heightIn(min = 48.dp).padding(vertical = if (compact) 8.dp else 12.dp),
                singleLine = true,
                cursorBrush = SolidColor(mint),
                textStyle = TextStyle(color = snow, fontSize = 16.sp),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) BasicText(
                            hint, style = TextStyle(color = mist, fontSize = 15.sp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        field()
                    }
                }
            )
        }
        if (value.isNotEmpty()) ClearSearchButton(mint) {
            edit("")
            requester.requestFocus()
        }
    }
}

// Keep the results and their position while visiting a section. Nothing here is
// saveable, so searches go away as soon as the settings sheet is dismissed.
@Stable
private class IndexState(section: StudioSection? = null) {
    var group by mutableStateOf(AppGroup.from(section))
        private set
    val requester = FocusRequester()
    val list = LazyListState()
    var query by mutableStateOf("")
        private set

    fun edit(value: String) {
        if (value == query) return
        query = value
        list.requestScrollToItem(0)
    }

    fun select(next: AppGroup) {
        if (group == next) return
        group = next
        query = ""
        list.requestScrollToItem(0)
    }
}

@Composable
private fun ResultHeading(title: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 5.dp).semantics(mergeDescendants = true) { heading() },
        horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Type(title, 15, mist, FontWeight.SemiBold)
        Type(count.toString(), 13, mint, FontWeight.SemiBold,
            Modifier.background(mint.copy(alpha = .10f), CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

/** What every page of the settings shares: the frosted bar, the width of the column and the back motion. */
private class Chrome(
    val frosted: Boolean, val inset: Dp, val topInset: Dp, val maxWidth: Dp, val animate: Boolean, val close: () -> Unit
) {
    val column = Modifier.widthIn(max = maxWidth).fillMaxSize().padding(horizontal = inset)

    @Composable
    fun Bar(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(top = topInset).padding(horizontal = inset)
            .padding(top = 8.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun TitleRow(page: StudioPage, iconDone: Boolean, showVersion: Boolean, lines: Int, back: () -> Unit, done: () -> Unit) {
    val home = page == StudioPage.Home
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        if (!home) RoundAction("Atrás", click = back) { BackMark() }
        Column(Modifier.weight(1f)) {
            if (showVersion) Type("Penguin Shell " + BuildConfig.VERSION_NAME, 13, mint, FontWeight.SemiBold)
            BasicText(page.title, Modifier.semantics { heading() },
                style = TextStyle(color = snow, fontSize = if (home) 30.sp else 23.sp,
                    lineHeight = if (home) 35.sp else 27.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.3).sp),
                maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        if (iconDone) RoundAction("Listo", mint, done) { CheckMark(night) } else Chip("Listo", true, click = done)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Index(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, page: StudioPage, compact: Boolean, chrome: Chrome,
    index: IndexState, wide: Boolean, width: Float, title: @Composable () -> Unit,
    go: (StudioPage, StudioSection?) -> Unit, exit: () -> Unit
) {
    val focus=LocalFocusManager.current
    val keyboard=LocalSoftwareKeyboardController.current
    val query = index.query
    val scale = LocalDensity.current.fontScale
    val showInitial = StudioLayout.showInitial(width, scale)
    val stacked = StudioLayout.stackedFavorite(width, scale)
    val q=remember(query){AppMatcher.norm(query)}
    val home=page==StudioPage.Home
    val appsPage=page==StudioPage.Apps
    val hidden = appsPage && index.group == AppGroup.Hidden
    val favorites = appsPage && index.group == AppGroup.Favorites
    val context = androidx.compose.ui.platform.LocalContext.current
    // The settings landing page never enumerates apps. The separate hidden
    // catalog is read only after an explicit selection on the Apps page.
    val needApps = (appsPage && !hidden) || (home && q.isNotEmpty())
    val catalog = rememberVisibleApps(vm, needApps, s.appSort)
    val matches = remember(catalog, needApps, q, favorites, s.favorites) {
        when {
            !needApps || catalog == null || (favorites && q.isEmpty()) -> emptyList()
            favorites -> {
                val found = catalog.matching(q).toHashSet()
                catalog.favorites(s.favorites).filter { it in found }
            }
            else -> catalog.matching(q)
        }
    }
    val monitor = home && q.length >= 2 && (
        listOf("monitor de rendimiento", "rendimiento", "cpu", "ram", "memoria", "debug",
            "depuracion", "consumo", "modo debug", "monitor flotante").any { it.startsWith(q) })
    val startup=remember(home,q) { home && BuildConfig.FLAVOR=="full" && StudioStart.matches(q) }
    val desktop=remember(page,q) {
        if(BuildConfig.FLAVOR!="full" || !home || q.isEmpty()) null else DesktopShortcut.find(q)
    }
    val categories = remember(home, q, desktop) {
        if (home) StudioSearch.results(q, BuildConfig.FLAVOR == "full", desktop) else emptyList()
    }
    val picks=remember(page,q){
        if(!home || q.isEmpty()) emptyList()
        else commands.mapNotNull { (entry,index) -> entry.takeIf { q in index } }
    }
    val sideBySide = wide && startup && q.isEmpty() && vm.paletteLine == null
    LaunchedEffect(home, studio) { if (home) studio.profiles.ensure() }
    val themeName = studio.resolve(s.themeId).displayName
    fun summary(target: StudioPage) = StudioSummary.of(target, s, themeName, studio.accentLabel, studio.profiles.active)
    fun open(result: StudioSearch.Result) {
        if (result.page != StudioPage.Documents) {
            go(result.page, result.section)
            return
        }
        focus.clearFocus()
        keyboard?.hide()
        if (vm.canOpenWork()) {
            vm.openWork(if (result.section == StudioSection.Verify) WorkPage.Verify else WorkPage.Files)
        } else {
            android.widget.Toast.makeText(context, "Termina la operación en curso para abrir Archivos.",
                android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // A text input connection can outlive several queries. Read the currently
    // displayed result on Enter, and ignore an edit still awaiting composition.
    val destination by rememberUpdatedState(
        StudioSearch.forEnter(
            query, categories, appsReady = catalog != null,
            hasOtherResults = startup || monitor || desktop != null || picks.isNotEmpty() || matches.isNotEmpty()
        )?.let { StudioSearch.Destination(query, it) }
    )
    LauncherBackHandler(enabled = query.isNotEmpty()) { index.edit("") }
    GlassFrame(chrome.frosted, {
        if (index.list.firstVisibleItemIndex > 0) 4000 else index.list.firstVisibleItemScrollOffset
    }, bar = { chrome.Bar {
        if (!compact) title()
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            if (compact && !home) RoundAction("Atrás", click = { go(StudioPage.Home, null) }) { BackMark() }
            Box(Modifier.weight(1f)) {
                SearchField(query,when {
                    compact -> "Buscar"
                    hidden -> "Buscar entre las ocultas"
                    favorites -> "Buscar entre las favoritas"
                    appsPage -> "Buscar aplicaciones"
                    else -> "Buscar apps, ajustes o comandos"
                }, requester = index.requester, compact = compact, onSubmit = {
                    val result = destination?.resolve(index.query)
                    if (result != null) open(result) else keyboard?.hide()
                }, edit = index::edit)
            }
            if (compact) RoundAction("Listo", mint, chrome.close) { CheckMark(night) }
        }
    } }) { top ->
        LazyColumn(chrome.column, state = index.list, verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = top + 8.dp, bottom = 24.dp)) {
            if (sideBySide) item(key = "startup") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.weight(1f)) { StartupCard(vm, desktop, exit) }
                    Box(Modifier.weight(1.2f)) { PageTiles(categories, ::summary, ::open) }
                }
            }
            // The sections come first. A search for the start mode shows its card on top.
            else if (startup && q.isNotEmpty()) item(key = "startup") { StartupCard(vm, desktop, null) }
            else if (desktop == DesktopShortcut.Open) item(key = "desktop") { OpenDesktop(vm, primary = true) }
            if (home && q.isEmpty() && vm.paletteLine != null) item(key = "copy") {
                Chip("Copiar línea seleccionada", modifier = Modifier.fillMaxWidth()) {
                    vm.onPalettePick(PaletteEntry("copy", "", kind = PaletteKind.CopyLine))
                }
            }
            if (!sideBySide && categories.isNotEmpty()) item(key = "categories") {
                if (q.isEmpty()) PageTiles(categories, ::summary, ::open) else SectionLinks(categories, ::open)
            }
            if (startup && q.isEmpty() && !sideBySide) item(key = "startup") { StartupCard(vm, null, exit) }
            if (monitor) item(key = "performance") {
                Glass {
                    MonitorSwitch(studio) {
                        focus.clearFocus()
                        keyboard?.hide()
                    }
                }
            }
            if (appsPage && q.isEmpty()) item(key = "group") {
                AppGroups(index.group) { group ->
                    focus.clearFocus()
                    keyboard?.hide()
                    index.select(group)
                }
            }
            if (hidden) item(key = "hidden") { Glass { HiddenApps(q) } }
            else if (appsPage && q.isEmpty() && !favorites) item(key = "order") {
                val order = listOf("name", "recent", "frequent")
                Segments(listOf("Nombre", "Recientes", "Frecuentes"), order.indexOf(s.appSort)) { i ->
                    vm.updateSettings { it.copy(appSort = order[i]) }
                }
                val count = s.favorites.size
                val message = if (count < FavoriteValidator.MAX_COUNT)
                    "Pulsa la estrella para añadir una favorita. $count de " + FavoriteValidator.MAX_COUNT
                else "Tienes $count favoritas. Quita una para añadir otra."
                Type(message, 14, mist, modifier = Modifier.padding(8.dp))
            }
            if (favorites && q.isEmpty() && catalog != null) {
                if (s.favorites.isEmpty()) item("no-favorites") {
                    Type("Pulsa la estrella en Todas para añadir una favorita.", 14, mist, modifier = Modifier.padding(8.dp))
                }
                items(s.favorites, key = { "favorite-" + it }) { name ->
                    val entry = catalog.favorite(name)
                    FavoriteRow(entry, entry != null && catalog.duplicate(entry),
                        s.favorites.indexOf(name), s.favorites.size, stacked,
                        launch = vm::launchVisibleApp,
                        move = { delta ->
                            vm.updateSettings { current ->
                                val keys = current.favorites
                                current.copy(favorites = FavoriteValidator.move(keys, keys.indexOf(name), delta))
                            }
                        },
                        remove = { vm.updateSettings { it.copy(favorites = it.favorites - name) } }
                    )
                }
            }
            if (needApps && catalog == null) item("loading") {
                Type("Cargando aplicaciones…", 14, mist, modifier = Modifier.padding(8.dp))
            }
            if (home && matches.isNotEmpty()) item(key = "apps-title") {
                ResultHeading("Aplicaciones", matches.size)
            }
            if (catalog != null) items(matches, key = { "app-" + it.packageName }) { app ->
                AppRow(app, vm, s, catalog, showInitial, compact)
            }
            if (home && q.isEmpty() && !startup) item(key = "android") {
                Chip("Elegir pantalla de inicio de Android", modifier = Modifier.fillMaxWidth(), click = exit)
            }
            if (picks.isNotEmpty()) item(key = "cmd-title") { ResultHeading("Comandos", picks.size) }
            items(picks,key={"cmd-"+it.command}) {e->
                Row(Modifier.fillMaxWidth().pane(RoundedCornerShape(20.dp))
                    .studioFocus().hand().clickable(role=Role.Button){vm.onPalettePick(e)}.heightIn(min=54.dp).padding(14.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Type(descriptions.getValue(e.command),15,snow,modifier=Modifier.weight(1f))
                    Type(e.command,14,mint,mono=true)
                }
            }
            if (!hidden && q.isNotEmpty() && !startup && !monitor && desktop == null && categories.isEmpty() &&
                picks.isEmpty() && matches.isEmpty() && catalog != null) {
                item(key = "empty") {
                    Glass {
                        Type("Sin coincidencias", 16, snow, FontWeight.SemiBold,
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Type(if (appsPage) "Prueba con parte del nombre de la app o de su paquete."
                            else "Prueba con una palabra del ajuste, una app o un comando.", 14, mist)
                    }
                }
            }
        }
    }
}

/**
 * The destination replaces the old page immediately. Only its display layer moves,
 * so there is never a second search field, photo picker or Linux status collector.
 * Opening the whole sheet is animated separately by the host.
 */
@Composable
private fun Modifier.pageMotion(target: Any, forward: Boolean, animate: Boolean): Modifier {
    var running by remember(target) { mutableStateOf(animate) }
    if (!running) return this
    val progress = remember(target) { Animatable(0f) }
    LaunchedEffect(progress, animate) {
        if (animate) progress.animateTo(1f, tween(200, easing = GlassEasing))
        running = false
    }
    if (!animate) return this
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val direction = if (forward == leftToRight) 1f else -1f
    return graphicsLayer {
        val remaining = 1f - progress.value
        translationX = direction * remaining * 22.dp.toPx()
        alpha = 1f - remaining * .5f
    }
}

@Composable
internal fun StudioScreen(vm: TerminalViewModel, settings: TerminalSettings, studio: Studio,
                          theme: TerminalTheme, image: ImageBitmap?, screen: Screen, insets: PaddingValues = PaddingValues(),
                          start: StudioSection? = null, exit: () -> Unit) {
    var page by remember {
        mutableStateOf(when {
            start != null -> start.page
            vm.requestApps -> StudioPage.Apps
            screen == Screen.LinuxStatus || screen == Screen.Distros -> StudioPage.Linux
            else -> StudioPage.Home
        })
    }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val direction = LocalLayoutDirection.current
    val tint = studio.accentColor
    val sdkBlur = android.os.Build.VERSION.SDK_INT >= 31
    val opaque = studio.glassLevel == 0 || !sdkBlur
    val animations = LocalAnimationsEnabled.current
    val homeIndex = remember { IndexState() }
    val rootFocus = remember { FocusRequester() }
    var section by remember { mutableStateOf(start) }
    // The last tab of each page stays selected until the settings close.
    val tabs = remember { mutableStateMapOf<StudioPage, StudioTab>().apply { StudioTab.of(start)?.let { put(it.page, it) } } }
    val index = if (page == StudioPage.Apps) remember { IndexState(section) } else homeIndex
    val scrolls = remember { HashMap<StudioTab, ScrollState>() }
    var transitioned by remember { mutableStateOf(false) }
    fun go(dest: StudioPage, to: StudioSection? = null) {
        if (dest == page) return
        focus.clearFocus()
        keyboard?.hide()
        transitioned = animations
        section = to
        StudioTab.of(to)?.let { tabs[dest] = it }
        page = dest
    }
    fun close() {
        focus.clearFocus()
        keyboard?.hide()
        vm.closePanels()
    }
    LaunchedEffect(Unit) { vm.requestApps = false }
    LauncherBackHandler(enabled = page != StudioPage.Home) { go(StudioPage.Home) }
    val options = StudioTab.on(page)
    val tab = tabs[page] ?: options.firstOrNull()
    val scroll = tab?.let { scrolls.getOrPut(it) { ScrollState(0) } }
    val position: () -> Int = { scroll?.value ?: index.list.firstVisibleItemScrollOffset }
    val tone = if (opaque) GlassTone.Dense else studio.glassTone
    CompositionLocalProvider(LocalTint provides tint, LocalGlassTone provides tone) {
        Box(Modifier.fillMaxSize().background(night.copy(alpha = if (opaque) 1f else tone.veil))) {
            Ambience(tint, theme.palette[4], position)
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = insets.calculateStartPadding(direction),
                end = insets.calculateEndPadding(direction), bottom = insets.calculateBottomPadding())) {
                // TerminalApp already reserves the IME inset. On a landscape phone there
                // can be less than 150 dp left for the search field and the results.
                LaunchedEffect(page) {
                    focus.clearFocus(force = true)
                    rootFocus.requestFocus()
                    keyboard?.hide()
                }
                val hasSearch = page.hasSearch
                val scale = LocalDensity.current.fontScale
                val height = maxHeight - insets.calculateTopPadding()
                val compact = hasSearch && StudioLayout.compactSearch(maxWidth.value, height.value, scale)
                val inset = if (maxWidth < 356.dp) 10.dp else 16.dp
                val width = (maxWidth - inset * 2).value
                val wide = page == StudioPage.Home && BuildConfig.FLAVOR == "full" &&
                    scale <= 1.3f && maxWidth >= (720 * scale.coerceAtLeast(1f)).dp
                val chrome = Chrome(!opaque, inset, insets.calculateTopPadding(), if (wide) 960.dp else 640.dp, animations, ::close)
                val showVersion = page == StudioPage.Home && height >= 580.dp && maxWidth >= 320.dp && scale <= 1.25f
                val lines = if (height < 350.dp) 1 else 2
                val title: @Composable () -> Unit = {
                    TitleRow(page, StudioLayout.iconDone(width, scale, page != StudioPage.Home), showVersion, lines,
                        back = { go(StudioPage.Home) }, done = ::close)
                }
                Box(Modifier.fillMaxSize().semantics { paneTitle = page.title }
                    .pageMotion(page, page != StudioPage.Home, transitioned && animations)
                    .onPreviewKeyEvent { event ->
                        if (hasSearch && event.isCtrlPressed && event.key == Key.F) {
                            if (event.type == KeyEventType.KeyDown) index.requester.requestFocus()
                            return@onPreviewKeyEvent true
                        }
                        if (event.key != Key.Escape) return@onPreviewKeyEvent false
                        if (event.type == KeyEventType.KeyUp) {
                            if (hasSearch && index.query.isNotEmpty()) index.edit("")
                            else if (page != StudioPage.Home) go(StudioPage.Home)
                            else close()
                        }
                        true
                    }.focusRequester(rootFocus).focusable()) {
                    key(page) {
                        if (tab == null || scroll == null)
                            Index(vm, settings, studio, page, compact, chrome, index, wide, width, title, ::go, exit)
                        else GlassFrame(chrome.frosted, { scroll.value }, bar = { chrome.Bar {
                            title()
                            TabPills(options, tab) { next ->
                                focus.clearFocus()
                                section = null
                                tabs[page] = next
                            }
                        } }) { top ->
                            Page(vm, settings, studio, theme, image, tab, section, scroll, top, chrome, options)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Page(
    vm: TerminalViewModel, s: TerminalSettings, studio: Studio, theme: TerminalTheme, image: ImageBitmap?,
    tab: StudioTab, section: StudioSection?, scroll: ScrollState, top: Dp, chrome: Chrome, options: List<StudioTab>
) {
    val focus = LocalFocusManager.current
    val jump = remember(tab, section) { section?.takeIf { it in tab.sections && tab.sections.size > 1 }?.let { StudioJump(it, scroll) } }
    // Turning to another tab slides toward its side. The first one appears with the page itself.
    val visited = remember { arrayOf(tab, tab) }
    if (visited[1] != tab) { visited[0] = visited[1]; visited[1] = tab }
    val forward = options.indexOf(tab) >= options.indexOf(visited[0])
    CompositionLocalProvider(LocalStudioJump provides jump) {
        key(tab) {
            // The bar keeps the scroll container full height, so the page can slide under it.
            Column(chrome.column.verticalScroll(scroll).pageMotion(tab, forward, chrome.animate && visited[0] != tab)) {
                Spacer(Modifier.height(top + 8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (tab.page) {
                        StudioPage.Mobile -> MobilePage(vm, s, studio, theme, image, tab)
                        StudioPage.Look -> LookPage(vm, s, studio, tab)
                        StudioPage.Type -> TerminalPage(vm, s, studio, theme, image, tab) { next ->
                            vm.updateSettings { it.copy(themeId = next.id) }
                            focus.clearFocus()
                        }
                        StudioPage.Linux -> LinuxOptions(vm, tab)
                        StudioPage.Profiles -> ProfilesPage(vm, s, studio, tab)
                        else -> Unit
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
