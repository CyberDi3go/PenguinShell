/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.launch
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.core.GestureMap
import io.github.cyberdi3go.penguinshell.ui.components.EmergencyFallback
import io.github.cyberdi3go.penguinshell.ui.components.PanicCorner
import io.github.cyberdi3go.penguinshell.ui.components.SystemRequests
import io.github.cyberdi3go.penguinshell.ui.components.threeFingerLongPress
import io.github.cyberdi3go.penguinshell.ui.manual.ManualScreen
import io.github.cyberdi3go.penguinshell.ui.overlay.BonsaiOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.BtopOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.CmatrixOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.SlOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.HtopOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.PipesOverlay
import io.github.cyberdi3go.penguinshell.ui.overlay.TtyClockOverlay
import io.github.cyberdi3go.penguinshell.ui.palette.CommandPalette
import io.github.cyberdi3go.penguinshell.ui.safemode.SafeModeScreen
import io.github.cyberdi3go.penguinshell.ui.settings.SettingsScreen
import io.github.cyberdi3go.penguinshell.ui.settings.SettingsUi
import io.github.cyberdi3go.penguinshell.ui.terminal.TerminalActions
import io.github.cyberdi3go.penguinshell.ui.terminal.TerminalScreen
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes

/** Duración de los paneles (paleta, ajustes, manual): 150 ms, sin rebote. */
const val PANEL_MS = 150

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
    val theme = remember(settings.themeId) { TerminalThemes.byId(settings.themeId) }
    val fontSp = vm.zoomFontSp ?: settings.fontSizeSp.coerceIn(TerminalViewModel.MIN_FONT_SP, TerminalViewModel.MAX_FONT_SP)
    val haptics = LocalHapticFeedback.current
 // vibración breve (historial, ejecutar). performHapticFeedback respeta el ajuste del sistema y no pide permisos.
    val hostView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(vm, hostView) {
        vm.hapticEvents.collect { kind ->
            val pulses = io.github.cyberdi3go.penguinshell.core.HapticPolicy.pulses(kind, true, android.os.Build.VERSION.SDK_INT)
            for (p in pulses) {
                if (p.delayMs > 0) kotlinx.coroutines.delay(p.delayMs)
                hostView.performHapticFeedback(p.constant)
            }
        }
    }
    val exitToAndroid = remember(context) { { EmergencyFallback.safeOpen(vm.emergencyExit, context) } }
    val status = vm.engineStatus
    val screen = vm.screen

 // Launcher: atrás NUNCA sale de la app. En paneles vuelve a la terminal.
    BackHandler(enabled = true) {
        when {
            vm.search != null -> vm.cancelSearch()
            screen != Screen.Terminal -> vm.closePanels()
        }
    }
    SystemRequests(vm)

 // TAB de la fila extra y del teclado físico.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val tabKeys = remember(vm, scope) {
        io.github.cyberdi3go.penguinshell.ui.terminal.TabKeyDispatcher(
            launch = { block -> scope.launch { block() } },
            source = { AppDependencies.completionSource },
            linuxOn = { vm.linuxActive },
            fullScreen = { vm.vtScreen != null },
 // §23: sin marca de nonce válida (bash no confirmado libre) TAB va al pty como `\t`.
            foregroundProgram = { vm.linuxPassword || AppDependencies.linuxPromptState?.bashIdle != true },
            sendTab = { vm.onExtraKey(io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey.TAB) },
            legacy = { vm.onExtraKey(io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey.TAB) },
            host = VmTabHost(vm),
        )
    }
    androidx.compose.runtime.DisposableEffect(vm, tabKeys) {
        vm.tabHook = { tabKeys.onTab() }
        onDispose { vm.tabHook = null }
    }
    val actions = remember(vm, exitToAndroid, tabKeys) {
        TerminalActions(
            onInputChange = vm::onInputChange,
            onSecretSubmit = vm::submitSecret,
            onExtraKey = { key ->
                if (key == io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey.TAB && !vm.ctrlArmed && vm.search == null) tabKeys.onTab()
                else vm.onExtraKey(key)
            },
            onScreenSize = vm::onScreenSize,
            onOpenLinuxStatus = vm::openLinuxStatus,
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

 // Al volver a primer plano se olvida la caché de apps y se relee «Quitar animaciones».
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
    val animations = remember(context, settings.anim) {
        Motion.systemAnimationsEnabled(context) && settings.anim
    }
 // 1.3.0: selección de texto con el color de selección del tema (y asas en el del cursor).
    val selectionColors = remember(theme) {
        androidx.compose.foundation.text.selection.TextSelectionColors(handleColor = theme.cursor, backgroundColor = theme.selection.copy(alpha = 0.6f))
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalAnimationsEnabled provides animations,
        androidx.compose.foundation.text.selection.LocalTextSelectionColors provides selectionColors,
    ) {
 // cambio de tema con fundido cruzado. El fondo pasa del color viejo al nuevo y el contenido
 // (ya con los colores nuevos) emerge de él con un velo del fondo animado que se desvanece. Ambos valores
 // se leen solo al dibujar: ni la terminal ni los paneles se recomponen por fotograma.
    val themeAnim = settings.anim && io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled.current
    val themeBg = androidx.compose.animation.animateColorAsState(
        theme.background,
        androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.LineFx.themeFadeMs(themeAnim), easing = io.github.cyberdi3go.penguinshell.core.ThemeFx.EASING),
        label = "themeBg",
    )
    val themeVeil = remember { androidx.compose.animation.core.Animatable(0f) }
    val lastThemeId = remember { arrayOf(theme.id) }
    androidx.compose.runtime.LaunchedEffect(theme.id, themeAnim) {
        val changed = lastThemeId[0] != theme.id
        lastThemeId[0] = theme.id
        if (!themeAnim || !changed) { themeVeil.snapTo(0f); return@LaunchedEffect }
        themeVeil.snapTo(io.github.cyberdi3go.penguinshell.core.ThemeFx.VEIL_START)
        themeVeil.animateTo(0f, androidx.compose.animation.core.tween(io.github.cyberdi3go.penguinshell.core.ThemeFx.VEIL_MS, easing = io.github.cyberdi3go.penguinshell.core.ThemeFx.EASING))
    }
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                drawContent()
                val v = themeVeil.value
                if (v > 0f) drawRect(themeBg.value, alpha = v)
            }
            .threeFingerLongPress(holdMillis = GestureMap.PANIC_THREE_FINGER_MS) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                exitToAndroid()
            }
            .semantics { isTraversalGroup = true },
    ) {
 // el fundido del tema vive en un composable que SOLO pinta el color, para no
 // recomponer el árbol de la terminal en cada fotograma.
        ThemeFadeBackground(color = themeBg, modifier = Modifier.fillMaxSize())
 // 1.2.1: barra de estado oculta; respetamos recorte de cámara y barra inferior, sin hueco extra arriba.
 // el inset IME solo se reserva si el teclado está realmente visible (`isImeVisible`).
 // Tras desbloquear, un inset residual no debe dejar un hueco bajo el prompt.
        val imeVisible = WindowInsets.isImeVisible
        val rootInsets = WindowInsets.displayCutout.union(WindowInsets.navigationBars).let { base ->
            if (io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.reserveIme(imeVisible)) base.union(WindowInsets.ime) else base
        }
        Box(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(rootInsets),
        ) {
            if (status is EngineStatus.Failed) {
 // Modo seguro: pantalla de emergencia, con sus botones visibles.
                SafeModeScreen(theme = theme, reason = status.reason, onRestart = vm::startEngine, onExitToAndroid = exitToAndroid)
            } else {
                TerminalScreen(vm = vm, theme = theme, fontSizeSp = fontSp, settings = settings, actions = actions)

                Panel(visible = screen == Screen.Palette, background = theme.background) {
                    CommandPalette(
                        theme = theme,
                        favorites = settings.favorites,
                        copyLine = vm.paletteLine?.let { (it.prefix + it.text).take(120) },
                        onPick = vm::onPalettePick,
                        onBack = vm::closePanels,
                    )
                }
                Panel(visible = screen == Screen.Settings, background = theme.background) {
                    SettingsScreen(
                        theme = theme,
                        ui = SettingsUi(settings = settings, wrap = vm.wrapLines, header = settings.showHeader, message = vm.backupMessage),
                        onWrite = vm::writeFromSettings,
                        onEmergencyExit = exitToAndroid,
                        onBack = vm::closePanels,
                        onSelectPromptColor = vm::setPromptColor,
                        onSaveIdentity = vm::setIdentity,
                        onToggleHideNavBar = vm::setHideNavBar,
                        onToggleExtraKeys = vm::setExtraKeys,
                        swipeSpeed = vm.swipeSpeed,
                        onCycleSwipeSpeed = vm::cycleSwipeSpeed,
                        linuxSummary = vm.linuxStatus?.let { "${it.distro} ${it.version}".trim() } ?: "",
                        onOpenLinuxStatus = vm::openLinuxStatus,
                        onOpenDistros = vm::openDistros,
                    )
                }
                Panel(visible = screen is Screen.Manual, background = theme.background) {
                    val topic = (screen as? Screen.Manual)?.topic
                    val text = remember(topic) { runCatching { AppDependencies.manualText(topic) }.getOrDefault("") }
                    ManualScreen(theme = theme, topic = topic, text = text, fontSizeSp = fontSp, onBack = vm::closePanels)
                }
                Panel(visible = screen == Screen.LinuxStatus, background = theme.background) {
                    io.github.cyberdi3go.penguinshell.ui.linux.LinuxStatusPanel(
                        theme = theme,
                        status = vm.linuxStatus,
                        sessionRunning = vm.linuxActive,
                        backup = io.github.cyberdi3go.penguinshell.ui.linux.FullBackupState(
                            busy = vm.fullBackupBusy,
                            message = vm.fullBackupMessage,
                            pendingImportName = vm.pendingBackupImportName,
                        ),
                        onRefresh = vm::refreshNet,
                        onOpenDistros = vm::openDistros,
                        onRestartSession = { vm.closePanels(); vm.restartLinuxSession() },
                        onClearBuffer = { vm.clearScreen(); vm.closePanels() },
                        onExportBackup = vm::requestBackupExport,
                        onImportBackup = vm::requestBackupImport,
                        onBack = vm::closePanels,
                    )
                }
                Panel(visible = screen == Screen.Distros, background = theme.background) {
                    io.github.cyberdi3go.penguinshell.ui.linux.DistroSelectorScreen(
                        theme = theme,
                        items = vm.distros,
                        message = vm.distroMessage,
                        onSelect = vm::onDistroSelected,
                        onBack = vm::closePanels,
                    )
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
                    io.github.cyberdi3go.penguinshell.ui.linux.RestartSessionDialog(
                        theme = theme,
                        onYes = vm::restartLinuxSession,
                        onNo = vm::dismissRestart,
                    )
                }
                vm.pendingDistroAction?.let { action ->
                    io.github.cyberdi3go.penguinshell.ui.linux.DistroActionConfirmDialog(
                        theme = theme,
                        action = action,
                        onCancel = vm::dismissDistroAction,
                        onConfirm = vm::confirmDistroAction,
                    )
                }
                vm.pendingDanger?.let { prompt ->
                    io.github.cyberdi3go.penguinshell.ui.linux.DangerConfirmDialog(
                        theme = theme,
                        prompt = prompt,
                        onCancel = vm::dismissDanger,
                        onConfirm = vm::confirmDanger,
                    )
                }
                vm.pendingBackupImportName?.let { fileName ->
                    io.github.cyberdi3go.penguinshell.ui.linux.BackupImportConfirmDialog(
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
                        io.github.cyberdi3go.penguinshell.ui.linux.PackageOfferDialog(theme = theme, source = offer)
                    }
                }
                vm.linuxSetupUser?.let { user ->
                    io.github.cyberdi3go.penguinshell.ui.linux.LinuxSetupWizard(
                        theme = theme,
                        user = user,
                        message = vm.linuxSetupMessage,
                        busy = vm.linuxSetupBusy,
                        onSubmit = vm::submitLinuxSetup,
                        onCancel = vm::cancelLinuxSetup,
                    )
                }
 // `linux passwd` (bloqueo del móvil y nueva contraseña dos veces).
                runCatching { AppDependencies.linuxProvider }.getOrNull()?.let { p ->
                    io.github.cyberdi3go.penguinshell.ui.linux.PasswdFlowHost(theme = theme, provider = p)
                }
            }
        }
        PanicCorner(
            description = stringResource(R.string.panic_desc),
            onTrigger = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                exitToAndroid()
            },
            modifier = Modifier.align(Alignment.TopEnd).semantics { traversalIndex = 1f },
        )
    }
    }
}

