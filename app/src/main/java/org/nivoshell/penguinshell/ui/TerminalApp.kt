/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui

import org.nivoshell.penguinshell.ui.settings.LocalFrost
import org.nivoshell.penguinshell.ui.settings.LocalTint
import org.nivoshell.penguinshell.ui.settings.LocalGlassTone
import org.nivoshell.penguinshell.ui.settings.LocalTouchFeel
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import org.nivoshell.penguinshell.ui.overlay.PerformanceReader
import org.nivoshell.penguinshell.R
import org.nivoshell.penguinshell.core.BottomInsetPolicy
import org.nivoshell.penguinshell.core.GestureMap
import org.nivoshell.penguinshell.ui.components.EmergencyFallback
import org.nivoshell.penguinshell.ui.components.panicCorner
import org.nivoshell.penguinshell.ui.components.SystemRequests
import org.nivoshell.penguinshell.ui.components.threeFingerLongPress
import org.nivoshell.penguinshell.ui.manual.ManualScreen
import org.nivoshell.penguinshell.ui.overlay.BonsaiOverlay
import org.nivoshell.penguinshell.ui.overlay.BtopOverlay
import org.nivoshell.penguinshell.ui.overlay.CmatrixOverlay
import org.nivoshell.penguinshell.ui.overlay.SlOverlay
import org.nivoshell.penguinshell.ui.overlay.HtopOverlay
import org.nivoshell.penguinshell.ui.overlay.PipesOverlay
import org.nivoshell.penguinshell.ui.overlay.TtyClockOverlay
import org.nivoshell.penguinshell.ui.safemode.SafeModeScreen
import org.nivoshell.penguinshell.ui.settings.MobileHome
import org.nivoshell.penguinshell.ui.settings.Studio
import org.nivoshell.penguinshell.ui.settings.GlassMotion
import org.nivoshell.penguinshell.ui.settings.ElasticEdges
import org.nivoshell.penguinshell.ui.settings.LocalGlassPull
import org.nivoshell.penguinshell.ui.settings.LocalSheetHold
import org.nivoshell.penguinshell.ui.settings.carried
import org.nivoshell.penguinshell.ui.settings.modeArrival
import org.nivoshell.penguinshell.ui.settings.rememberSheetMotion
import org.nivoshell.penguinshell.ui.settings.depth
import org.nivoshell.penguinshell.ui.settings.themeVeil
import org.nivoshell.penguinshell.ui.settings.StudioScreen
import org.nivoshell.penguinshell.ui.settings.StudioBackground
import org.nivoshell.penguinshell.ui.settings.image
import org.nivoshell.penguinshell.ui.terminal.CrtOverlay
import org.nivoshell.penguinshell.ui.terminal.CrtStyle
import org.nivoshell.penguinshell.ui.terminal.ExtraKeysHeight
import org.nivoshell.penguinshell.ui.terminal.TerminalActions
import org.nivoshell.penguinshell.ui.terminal.TerminalScreen

