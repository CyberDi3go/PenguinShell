// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import org.nivoshell.penguinshell.core.AppMatcher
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

/** Never turn a package, label, notification or gesture into terminal input. */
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

    val favorites = remember(index, settings.favorites) {
        index.favorites(settings.favorites).take(FavoriteValidator.MAX_COUNT)
    }
    val economy = powerSaver()
    val animate = motion && !(economy && settings.mobilePauseOnSaver)
    val selected = selection?.takeIf { it in index }
    val live = active && resumed && selected == null && !removing && !quick
    // The drawer, menu and search observe only the icons they actually display.
    val catalog = rememberMobileIcons(index, revision, iconCache, active && resumed,
        favorites, settings.mobileMinimalIcons,
        tint = if (settings.mobileTintIcons) studio.accentColor.toArgb() else null, pack = settings.mobileIconPack)
    val accent = studio.accentColor
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val marks = remember(context, density, accent) { mobileMarks(context.resources, accent.toArgb()) }
    var searching by remember(drawer) { mutableStateOf(false) }
    var query by remember(searching) { mutableStateOf("") }
    val shown = remember(drawer, index, favorites, query) {
        if (drawer) index.matching(AppMatcher.norm(query.trim())) else favorites
    }
    // Stable identifiers keep the existing physics bodies when a reading changes.
    // The drawer gets only apps. Its separate Flow leaves Home positions intact.
    val balls = rememberWidgetBalls(
        accent, live && !drawer, economy, settings.mobileIconSize, monitor
    )
    val showSearch = settings.mobileSearchButton
    val showDrawer = settings.mobileDrawerButton
    val content = remember(shown, catalog, marks, index, drawer, searching, showSearch, showDrawer, balls) {
        MobileContent(shown, catalog, marks, index, drawer, searching, showSearch, showDrawer, balls)
    }
    fun back() {
        if (searching) searching = false else drawer = false
    }
    LauncherBackHandler(enabled = active && drawer && selected == null) { back() }
    fun go(place: String) {
        when (place) {
            "terminal" -> vm.openTerminal()
            "debian" -> vm.openDesktop()
            "wrench" -> vm.screen = Screen.Settings
            "drawer" -> drawer = true
        }
    }
    val tap by rememberUpdatedState<(String) -> Unit> { id ->
        if (live) when (id) {
            "terminal", "debian", "wrench", "drawer" -> go(id)
            "back" -> drawer = false
            "find" -> if (drawer) searching = true else quick = true
            "notifications" -> showNotifications(context)
            else -> if (id.startsWith(FloatingHome.WIDGET_PREFIX)) {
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
            HomeAction.Profile -> scope.launch {
                val name = LauncherSetup(context, vm, studio).next()
                Toast.makeText(context, if (name != null) "Perfil $name" else "Guarda un perfil en Ajustes para usar este gesto.",
                    Toast.LENGTH_SHORT).show()
            }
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
            BackgroundSwipe.FILTER_DRAWER -> searching = true
            BackgroundSwipe.BACK -> back()
        }
    }
    val currentApps by rememberUpdatedState(index)
    val hold by rememberUpdatedState<(String) -> Unit> { id ->
        if (live) {
            val label = mobileDestinations[id] ?: balls.firstOrNull { it.id == id }?.label
            if (label != null) Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            else selection = shown.firstOrNull { it.packageName == id }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // The small search sheet owns its keyboard. Keep the scene behind it
        // at full size so opening and dismissing search never scrambles pins.
        // An edge swipe may briefly reveal the system overlays. A transient bar
        // must not resize the physics world or give the resting pile an impulse.
        val reachesTop = MobileViewport.reachesTop(settings.mobileStatusBar, searching)
        val safe = WindowInsets.displayCutout.union(WindowInsets.waterfall)
        val mobileInsets = MobileViewport.layout(
            if (drawer) safe.union(WindowInsets.ime) else safe, WindowInsets.captionBar,
            WindowInsets.statusBars, WindowInsets.navigationBars, settings.mobileStatusBar,
            settings.hideNavBar, reachesTop
        )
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
        Box(Modifier.fillMaxSize().frost(if ((selected == null && !quick) || economy) 0 else studio.glassLevel)) {
            backdrop(live && !drawer && animate && !economy)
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
                                    if (drawer) searching = true else quick = true
                                }
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                if (searching) MobileDrawerSearch(
                    query, shown.size, accent, animated = animate, onQuery = { query = it },
                    onSubmit = { if (query.isNotBlank()) shown.singleOrNull()?.let { tap(it.packageName) } },
                    onClose = { if (query.isNotEmpty()) query = "" else searching = false }
                )
                AndroidView(
                    factory = { host ->
                        var opened: FloatingHome? = null
                        FloatingHome(host, object : FloatingHome.Listener {
                            override fun onTap(id: String) {
                                opened?.let { if (id !in mobileDestinations) LaunchOrigin.set(id, it, it.iconBounds(id)) }
                                tap(id)
                            }
                            override fun onBackgroundSwipe(action: BackgroundSwipe) = swipe(action)
                            override fun onHold(id: String, xPx: Float, yPx: Float) = hold(id)
                        }).apply {
                            opened = this
                            addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyEdge(this) }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f).semantics {
                        paneTitle = when {
                            drawer -> "Todas las aplicaciones"
                            balls.isNotEmpty() -> "Favoritas y widgets"
                            else -> "Favoritas"
                        }
                    },
                    update = { view ->
                        view.configure(settings.mobileIconSize, settings.mobileGravity, animate,
                            economy && settings.mobileReduceFps, accent.toArgb(), settings.mobileShakeSensitivity)
                        view.setInteraction(settings.mobileIntensity, settings.haptic)
                        val held = HomeGesture.Hold.action(settings)
                        view.setMagnet(held == HomeAction.Magnet)
                        view.setBackgroundHold(held != HomeAction.None && held != HomeAction.Magnet)
                        view.setCollisionFeedback(settings.mobileCollisionHaptics)
                        view.setElasticity(settings.mobileElasticity)
                        view.setFormation(mobileFormation(settings.mobileLayout))
                        view.setTapWave(settings.mobileFieldGestures)
                        view.setLinks(settings.mobileLinks)
                        view.setSmooth(settings.mobileSmooth)
                        view.setMotionLight(settings.mobileMotionLight && !economy)
                        applyEdge(view)
                        content.bind(view)
                        view.setPaused(!live)
                        view.importantForAccessibility = if (live) View.IMPORTANT_FOR_ACCESSIBILITY_YES
                            else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        view.isFocusable = live
                        if (live && !searching && !view.isInTouchMode && !view.hasFocus()) view.requestFocus()
                    }
                )
            }
        }
        AnimatedVisibility(
            visible = quick,
            enter = if (animate) fadeIn(tween(145)) + scaleIn(spring(.87f, 530f), initialScale = .96f) +
                slideInVertically(spring(.88f, 510f)) { -it / 22 }
                else EnterTransition.None,
            exit = if (animate) fadeOut(tween(120)) + scaleOut(tween(155), targetScale = .975f) +
                slideOutVertically(tween(155)) { -it / 32 }
                else ExitTransition.None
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
            androidx.compose.runtime.CompositionLocalProvider(LocalAnimationsEnabled provides animate) {
                MobileAppMenu(selected, catalog[selected], favorite, accent,
                    onFavorite = {
                        selection = null
                        if (index.toggleMobile(selected, settings.favorites) == settings.favorites) {
                            val message = if (settings.favorites.size >= FavoriteValidator.MAX_COUNT)
                                "Ya tienes ${FavoriteValidator.MAX_COUNT} favoritas. Quita una para añadir otra."
                            else "La app no tiene un identificador de favorita compatible."
                            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                        } else {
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
                    onDismiss = { selection = null }
                )
            }
        }
    }
}