/** curvas enfáticas de Material (decelerar al entrar, acelerar al salir). */
private val PanelDecelerate = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val PanelAccelerate = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/** Panel a pantalla completa con el fondo del tema; tapa los toques de la terminal de debajo. */
@Composable
private fun Panel(visible: Boolean, background: androidx.compose.ui.graphics.Color, content: @Composable () -> Unit) {
 // Solo opacidad (150 ms); sin animaciones, aparece al instante.
    val anim = LocalAnimationsEnabled.current
    AnimatedVisibility(
        visible = visible,
 // entrada con desaceleración enfática (240 ms) y salida con aceleración (160 ms); solo capa
 // (alfa + escala mínima). Sin animar con `set anim off`.
        enter = if (anim) {
            fadeIn(tween(io.github.cyberdi3go.penguinshell.core.PanelFx.ENTER_MS, easing = PanelDecelerate)) +
                androidx.compose.animation.scaleIn(tween(io.github.cyberdi3go.penguinshell.core.PanelFx.ENTER_MS, easing = PanelDecelerate), initialScale = io.github.cyberdi3go.penguinshell.core.PanelFx.ENTER_SCALE)
        } else androidx.compose.animation.EnterTransition.None,
        exit = if (anim) {
            fadeOut(tween(io.github.cyberdi3go.penguinshell.core.PanelFx.EXIT_MS, easing = PanelAccelerate)) +
                androidx.compose.animation.scaleOut(tween(io.github.cyberdi3go.penguinshell.core.PanelFx.EXIT_MS, easing = PanelAccelerate), targetScale = io.github.cyberdi3go.penguinshell.core.PanelFx.EXIT_SCALE)
        } else androidx.compose.animation.ExitTransition.None,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(background)
                .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } },
        ) { content() }
    }
}