/**
 * Raíz de la UI 1.1.0. Sin botones fijos. El pánico vive aquí, en la capa de UI, y nunca
 * pasa por el motor: tres dedos quietos 800 ms en cualquier pantalla, o mantener 1,5 s la
 * zona invisible de la esquina superior derecha (debajo del recorte de pantalla). Ambos llaman
 * a EmergencyExit.openHomeChooser con EmergencyFallback de respaldo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TerminalApp(vm: TerminalViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val studio = remember(context) { Studio(context.applicationContext) }
    val theme = studio.resolve(settings.themeId)
    val wallpaper = if (!vm.desktopVisible && !vm.pendingMobileStart && studio.source == 2 &&
        (!vm.mobileVisible || studio.mobileBackground || vm.screen != Screen.Terminal)) studio.image() else null
    val fontSp = vm.zoomFontSp ?: settings.fontSizeSp.coerceIn(TerminalViewModel.MIN_FONT_SP, TerminalViewModel.MAX_FONT_SP)
    val haptics = LocalHapticFeedback.current
 // vibración breve (historial, ejecutar). performHapticFeedback respeta el ajuste del sistema y no pide permisos.
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(vm, hostView) {
        vm.hapticEvents.collect { kind ->
            val pulses = org.nivoshell.penguinshell.core.HapticPolicy.pulses(kind, true, android.os.Build.VERSION.SDK_INT)
            for (p in pulses) {
                if (p.delayMs > 0) kotlinx.coroutines.delay(p.delayMs)
                hostView.performHapticFeedback(p.constant)
            }
        }
    }
    val exitToAndroid = remember(context) { { EmergencyFallback.safeOpen(vm.emergencyExit, context) } }
    val status = vm.engineStatus
    // Widgets consume the panel's readings while it is visible. No process-wide collector.
    val monitor = if (studio.performanceMonitor && status !is EngineStatus.Failed)
        remember { MutableStateFlow<PerformanceReader.Sample?>(null) } else null
    val screen = vm.screen
    val inStudio = screen == Screen.Settings || screen == Screen.Palette ||
        screen == Screen.LinuxStatus || screen == Screen.Distros

    val mobile = vm.mobileVisible
    val preparingMobile = vm.pendingMobileStart && status !is EngineStatus.Failed
    val mobileActive = mobile && screen == Screen.Terminal && vm.canOpenMobile()
    val keyboard = LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(vm, mobile, mobileActive, vm.mobileHomeTick) {
        if (mobileActive) keyboard?.hide()
        if (mobile) {
            // Keep the interrupted-start marker through the first composition.
            androidx.compose.runtime.withFrameNanos { }
            vm.onMobileReady()
        }
    }

 // Launcher: atrás NUNCA sale de la app. Los paneles vuelven a la superficie activa.
    LauncherBackHandler(enabled = true) {
        when {
            vm.search != null -> vm.cancelSearch()
            screen != Screen.Terminal -> vm.closePanels()
        }
    }
    SystemRequests(vm)

 // TAB de la fila extra y del teclado físico.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tabKeys = remember(vm, scope) {
        org.nivoshell.penguinshell.ui.terminal.TabKeyDispatcher(
            launch = { block -> scope.launch { block() } },
            source = { AppDependencies.completionSource },
            linuxOn = { vm.linuxActive },
            fullScreen = { vm.vtScreen != null },
 // §23: sin marca de nonce válida (bash no confirmado libre) TAB va al pty como `\t`.
            foregroundProgram = { vm.linuxPassword || AppDependencies.linuxPromptState?.bashIdle != true },
            sendTab = { vm.onExtraKey(org.nivoshell.penguinshell.ui.terminal.ExtraKey.TAB) },
            legacy = { vm.onExtraKey(org.nivoshell.penguinshell.ui.terminal.ExtraKey.TAB) },
            host = VmTabHost(vm),
        )
    }
    androidx.compose.runtime.DisposableEffect(vm, tabKeys) {
        vm.tabHook = { tabKeys.onTab() }
        onDispose { vm.tabHook = null }
    }
    val actions = remember(vm, exitToAndroid, tabKeys) {
        TerminalActions(
            onInputChange = vm::onEditorChange,
            onSecretSubmit = vm::submitSecret,
            onExtraKey = { key ->
                if (key == org.nivoshell.penguinshell.ui.terminal.ExtraKey.TAB && !vm.ctrlArmed && vm.search == null) tabKeys.onTab()
                else vm.onExtraKey(key)
            },
            onScreenSize = vm::onScreenSize,
            onOpenLinuxStatus = vm::openLinuxStatus,
            onFind = vm::findInOutput,
            onFindStep = vm::findStep,
            onSubmit = { vm.onEnter() },
            onAccept = vm::acceptSuggestion,
            onDeleteWord = vm::deleteWord,
            onClearLine = vm::clearInputLine,
            onHistoryPrev = vm::historyPrev,
            onHistoryNext = vm::historyNext,
            onPalette = { line -> vm.openPalette(line) },
            onCopyLine = vm::copyLine,
            onPaste = vm::pasteIntoLine,
            onJumpEnd = vm::jumpToEnd,
            onClear = vm::clearScreen,
            onHoldClear = vm::holdClear,
            onCancel = vm::cancelRunning,
            onSettings = { vm.screen = Screen.Settings },
            onPanic = exitToAndroid,
            onZoom = vm::onZoom,
            onZoomEnd = vm::onZoomEnd,
            onSearchStart = vm::startSearch,
            onSearchQuery = vm::onSearchQuery,
            onSearchOlder = vm::searchOlder,
            onSearchRun = vm::runSearchMatch,
            onSearchAccept = vm::acceptSearchMatch,
            onSearchCancel = vm::cancelSearch,
            onMoveCursor = vm::moveCursor,
            onToggleCtrl = vm::toggleCtrl,
            onCtrl = vm::ctrlKey,
            onSessionBackspace = vm::sessionBackspace,
            onRawInput = vm::onRawInput,
        )
    }

    // Recuperar el estado de la sesión cuando vuelve a primer plano.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> vm.onForeground(true)
                Lifecycle.Event.ON_STOP -> vm.onForeground(false)
                Lifecycle.Event.ON_RESUME -> vm.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // A scheduled profile waits while you are in a panel or in the desktop. Without turns there is no clock.
    if (studio.profiles.shifts.isNotEmpty() && screen == Screen.Terminal && !vm.desktopVisible && status == EngineStatus.Ready) {
        androidx.compose.runtime.LaunchedEffect(lifecycleOwner, settings, studio.profiles.shifts) {
            val setup = org.nivoshell.penguinshell.ui.settings.LauncherSetup(context, vm, studio)
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    setup.followShift()?.let { name ->
                        android.widget.Toast.makeText(context, "Perfil $name", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    val now = java.time.LocalTime.now()
                    kotlinx.coroutines.delay((3_600 - now.minute * 60 - now.second) * 1_000L + 1_000L)
                }
            }
        }
    }
    val animations = rememberAnimationsEnabled(settings.anim)
    val crt = if (screen == Screen.Terminal && !mobile && !preparingMobile && !vm.desktopVisible && !vm.linuxPassword &&
        vm.linuxSetupUser == null && !vm.installingDesktop && studio.crtEnabled(theme.id)
    ) CrtStyle(studio.crtStrength, studio.crtSpeed) else null
 // 1.3.0: selección de texto con el color de selección del tema (y asas en el del cursor).
    val selectionColors = remember(theme) {
        androidx.compose.foundation.text.selection.TextSelectionColors(handleColor = theme.cursor, backgroundColor = theme.selection.copy(alpha = 0.6f))
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAnimationsEnabled provides animations,
        LocalTouchFeel provides settings.haptic,
        LocalGlassTone provides studio.glassTone,
        LocalTint provides studio.accentColor,
        LocalGlassPull provides remember { androidx.compose.runtime.mutableFloatStateOf(0f) },
        LocalFrost provides (studio.glassLevel > 0 && android.os.Build.VERSION.SDK_INT >= 31),
        androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selectionColors,
    ) {
 // cambio de tema con fundido cruzado. El fondo pasa del color viejo al nuevo y el contenido
 // (ya con los colores nuevos) emerge de él con un velo del fondo animado que se desvanece. Ambos valores
 // se leen solo al dibujar: ni la terminal ni los paneles se recomponen por fotograma.
    val themeAnim = animations
    val themeBg = androidx.compose.animation.animateColorAsState(
        theme.background,
        androidx.compose.animation.core.tween(if (themeAnim) org.nivoshell.penguinshell.core.ThemeFx.FADE_MS else 0, easing = org.nivoshell.penguinshell.core.ThemeFx.EASING),
        label = "themeBg",
    )
    val themeVeil = remember { androidx.compose.animation.core.Animatable(0f) }
    val lastThemeId = remember { arrayOf(theme.id) }
    androidx.compose.runtime.LaunchedEffect(theme.id, themeAnim) {
        val changed = lastThemeId[0] != theme.id
        lastThemeId[0] = theme.id
        if (!themeAnim || !changed) { themeVeil.snapTo(0f); return@LaunchedEffect }
        themeVeil.snapTo(org.nivoshell.penguinshell.core.ThemeFx.VEIL_START)
        themeVeil.animateTo(0f, androidx.compose.animation.core.tween(org.nivoshell.penguinshell.core.ThemeFx.VEIL_MS, easing = org.nivoshell.penguinshell.core.ThemeFx.EASING))
    }
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                val v = themeVeil.value
                if (v > 0f && !mobile && !preparingMobile) drawRect(themeBg.value, alpha = v)
            }
            .threeFingerLongPress(holdMillis = GestureMap.PANIC_THREE_FINGER_MS) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                exitToAndroid()
            }
            .semantics { isTraversalGroup = true },
    ) {
 // el fundido del tema vive en un composable que SOLO pinta el color, para no
 // recomponer el árbol de la terminal en cada fotograma.
        // With the Android wallpaper the window itself is transparent while the touch home is up.
        val throughWindow = (mobile || preparingMobile) && studio.androidWallpaper && status !is EngineStatus.Failed
        org.nivoshell.penguinshell.ui.settings.WallpaperWindow(throughWindow)
        if (!throughWindow) ThemeFadeBackground(color = themeBg, modifier = Modifier.fillMaxSize())
        if (studio.source != 0 && !mobile && !preparingMobile && !vm.desktopVisible && status !is EngineStatus.Failed && (screen == Screen.Terminal || inStudio || screen is Screen.Admin || screen is Screen.Manual)) {
            StudioBackground(studio,theme,wallpaper,if(studio.motion) vm.followTick else 0,themeAnim)
        }
        // DesktopHost owns its keyboard and cutout handling. Keep the surface
        // independent of Android's transient bars and the terminal safe area.
        val desktop = vm.desktopVisible && status !is EngineStatus.Failed
        val imeVisible = WindowInsets.isImeVisible
        // MobileHome and DesktopHost draw to the edges and handle insets themselves.
        // Overlays opened from MobileHome still need the same safe area as the terminal.
        val safe = WindowInsets.displayCutout.union(WindowInsets.navigationBars)
        val rootInsets = if (BottomInsetPolicy.reserveIme(imeVisible)) safe.union(WindowInsets.ime) else safe
        val contentModifier = if (desktop || mobile || preparingMobile) Modifier else Modifier.windowInsetsPadding(rootInsets)
        val panelModifier = if (mobile) Modifier.windowInsetsPadding(rootInsets.union(WindowInsets.statusBars)) else Modifier
        Box(
            Modifier
                .fillMaxSize()
                .then(contentModifier)
                .onPreviewKeyEvent { key ->
                    val chord = key.isCtrlPressed && key.isShiftPressed && !key.isAltPressed && !key.isMetaPressed
                    if (chord && key.key == Key.M && screen == Screen.Terminal && vm.canOpenMobile()) {
                        if (key.type == KeyEventType.KeyDown && key.nativeKeyEvent.repeatCount == 0) {
                            if (mobile) vm.openTerminal() else vm.openMobile()
                        }
                        return@onPreviewKeyEvent true
                    }
                    val shortcut = chord && key.key == Key.P
                    if (!shortcut || desktop || status is EngineStatus.Failed || vm.tabs.index != 0 ||
                        vm.linuxActive || vm.search != null || !vm.canOpenWork() ||
                        (screen != Screen.Terminal && !inStudio)) false
                    else {
                        if (key.type == KeyEventType.KeyDown && key.nativeKeyEvent.repeatCount == 0) vm.openWork()
                        true
                    }
                }
                .panicCorner(stringResource(R.string.panic_desc)) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    exitToAndroid()
                },
        ) {
            val arrival = Modifier.modeArrival(if (desktop) "desktop" else if (mobile) "mobile" else "terminal")
            if (desktop) {
                // Same activity and focus owner as the terminal. Do not
                // keep its text editor active under the desktop or reserve IME twice.
                Box(arrival) { ElasticEdges { org.nivoshell.penguinshell.ui.desktop.DesktopHost(vm,imeVisible,studio.glassLevel,studio.accentColor) } }
            } else if (preparingMobile) {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black))
            } else if (status is EngineStatus.Failed) {
 // Modo seguro: pantalla de emergencia, con sus botones visibles.
                SafeModeScreen(theme = theme, reason = status.reason, onRestart = vm::startEngine, onExitToAndroid = exitToAndroid)
            } else {
                val behind = GlassMotion.focus(inStudio || vm.linuxSetupUser != null ||
                    vm.workPage != null || screen is Screen.Admin || screen is Screen.Manual || vm.confirmRestart ||
                    vm.pendingDistroAction != null || vm.pendingDanger != null || vm.pendingBackupImportName != null)
                Box(Modifier.fillMaxSize().then(arrival).depth(studio.glassLevel, behind)) {
                    if (mobile) {
                        MobileHome(vm, studio, active = mobileActive, monitor = monitor) { moving ->
                            org.nivoshell.penguinshell.ui.settings.MobileBackdrop(studio, theme, wallpaper, active = moving)
                            // Shade only the status strip. A photo with zero dimming should
                            // stay intact across the rest of the screen.
                            if (settings.mobileStatusBar && studio.mobileSource != 0) {
                                Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(
                                        listOf(androidx.compose.ui.graphics.Color(0x9e000000),
                                            androidx.compose.ui.graphics.Color(0x52000000))
                                    )))
                            }
                        }
                    } else {
                        TerminalScreen(vm = vm, theme = theme, fontSizeSp = fontSp, settings = settings, actions = actions)
                    }
                    // Both the primary terminal and extra tabs use the same viewport.
                    // Keep the keyboard shortcuts outside the phosphor pattern.
                    if (crt != null) {
                        val bottom = if (BottomInsetPolicy.showExtraKeys(imeVisible)) {
                            ExtraKeysHeight + BottomInsetPolicy.gapDp().dp
                        } else 0.dp
                        CrtOverlay(theme, Modifier.matchParentSize().padding(bottom = bottom), crt)
                    }
                }
                // The glass reaches the edges. Only its content keeps clear of the bars.
                Panel(visible = inStudio, background = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier, close = vm::closePanels) {
                    val bars = if (mobile) rootInsets.union(WindowInsets.statusBars).asPaddingValues()
                        else androidx.compose.foundation.layout.PaddingValues()
                    StudioScreen(vm, settings, studio, theme, wallpaper, screen, bars, exit = exitToAndroid)
                }
                vm.workPage?.let { initial ->
                    if (vm.canOpenWork()) {
                        org.nivoshell.penguinshell.ui.settings.DesktopAppSearch(
                            vm, studio.accentColor, studio.glassLevel, vm::dismissWork, initial, fromDesktop = false
                        )
                    } else androidx.compose.runtime.LaunchedEffect(Unit) { vm.dismissWork() }
                }
                Panel(visible = screen is Screen.Manual, background = themeVeil(theme.background), modifier = panelModifier, close = vm::closePanels) {
                    val topic = (screen as? Screen.Manual)?.topic
                    val text = remember(topic) { runCatching { AppDependencies.manualText(topic) }.getOrDefault("") }
                    ManualScreen(theme = theme, topic = topic, text = text, fontSizeSp = fontSp, onBack = vm::closePanels)
                }
                Panel(visible = screen is Screen.Admin, background = themeVeil(theme.background), modifier = panelModifier, close = vm::closePanels) {
                    val tab = remember { (screen as? Screen.Admin)?.tab } ?: return@Panel
                    val store by androidx.compose.runtime.produceState<org.nivoshell.penguinshell.sysadmin.AdminStore?>(null) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { org.nivoshell.penguinshell.sysadmin.AdminStore.get(context) }
                    }
                    val calls = remember(vm) {
                        org.nivoshell.penguinshell.ui.sysadmin.AdminCalls(
                            run = vm::runOnServer, insert = vm::insertCommand, copy = vm::copyPrivately, close = vm::closePanels,
                            net = vm::runNetTool,
                        )
                    }
                    val ink = remember(theme, studio.accentColor) { org.nivoshell.penguinshell.ui.sysadmin.AdminInk(theme, studio.accentColor) }
                    store?.let { org.nivoshell.penguinshell.ui.sysadmin.AdminPanel(ink, tab, it, vm.serverHealth, calls) }
                }
                when (val sc = screen) {
                    Screen.Btop -> BtopOverlay(fontSizeSp = fontSp, onExit = vm::closePanels)
                    Screen.Htop -> HtopOverlay(fontSizeSp = fontSp, onExit = vm::closePanels)
                    Screen.Cmatrix -> CmatrixOverlay(fontSizeSp = fontSp, onExit = vm::closePanels)
                    Screen.Sl -> SlOverlay(fontSizeSp = fontSp, onExit = vm::closePanels)
                    is Screen.Pipes -> PipesOverlay(
                        pipeCount = sc.pipes,
                        initialStyle = sc.style,
                        fontSizeSp = fontSp,
                        onExit = vm::closePanels,
                    )
                    is Screen.Bonsai -> BonsaiOverlay(
                        live = sc.live,
                        infinite = sc.infinite,
                        blossom = sc.blossom,
                        fontSizeSp = fontSp,
                        onExit = vm::closePanels,
                    )
                    is Screen.TtyClock -> TtyClockOverlay(
                        initialColor = sc.color,
                        onExit = vm::closePanels,
                    )
                    else -> Unit
                }
 // asistente de primer arranque de Linux (encima de todo salvo el pánico).
                if (vm.confirmRestart) {
                    org.nivoshell.penguinshell.ui.linux.RestartSessionDialog(
                        theme = theme,
                        onYes = vm::restartLinuxSession,
                        onNo = vm::dismissRestart,
                    )
                }
                vm.pendingDistroAction?.let { action ->
                    org.nivoshell.penguinshell.ui.linux.DistroActionConfirmDialog(
                        theme = theme,
                        action = action,
                        onCancel = vm::dismissDistroAction,
                        onConfirm = vm::confirmDistroAction,
                    )
                }
                vm.pendingDanger?.let { prompt ->
                    org.nivoshell.penguinshell.ui.linux.DangerConfirmDialog(
                        theme = theme,
                        prompt = prompt,
                        onCancel = vm::dismissDanger,
                        onConfirm = vm::confirmDanger,
                    )
                }
                vm.pendingBackupImportName?.let { fileName ->
                    org.nivoshell.penguinshell.ui.linux.BackupImportConfirmDialog(
                        theme = theme,
                        fileName = fileName,
                        onCancel = vm::dismissBackupImport,
                        onConfirm = vm::confirmBackupImport,
                    )
                }
 // ofrecimiento único de paquetes (nunca se instala sin confirmar).
                AppDependencies.packageOffer?.let { offer ->
                    val pending by offer.pending.collectAsStateWithLifecycle()
                    if (pending && vm.linuxSetupUser == null) {
                        org.nivoshell.penguinshell.ui.linux.PackageOfferDialog(theme = theme, source = offer)
                    }
                }
                vm.linuxSetupUser?.let { user ->
                    org.nivoshell.penguinshell.ui.linux.LinuxSetupWizard(
                        theme = theme,
                        user = user,
                        message = vm.linuxSetupMessage,
                        busy = vm.linuxSetupBusy,
                        onSubmit = vm::submitLinuxSetup,
                        onCancel = vm::cancelLinuxSetup,
                        accent = studio.accentColor,
                    )
                }
 // `linux passwd` (bloqueo del móvil y nueva contraseña dos veces).
                runCatching { AppDependencies.linuxProvider }.getOrNull()?.let { p ->
                    org.nivoshell.penguinshell.ui.linux.PasswdFlowHost(theme = theme, provider = p)
                }
            }
        }
        if (monitor != null) {
            org.nivoshell.penguinshell.ui.overlay.PerformanceOverlay(monitor)
        }
    }
    }
}

/** curvas enfáticas de Material (decelerar al entrar, acelerar al salir). */
private val PanelDecelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val PanelAccelerate = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/** Panel a pantalla completa con el fondo del tema; tapa los toques de la terminal de debajo. */
@Composable
private fun Panel(visible: Boolean, background: androidx.compose.ui.graphics.Color, modifier: Modifier, close: () -> Unit, content: @Composable () -> Unit) {
    val anim = LocalAnimationsEnabled.current
    AnimatedVisibility(
        visible = visible,
        // The page comes forward a little while the one behind goes out of focus. `set anim off` removes it.
        enter = if (anim) fadeIn(tween(org.nivoshell.penguinshell.core.PanelFx.ENTER_MS, easing = PanelDecelerate)) +
                androidx.compose.animation.scaleIn(GlassMotion.arrive(), initialScale = .955f)
            else androidx.compose.animation.EnterTransition.None,
        exit = if (anim) fadeOut(tween(org.nivoshell.penguinshell.core.PanelFx.EXIT_MS, easing = PanelAccelerate)) +
                androidx.compose.animation.scaleOut(GlassMotion.leave(), targetScale = .975f)
            else androidx.compose.animation.ExitTransition.None,
    ) {
        val keyboard = LocalSoftwareKeyboardController.current
        val hold = remember { androidx.compose.runtime.mutableStateOf(false) }
        val leave = remember(close) { { keyboard?.hide(); close() } }
        Box(
            Modifier
                .fillMaxSize()
                // Pull it down from its top and the whole page goes with the finger.
                .carried(rememberSheetMotion(dismiss = if (visible && !hold.value) leave else null), page = true)
                .background(background)
                .then(modifier)
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } },
        ) {
            androidx.compose.runtime.CompositionLocalProvider(LocalSheetHold provides hold) { ElasticEdges(content) }
        }
    }
}

