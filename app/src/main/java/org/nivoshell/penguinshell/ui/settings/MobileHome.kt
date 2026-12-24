// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.nivoshell.penguinshell.ui.mobile.Links
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import android.annotation.SuppressLint
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import kotlin.math.roundToInt
import org.nivoshell.penguinshell.core.HomeGroups
import org.nivoshell.penguinshell.core.HomeOrder
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedContent
import android.graphics.Rect
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import org.nivoshell.penguinshell.core.AppMatcher
import org.nivoshell.penguinshell.core.AppPrefs
import org.nivoshell.penguinshell.core.HomeAction
import org.nivoshell.penguinshell.core.HomeGesture
import org.nivoshell.penguinshell.ui.terminal.powerSaver
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.view.View
import android.widget.Toast
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nivoshell.penguinshell.core.AppMatcher.App
import org.nivoshell.penguinshell.data.LocalStore
import org.nivoshell.penguinshell.system.LaunchOrigin
import org.nivoshell.penguinshell.system.Torch
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.Screen
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.mobile.BackgroundSwipe
import org.nivoshell.penguinshell.ui.mobile.FloatingHome

// Android exposes EXPAND_STATUS_BAR but not a public expansion method for
// third-party launchers. Some devices hide the method or reject the request.
internal fun requestNotificationShade(service: () -> Any?): Boolean {
    return try {
        val bar = service() ?: return false
        bar.javaClass.getMethod("expandNotificationsPanel").invoke(bar)
        true
    } catch (_: ReflectiveOperationException) {
        false
    } catch (_: RuntimeException) {
        false
    }
}

@SuppressLint("WrongConstant")
private fun showNotifications(context: Context) {
    if (!requestNotificationShade { context.getSystemService("statusbar") }) {
        Toast.makeText(context, "Desliza desde el borde superior para ver las notificaciones.",
            Toast.LENGTH_SHORT).show()
    }
}

/** A point of a view as the origin of what grows over the whole window. */
private fun originOf(view: View, window: View, x: Float, y: Float): TransformOrigin {
    val pos = IntArray(2)
    view.getLocationInWindow(pos)
    return TransformOrigin(((pos[0] + x) / window.width.coerceAtLeast(1)).coerceIn(0f, 1f),
        ((pos[1] + y) / window.height.coerceAtLeast(1)).coerceIn(0f, 1f))
}