/** El mismo cálculo de prompt que pinta la terminal (un solo sitio: [io.github.cyberdi3go.penguinshell.ui.terminal.PromptSource]). */
internal fun currentPromptOf(vm: TerminalViewModel): io.github.cyberdi3go.penguinshell.ui.terminal.PromptSource.Resolved {
    val ps = AppDependencies.linuxPromptState
    return io.github.cyberdi3go.penguinshell.ui.terminal.PromptSource.resolve(
        user = vm.prompt.user,
        host = vm.prompt.host,
        linuxOn = vm.linuxActive,
        ptyLine = vm.linuxPrompt,
 // Con LÓGICA conectada su marca manda: sin marca válida no se da por libre.
        bashIdle = ps?.let { it.bashIdle ?: false },
        root = ps?.root,
        cwd = ps?.cwd,
    )
}

/**
 * Adaptador de TAB sobre el ViewModel sin tocarlo. La lista del doble TAB se añade al scrollback
 * con [TerminalViewModel.appendCompletionList].
 */
private class VmTabHost(private val vm: TerminalViewModel) : io.github.cyberdi3go.penguinshell.ui.terminal.TabHost {
    override val text: String get() = vm.input.text
    override val cursor: Int get() = vm.input.selection.end.coerceIn(0, vm.input.text.length)
    override val columns: Int get() = io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.columns.value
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