/** El mismo cálculo de prompt que pinta la terminal (un solo sitio: [org.nivoshell.penguinshell.ui.terminal.PromptSource]). */
internal fun currentPromptOf(vm: TerminalViewModel, compact: Boolean): org.nivoshell.penguinshell.ui.terminal.PromptSource.Resolved {
    val ps = AppDependencies.linuxPromptState
    return org.nivoshell.penguinshell.ui.terminal.PromptSource.resolve(
        user = vm.prompt.user,
        host = vm.prompt.host,
        linuxOn = vm.linuxActive,
        ptyLine = vm.linuxPrompt,
 // Con LÓGICA conectada su marca manda: sin marca válida no se da por libre.
        bashIdle = ps?.let { it.bashIdle ?: false },
        root = ps?.root,
        cwd = ps?.cwd,
        compact = compact,
    )
}

/**
 * Adaptador de TAB sobre el ViewModel sin tocarlo. La lista del doble TAB se añade al scrollback
 * con [TerminalViewModel.appendCompletionList].
 */
private class VmTabHost(private val vm: TerminalViewModel) : org.nivoshell.penguinshell.ui.terminal.TabHost {
    override val text: String get() = vm.input.text
    override val cursor: Int get() = vm.input.selection.end.coerceIn(0, vm.input.text.length)
    override val columns: Int get() = org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.columns.value
    override fun setInput(text: String, cursor: Int) {
        vm.onInputChange(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(cursor.coerceIn(0, text.length))))
    }
    override fun showList(rows: List<String>) {
 // entrada pública del ViewModel (pasa por mutateLines: adelanta un clear en curso).
        vm.appendCompletionList(rows)
    }
}

/**
 * fondo animado del tema. Solo pinta el color: el fundido no recomone el resto del árbol.
 */
@Composable
private fun ThemeFadeBackground(color: androidx.compose.runtime.State<androidx.compose.ui.graphics.Color>, modifier: Modifier = Modifier) {
 // el color se lee al dibujar (drawBehind), no al componer.
    Box(modifier.drawBehind { drawRect(color.value) })
}