/** Never turn a package, label, notification or gesture into terminal input. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MobileHome(
    vm: TerminalViewModel, studio: Studio, active: Boolean,
    monitor: StateFlow<PerformanceReader.Sample?>?, backdrop: @Composable (Boolean) -> Unit
) {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current.lifecycle
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val motion = LocalAnimationsEnabled.current
    var resumed by remember(owner) { mutableStateOf(owner.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    val iconCache = remember(context) { MobileCatalog<Drawable>() }
    var revision by remember { mutableIntStateOf(0) }
    var index by remember { mutableStateOf(VisibleAppIndex(emptyList())) }
    var drawer by remember(active, vm.mobileHomeTick) { mutableStateOf(false) }
    var quick by remember(active, resumed, vm.mobileHomeTick) { mutableStateOf(false) }
    var selection by remember(active, resumed, vm.mobileHomeTick, revision) { mutableStateOf<App?>(null) }

    var group by remember(active, resumed, vm.mobileHomeTick) { mutableStateOf<String?>(null) }
    var grouping by remember(active, resumed, vm.mobileHomeTick) { mutableStateOf<App?>(null) }
    var tags by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    // The drawer with names is a sheet over Home. The one with balls is another page of the same view.
    val listing = drawer && settings.mobileDrawerStyle == "names"
    val floating = drawer && !listing

    val activity = LocalActivity.current
    var removing by remember { mutableStateOf(false) }
    // Restore the exact previous request when the desktop or terminal replaces Móvil.
    DisposableEffect(activity, settings.mobileAutoRotate) {
        val previous = activity?.requestedOrientation
        val lock = !settings.mobileAutoRotate && activity != null
        if (lock) activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            if (lock && previous != null && activity.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) {
                activity.requestedOrientation = previous
            }
        }
    }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.addObserver(observer)
        onDispose { owner.removeObserver(observer) }
    }
    DisposableEffect(context) {
        // Refresh icons on actual package/profile changes, not on every Home press.
        val manager = context.getSystemService(LauncherApps::class.java)
        fun invalidate(changed: Collection<String>?) {
            // Updating or removing the icon pack changes the icons of every app.
            iconCache.invalidate(changed?.takeUnless { vm.settings.value.mobileIconPack in it })
            revision++
        }
        val listener = object : LauncherApps.Callback() {
            override fun onPackageAdded(name: String?, user: UserHandle?) = invalidate(listOfNotNull(name))
            override fun onPackageRemoved(name: String?, user: UserHandle?) = invalidate(listOfNotNull(name))
            override fun onPackageChanged(name: String?, user: UserHandle?) = invalidate(listOfNotNull(name))
            override fun onPackagesAvailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                invalidate(names?.asList())
            override fun onPackagesUnavailable(names: Array<out String>?, user: UserHandle?, replacing: Boolean) =
                invalidate(names?.asList())
        }
        runCatching { manager?.registerCallback(listener, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { manager?.unregisterCallback(listener) } }
    }
    LaunchedEffect(active, resumed, revision, settings.appSort) {
        if (active && resumed) {
            vm.onResume()
            val previous = index
            val apps = vm.visibleApps()
            // The terminal can also change the groups.
            tags = withContext(Dispatchers.IO) { runCatching { LocalStore.get(context).tags() }.getOrDefault(emptyMap()) }
            if (previous.apps != apps) {
                // Parsing names and preparing predictions must not stall the first swipe.
                val fresh = withContext(Dispatchers.Default) {
                    VisibleAppIndex(apps).also { it.suggestions }
                }
                // A concurrent hide already installed a more recent, filtered index.
                if (index === previous) index = fresh
            }
        }
    }

    val members = remember(index, tags) {
        tags.mapValues { (_, keys) -> keys.mapNotNull(index::favorite).distinct() }.filterValues { it.isNotEmpty() }
    }
    // A group that loses its last app closes by itself.
    val openGroup = group?.takeIf { it in members }
    val favorites = remember(index, settings.favorites) {
        index.favorites(settings.favorites).take(FavoriteValidator.MAX_COUNT)
    }
    val economy = powerSaver()
    val animate = motion && !(economy && settings.mobilePauseOnSaver)
    val selected = selection?.takeIf { it in index }
    val live = active && resumed && selected == null && !removing && !quick && !listing &&
        openGroup == null && grouping == null
    // The drawer, menu and search observe only the icons they actually display.
    val catalog = rememberMobileIcons(index, revision, iconCache, active && resumed,
        favorites, settings.mobileMinimalIcons,
        tint = if (settings.mobileTintIcons) studio.accentColor.toArgb() else null, pack = settings.mobileIconPack)
    val accent = studio.accentColor
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val marks = remember(context, density, accent) { mobileMarks(context.resources, accent.toArgb()) }
    // The bar of the drawer has the keyboard. A gesture or a key can also ask for it.
    var typing by remember(drawer) { mutableStateOf(false) }
    var ask by remember(drawer) { mutableIntStateOf(0) }
    // Home comes down to the thumb until the same gesture, another app or the Home button.
    var reach by remember(active, resumed, vm.mobileHomeTick) { mutableStateOf(false) }
    var undo by remember(active, vm.mobileHomeTick) { mutableStateOf<Undo?>(null) }
    // The drawer moves with the finger, and the wallpaper loses its focus at the same pace.
    val open = remember { mutableFloatStateOf(if (floating) 1f else 0f) }
    var query by remember(drawer) { mutableStateOf("") }
    val searching = floating && (typing || query.isNotEmpty())
    val editor = LocalFocusManager.current
    val shown = remember(floating, index, favorites, query) {
        if (floating) AppMatcher.norm(query).let { AppLetters.found(index.matching(it), it) } else favorites
    }
    // Counted on this phone only, by the launcher itself. Hidden apps never show up here.
    val handy by produceState(emptyList<App>(), drawer, index, favorites, settings.mobileFrequent) {
        value = if (!drawer || !settings.mobileFrequent) value else {
            val home = favorites.mapTo(HashSet()) { it.packageName }
            withContext(Dispatchers.IO) {
                runCatching { AppPrefs.handy(LocalStore.get(context).usage(), System.currentTimeMillis(), 5) { key ->
                    key !in home && index.favorite(key)?.packageName == key
                } }.getOrDefault(emptyList())
            }.mapNotNull(index::favorite)
        }
        if (!settings.mobileFrequent) value = emptyList()
    }
    // Stable identifiers keep the existing physics bodies when a reading changes.
    // The drawer gets only apps. Its separate Flow leaves Home positions intact.
    val pinned = remember(settings.mobileGroups) { HomeGroups.names(settings.mobileGroups) }
    val groupBalls = rememberGroupBalls(pinned, members, catalog::get, accent,
        widgetPixels(settings.mobileIconSize, density), context.resources) { group = it }
    val balls = groupBalls + rememberWidgetBalls(
        accent, live && !drawer, economy, settings.mobileIconSize, monitor
    )
    val showSearch = settings.mobileSearchButton
    val showDrawer = settings.mobileDrawerButton
    val content = remember(shown, catalog, marks, index, floating, showSearch, showDrawer, balls, settings.mobileOrder) {
        MobileContent(shown, catalog, marks, index, floating, showSearch, showDrawer, balls, settings.mobileOrder)
    }
    // The letter rail asks the drawer to travel to an app, with a number for each request.
    var target by remember { mutableStateOf(0 to "") }
    var front by remember { mutableStateOf<String?>(null) }
    fun back() {
        if (query.isNotEmpty() || typing) {
            query = ""
            editor.clearFocus()
        } else drawer = false
    }
    LauncherBackHandler(enabled = active && floating && selected == null) { back() }
    fun changeGroups(change: (LocalStore) -> String?) {
        scope.launch {
            val error = withContext(Dispatchers.IO) {
                runCatching {
                    val store = LocalStore.get(context)
                    change(store).also { tags = store.tags() }
                }.getOrElse { "No se pudo guardar el grupo." }
            }
            if (error != null) Toast.makeText(context, error.removePrefix("tag: "), Toast.LENGTH_LONG).show()
        }
    }
    fun pinGroup(name: String) {
        if (name !in pinned && pinned.size >= HomeGroups.MAX) Toast.makeText(context,
            "El inicio ya tiene ${HomeGroups.MAX} grupos. Este se queda en el cajón con nombres.", Toast.LENGTH_LONG).show()
        else vm.updateSettings { it.copy(mobileGroups = HomeGroups.add(it.mobileGroups, name)) }
    }
    val window = LocalView.current
    // The menu of an app grows out of its ball.
    var heldAt by remember { mutableStateOf(TransformOrigin.Center) }
    fun launch(app: App, icon: Rect) {
        if (app !in index) return
        if (!icon.isEmpty) {
            val pos = IntArray(2)
            window.getLocationInWindow(pos)
            LaunchOrigin.set(app.packageName, window, Rect(icon).apply { offset(-pos[0], -pos[1]) })
        }
        vm.launchVisibleApp(app)
    }
    fun go(place: String) {
        when (place) {
            "terminal" -> vm.openTerminal()
            "debian" -> vm.openDesktop()
            "wrench" -> vm.screen = Screen.Settings
            "drawer" -> drawer = true
            "torch" -> scope.launch {
                val lit = Torch.toggle(context)
                if (lit != true) Toast.makeText(context, if (lit == false) "Linterna apagada"
                    else "La linterna no está disponible ahora mismo.", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val tap by rememberUpdatedState<(String) -> Unit> { id ->
        if (live) when (id) {
            "terminal", "debian", "wrench", "drawer" -> go(id)
            "back" -> drawer = false
            "find" -> if (drawer) ask++ else quick = true
            "notifications" -> showNotifications(context)
            else -> if (id.startsWith("@")) {
                if (!drawer) balls.firstOrNull { it.id == id }?.onTap?.invoke()
            } else {
                shown.firstOrNull { it.packageName == id }?.let { vm.launchVisibleApp(it) }
            }
        }
    }
    fun perform(action: HomeAction) {
        when (action) {
            HomeAction.Drawer -> drawer = true
            HomeAction.Search -> quick = true
            HomeAction.Notifications -> showNotifications(context)
            HomeAction.Terminal -> vm.openTerminal()
            HomeAction.Desktop -> vm.openDesktop()
            HomeAction.Settings -> vm.screen = Screen.Settings
            HomeAction.Monitor -> studio.showPerformanceMonitor(!studio.performanceMonitor)
            HomeAction.Torch -> go("torch")
            HomeAction.Profile -> scope.launch {
                val name = LauncherSetup(context, vm, studio).next()
                Toast.makeText(context, if (name != null) "Perfil $name" else "Guarda un perfil en Ajustes para usar este gesto.",
                    Toast.LENGTH_SHORT).show()
            }
            HomeAction.Reach -> reach = !reach
            // The view plays the magnet by itself while the finger is down.
            HomeAction.Magnet, HomeAction.None -> Unit
        }
    }
    val swipe by rememberUpdatedState<(BackgroundSwipe) -> Unit> { action ->
        if (live) when (action) {
            BackgroundSwipe.UP -> perform(HomeGesture.Up.action(settings))
            BackgroundSwipe.DOWN -> perform(HomeGesture.Down.action(settings))
            BackgroundSwipe.LEFT -> perform(HomeGesture.Left.action(settings))
            BackgroundSwipe.RIGHT -> perform(HomeGesture.Right.action(settings))
            BackgroundSwipe.DOUBLE_TAP -> perform(HomeGesture.DoubleTap.action(settings))
            BackgroundSwipe.HOLD -> perform(HomeGesture.Hold.action(settings))
            BackgroundSwipe.FILTER_DRAWER -> ask++
            BackgroundSwipe.BACK -> back()
            // The finger changed its mind on the way.
            BackgroundSwipe.RETURN -> drawer = !drawer
        }
    }
    val currentApps by rememberUpdatedState(index)
    val hold by rememberUpdatedState<(String) -> Unit> { id ->
        if (live && id.startsWith(FloatingHome.GROUP_PREFIX)) group = id.removePrefix(FloatingHome.GROUP_PREFIX)
        else if (live) {
            val label = mobileDestinations[id] ?: balls.firstOrNull { it.id == id }?.label
            if (label != null) Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            else selection = shown.firstOrNull { it.packageName == id }
        }
    }

    // Transparent on purpose. The wallpaper of Android may show through.
    Box(Modifier.fillMaxSize()) {
        // The small search sheet owns its keyboard. Keep the scene behind it
        // at full size so opening and dismissing search never scrambles pins.
        // An edge swipe may briefly reveal the system overlays. A transient bar
        // must not resize the physics world or give the resting pile an impulse.
        val reachesTop = MobileViewport.reachesTop(settings.mobileStatusBar, false)
        val safe = WindowInsets.displayCutout.union(WindowInsets.waterfall)
        val caption = WindowInsets.captionBar
        val status = WindowInsets.statusBars
        val navigation = WindowInsets.navigationBars
        fun insets(ime: WindowInsets) = MobileViewport.layout(if (floating) safe.union(ime) else safe,
            caption, status, navigation, settings.mobileStatusBar, settings.hideNavBar, reachesTop)
        // The balls make room as soon as the keyboard sets off, in one go, and it never covers any.
        // Only the bar rides on its edge.
        val imeTarget = WindowInsets.imeAnimationTarget
        val mobileInsets = insets(imeTarget)
        val riding = insets(WindowInsets.ime)
        val metrics = LocalDensity.current
        val keyboardOpen by remember(imeTarget, metrics) { derivedStateOf { imeTarget.getBottom(metrics) > 0 } }
        // Back and the arrow of the keyboard put it away without telling the field. Then one more
        // Back, or a pull on the drawer, has to close the drawer and not an invisible search.
        var keyboardSeen by remember(drawer) { mutableStateOf(false) }
        LaunchedEffect(keyboardOpen, drawer) {
            if (keyboardOpen) keyboardSeen = drawer
            else if (keyboardSeen) {
                keyboardSeen = false
                editor.clearFocus()
            }
        }
        val topInset = WindowInsets.displayCutout.getTop(LocalDensity.current)
        val applyEdge by rememberUpdatedState<(FloatingHome) -> Unit> { view ->
            // A punch hole is a local obstacle, not a strip across the phone.
            // Re-evaluate the origin after a rotation or a split-screen resize.
            val cutout = if (reachesTop && topInset > 0) view.rootWindowInsets?.displayCutout else null
            val obstacles = if (cutout == null) null else {
                val pos = IntArray(2)
                view.getLocationInWindow(pos)
                MobileViewport.cameras(cutout.boundingRects.map { IntRect(it.left,it.top,it.right,it.bottom) },
                    topInset, IntOffset(pos[0], pos[1]), IntSize(view.width, view.height))
            }
            view.setTopEdge(reachesTop, obstacles)
        }
        val covered = selected != null || quick || listing || openGroup != null || grouping != null
        val glass = if (economy) 0 else studio.glassLevel
        val behind = GlassMotion.focus(covered)
        // The settings are drawn over Home by the host, which blurs it. The wallpaper needs the haze then too.
        val far = GlassMotion.focus(covered || !active)
        val haze = studio.glassLevel > 0 && studio.androidWallpaper
        val hazy = remember(far, haze) { derivedStateOf { if (haze) maxOf(far.value, open.floatValue) else 0f } }
        // Each sheet that goes away moves the air behind it.
        var closed by remember { mutableIntStateOf(0) }
        var before by remember { mutableStateOf(covered) }
        LaunchedEffect(covered) {
            if (before && !covered) closed++
            before = covered
        }
        val realBlur = studio.androidWallpaper && windowBlurAvailable()
        if (realBlur) WindowBlur(covered || floating || !active, studio.glassLevel)
        Box(Modifier.fillMaxSize().depth(glass, behind)) {
            Box(Modifier.fillMaxSize().depth(glass, open, zoom = .06f)) {
                backdrop(settings.mobileLively && live && !drawer && animate && !economy)
            }
            if (studio.androidWallpaper) WallpaperHaze(hazy, realBlur)
            Spacer(Modifier.fillMaxSize().drawBehind { if (open.floatValue > 0f) drawRect(GlassInk.night, alpha = .34f * open.floatValue.coerceIn(0f, 1f)) })
            if (!floating && index.apps.isNotEmpty() && favorites.isEmpty() && balls.isEmpty()) FirstSteps(
                if (HomeGesture.Up.action(settings) == HomeAction.Drawer) "Desliza hacia arriba para ver tus apps" else null,
                Modifier.align(androidx.compose.ui.Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 28.dp)
            )
            Column(
                Modifier.fillMaxSize().windowInsetsPadding(mobileInsets)
                    .onPreviewKeyEvent { key ->
                        val event = key.nativeKeyEvent
                        when {
                            !live -> false
                            drawer && event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE -> {
                                if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) back()
                                true
                            }
                            !drawer && event.isCtrlPressed && event.keyCode == android.view.KeyEvent.KEYCODE_D -> {
                                if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) tap("drawer")
                                true
                            }
                            event.isCtrlPressed && event.keyCode == android.view.KeyEvent.KEYCODE_F -> {
                                if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) {
                                    if (drawer) ask++ else quick = true
                                }
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                val letters = remember(shown, floating) { if (floating) AppLetters(shown) else null }
                val strip = letters != null && query.isBlank() && settings.mobileLetterRail && letters.all.size >= 4
                var lit by remember(letters) { mutableStateOf<Char?>(null) }
                var following by remember { mutableStateOf(false) }
                // The answer stays long enough to lift the finger and touch the app.
                LaunchedEffect(lit, following) {
                    if (lit != null && !following) {
                        delay(2_600)
                        lit = null
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) { AndroidView(
                    factory = { host ->
                        var opened: FloatingHome? = null
                        FloatingHome(host, object : FloatingHome.Listener {
                            override fun onTap(id: String) {
                                opened?.let {
                                    val icon = it.iconBounds(id)
                                    if (id.startsWith(FloatingHome.GROUP_PREFIX)) heldAt = originOf(it, window, icon.exactCenterX(), icon.exactCenterY())
                                    if (id !in mobileDestinations) LaunchOrigin.set(id, it, icon)
                                }
                                tap(id)
                            }
                            override fun onBackgroundSwipe(action: BackgroundSwipe) = swipe(action)
                            override fun onDrawerAt(id: String) { front = id }
                            override fun onOrder(ids: List<String>) {
                                vm.updateSettings { it.copy(mobileOrder = HomeOrder.merge(it.mobileOrder, ids)) }
                            }
                            override fun onReveal(value: Float) { open.floatValue = value }
                            override fun onHold(id: String, xPx: Float, yPx: Float) {
                                opened?.let { heldAt = originOf(it, window, xPx, yPx) }
                                hold(id)
                            }
                        }).apply {
                            opened = this
                            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyEdge(this) }
                        }
                    },
                    modifier = Modifier.fillMaxSize().semantics {
                        paneTitle = when {
                            floating -> "Todas las aplicaciones"
                            balls.isNotEmpty() -> "Favoritas y widgets"
                            else -> "Favoritas"
                        }
                    },
                    update = { view ->
                        view.setPhysics(settings.mobilePhysics)
                        view.configure(settings.mobileIconSize, settings.mobileGravity, animate,
                            economy && settings.mobileReduceFps, accent.toArgb(), settings.mobileShakeSensitivity)
                        view.setInteraction(settings.mobileIntensity, settings.haptic)
                        val held = HomeGesture.Hold.action(settings)
                        view.setMagnet(held == HomeAction.Magnet)
                        view.setBackgroundHold(held != HomeAction.None && held != HomeAction.Magnet)
                        view.setCollisionFeedback(settings.mobileCollisionHaptics)
                        view.setCalm(!settings.mobileLively)
                        view.setElasticity(settings.mobileElasticity)
                        view.setFormation(mobileFormation(settings.mobileLayout))
                        view.setTapWave(settings.mobileFieldGestures)
                        view.setLinks(settings.mobileLinks, Links.of(settings.mobileLinkStyle))
                        view.setSmooth(settings.mobileSmooth)
                        view.setMotionLight(settings.mobileMotionLight && !economy)
                        applyEdge(view)
                        view.setShadow(settings.mobileShadow)
                        view.setDrawerInset(if (settings.mobileLetterRail) RAIL_WIDTH.value.toInt() else 0)
                        view.setDrawerDense(floating && keyboardOpen)
                        view.setDrawerQuery(query)
                        content.bind(view)
                        view.setPageDrag(HomeGesture.Up.action(settings) == HomeAction.Drawer && settings.mobileDrawerStyle != "names",
                            query.isEmpty() && !typing)
                        view.setReach(reach && !drawer)
                        view.nudge(closed)
                        view.seekDrawer(target.first, target.second)
                        view.setSpotlight(lit?.let { letters?.get(it) })
                        view.setPaused(!live)
                        view.importantForAccessibility = if (live) View.IMPORTANT_FOR_ACCESSIBILITY_YES
                            else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        view.isFocusable = live
                        if (live && !searching && !view.isInTouchMode && !view.hasFocus()) view.requestFocus()
                    }
                )
                    if (strip) LetterRail(letters.all, accent, animate, settings.haptic,
                        Modifier.align(androidx.compose.ui.Alignment.CenterEnd).padding(end = 2.dp, top = 36.dp, bottom = 36.dp),
                        current = shown.firstOrNull { it.packageName == front }?.let(AppLetters::of) ?: letters.all.first()) {
                        following = it != null
                        if (it != null) {
                            lit = it
                            shown.firstOrNull { app -> AppLetters.of(app) == it }?.let { app -> target = target.first + 1 to app.packageName }
                        }
                    }
                }
                if (floating) MobileDrawerBar(query, shown.size, accent, ask, onFocus = { typing = it }, onQuery = { query = it },
                    onSubmit = { if (query.isNotBlank()) shown.firstOrNull()?.let { tap(it.packageName) } },
                    modifier = Modifier.offset { IntOffset(0, mobileInsets.getBottom(this) - riding.getBottom(this)) },
                    onClose = { query = "" }, animated = animate, handy = if (handy.size < 3) null else ({
                        HandyApps(handy, catalog::get, onLaunch = { app, icon -> if (live) launch(app, icon) },
                            onOptions = { app -> if (live) { heldAt = TransformOrigin(.5f, .9f); selection = app } })
                    }))
            }
            UndoPill(undo, accent, animate, Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = if (floating) 76.dp else 12.dp)) { undo = null }
        }
        CompositionLocalProvider(LocalFrost provides (glass > 0 && android.os.Build.VERSION.SDK_INT >= 31),
            LocalGlassTone provides studio.glassTone, LocalTint provides accent) { ElasticEdges {
        AnimatedVisibility(
            visible = listing,
            enter = if (animate) fadeIn(GlassMotion.fade(true)) + slideInVertically(GlassMotion.arrive()) { it / 6 } +
                scaleIn(GlassMotion.arrive(), initialScale = .94f) else EnterTransition.None,
            exit = if (animate) fadeOut(GlassMotion.leave()) + slideOutVertically(GlassMotion.leave()) { it / 9 } else ExitTransition.None
        ) {
            Box(Modifier.depth(glass, GlassMotion.focus(selected != null || grouping != null))) {
                MobileNamedDrawer(index, tags, catalog::get, accent, animate, settings.mobileLetterRail, settings.haptic,
                    onLaunch = { app, icon -> if (active && resumed && selected == null) launch(app, icon) },
                    onOptions = { app -> if (active && resumed && app in currentApps) selection = app },
                    onClose = { drawer = false }, handy = handy)
            }
        }
        // An app that is choosing its groups, the name of an open group, or nothing.
        val sheet: Any? = grouping ?: openGroup
        AnimatedContent(sheet, Modifier.fillMaxSize(), transitionSpec = {
            val change = if (animate) (fadeIn(GlassMotion.fade(true)) + scaleIn(GlassMotion.arrive(), initialScale = .5f, transformOrigin = heldAt)) togetherWith
                (fadeOut(GlassMotion.leave()) + scaleOut(GlassMotion.leave(), targetScale = .7f, transformOrigin = heldAt))
            else EnterTransition.None togetherWith ExitTransition.None
            change using null
        }, label = "Grupo") { page ->
            val name = page as? String
            val app = page as? App
            if (name != null) MobileGroupPanel(name, members[name].orEmpty(), index, catalog::get, accent, animate,
                onLaunch = ::launch,
                onOptions = { if (it in currentApps) { group = null; selection = it } },
                onSave = { title, apps ->
                    val renamed = HomeGroups.slug(title) ?: name
                    if (renamed != name && renamed in tags) Toast.makeText(context, "Ya tienes un grupo con ese nombre.", Toast.LENGTH_SHORT).show()
                    else {
                        group = null
                        // Keep the apps that are away for now, such as those of a paused profile.
                        val away = tags[name].orEmpty().filter { index.favorite(it) == null }
                        changeGroups { store ->
                            if (renamed != name) store.deleteTagGroup(name)
                            store.setTagGroup(renamed, apps.map { it.packageName } + away)
                            null
                        }
                        vm.updateSettings { it.copy(mobileGroups = HomeGroups.names(it.mobileGroups)
                            .joinToString(",") { old -> if (old == name) renamed else old },
                            mobileOrder = if (renamed == name) it.mobileOrder else HomeOrder.rename(it.mobileOrder,
                                FloatingHome.GROUP_PREFIX + name, FloatingHome.GROUP_PREFIX + renamed)) }
                    }
                },
                onUnpin = {
                    group = null
                    val pins = settings.mobileGroups
                    undo = Undo("${HomeGroups.title(name)} ya no está en el inicio") { vm.updateSettings { it.copy(mobileGroups = pins) } }
                    vm.updateSettings { it.copy(mobileGroups = HomeGroups.remove(it.mobileGroups, name)) }
                },
                onDelete = {
                    group = null
                    val pins = settings.mobileGroups
                    val apps = tags[name].orEmpty()
                    undo = Undo("Grupo ${HomeGroups.title(name)} borrado") {
                        changeGroups { it.setTagGroup(name, apps); null }
                        vm.updateSettings { it.copy(mobileGroups = pins) }
                    }
                    changeGroups { it.deleteTagGroup(name); null }
                    vm.updateSettings { it.copy(mobileGroups = HomeGroups.remove(it.mobileGroups, name)) }
                },
                onClose = { group = null })
            else if (app != null) MobileGroupPicker(app, tags, accent, animate,
                onToggle = { target ->
                    val inside = app.packageName in tags[target].orEmpty()
                    changeGroups { store ->
                        if (inside) { store.removeTag(target, app.packageName); null } else store.addTag(target, app.packageName)
                    }
                    if (!inside) pinGroup(target)
                },
                onCreate = { target ->
                    grouping = null
                    drawer = false
                    changeGroups { it.addTag(target, app.packageName) }
                    pinGroup(target)
                },
                onClose = { grouping = null })
        }
        AnimatedVisibility(
            visible = quick,
            enter = if (animate) fadeIn(GlassMotion.fade(true)) + scaleIn(GlassMotion.arrive(), initialScale = .88f) +
                slideInVertically(GlassMotion.arrive()) { -it / 16 } else EnterTransition.None,
            exit = if (animate) fadeOut(GlassMotion.leave()) + scaleOut(GlassMotion.leave(), targetScale = .94f) else ExitTransition.None
        ) {
            MobileQuickSearch(index, favorites, catalog::get, accent, animate,
                onLaunch = { app ->
                    if (quick && active && resumed && app in currentApps) {
                        quick = false
                        vm.launchVisibleApp(app)
                    }
                },
                onOptions = { app ->
                    if (quick && active && resumed && app in currentApps) {
                        quick = false
                        selection = app
                    }
                },
                onPlace = { place ->
                    if (quick && active && resumed) {
                        quick = false
                        val intent = place.intent()
                        if (intent == null) go(place.id)
                        else if (runCatching { context.startActivity(intent) }.isFailure) {
                            Toast.makeText(context, "Este móvil no tiene esa pantalla de ajustes.",
                                Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onClose = { quick = false }
            )
        }
        if (selected != null) {
            val key = selected.packageName
            val favorite = settings.favorites.any { index.favorite(it) == selected }
            val shortcuts by produceState(emptyList<Pair<String, String>>(), key) { value = vm.appShortcuts(key) }
            CompositionLocalProvider(LocalAnimationsEnabled provides animate) {
                MobileAppMenu(selected, catalog[selected], favorite, accent,
                    onFavorite = {
                        selection = null
                        if (index.toggleMobile(selected, settings.favorites) == settings.favorites) {
                            val message = if (settings.favorites.size >= FavoriteValidator.MAX_COUNT)
                                "Ya tienes ${FavoriteValidator.MAX_COUNT} favoritas. Quita una para añadir otra."
                            else "La app no tiene un identificador de favorita compatible."
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        } else {
                            if (favorite) {
                                val pins = settings.favorites
                                undo = Undo("${selected.label} ya no está en el inicio") { vm.updateSettings { it.copy(favorites = pins) } }
                            }
                            vm.updateSettings { it.copy(favorites = index.toggleMobile(selected, it.favorites)) }
                            if (!favorite) drawer = false
                        }
                    },
                    onHide = {
                        // Resolve legacy name pins against the page the user actually saw.
                        // A package callback can rename or remove that row during the IO.
                        val beforeHide = index
                        selection = null
                        scope.launch {
                            val hidden = withContext(Dispatchers.IO) {
                                val store = LocalStore.get(context)
                                store.hide(key) || key in store.hidden()
                            }
                            if (hidden) {
                                val pins = settings.favorites
                                undo = Undo("${selected.label} está oculta") {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { LocalStore.get(context).unhide(key) }
                                        vm.updateSettings { it.copy(favorites = pins) }
                                        revision++
                                    }
                                }
                                index = VisibleAppIndex(index.apps.filterNot { it.packageName == key })
                                // Cancel any in-flight enumeration that predates the hide.
                                revision++
                                vm.updateSettings { current ->
                                    current.copy(favorites = current.favorites.filterNot {
                                        it == key || beforeHide.favorite(it) == selected
                                    })
                                }
                            } else Toast.makeText(context, "No se pudo ocultar la app.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onUninstall = {
                        if (activity != null && !removing && selection == selected) {
                            removing = true
                            selection = null
                            val whenRequested = revision
                            scope.launch {
                                try {
                                    val opened = requestMobileRemoval(activity, owner, key) {
                                        revision == whenRequested && selected in currentApps &&
                                            vm.mobileVisible && vm.screen == Screen.Terminal
                                    }
                                    if (!opened && owner.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                        Toast.makeText(context, "Android no permite desinstalar esta aplicación.",
                                            Toast.LENGTH_SHORT).show()
                                    }
                                    // Only LauncherApps / a fresh enumeration may remove an icon.
                                    // Cancelling Android's dialog leaves the drawer exactly as it was.
                                } finally {
                                    removing = false
                                }
                            }
                        }
                    },
                    onDismiss = { selection = null },
                    shortcuts = shortcuts,
                    onShortcut = { id ->
                        selection = null
                        scope.launch {
                            vm.launchShortcut(key, id)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                        }
                    },
                    origin = heldAt,
                    onGroup = {
                        selection = null
                        grouping = selected
                    }
                )
            }
        }
        } }
    }
}
