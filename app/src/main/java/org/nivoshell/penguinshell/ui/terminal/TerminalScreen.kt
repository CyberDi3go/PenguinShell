/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import org.nivoshell.penguinshell.ui.linux.VtScreenView
import org.nivoshell.penguinshell.ui.components.BackgroundGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import org.nivoshell.penguinshell.ui.LauncherBackHandler
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.LineKind
import org.nivoshell.penguinshell.ui.LocalAnimationsEnabled
import org.nivoshell.penguinshell.ui.TermLine
import org.nivoshell.penguinshell.ui.TerminalViewModel
import org.nivoshell.penguinshell.ui.ansi.AnsiParser
import org.nivoshell.penguinshell.ui.components.TermFont
import org.nivoshell.penguinshell.ui.components.outputGestures
import org.nivoshell.penguinshell.ui.components.pinchToZoom
import org.nivoshell.penguinshell.ui.components.horizontalLineSwipes
import org.nivoshell.penguinshell.ui.components.OutputLongPress
import org.nivoshell.penguinshell.ui.components.twoFingerHold
import org.nivoshell.penguinshell.ui.components.swipeVerticalHistory
import org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Margen lateral de la 1.1.0. */
val SideMargin = 4.dp

/** Estilo base de la terminal: una sola familia monoespaciada, interlineado ~1,4 (1.3.0: según el tamaño). */
fun terminalTextStyle(theme: TerminalTheme, fontSizeSp: Float) = TextStyle(
    color = theme.foreground,
    fontFamily = TermFont,
    fontSize = fontSizeSp.sp,
    lineHeight = (fontSizeSp * TerminalLayout.lineHeightFactor(fontSizeSp)).sp,
)

/** Pantalla de terminal conectada al ViewModel. Todo el dibujo está en [TerminalContent]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TerminalScreen(
    vm: TerminalViewModel,
    theme: TerminalTheme,
    fontSizeSp: Float,
    settings: TerminalSettings,
    actions: TerminalActions,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()
    var inputFocused by remember { mutableStateOf(false) }
    var openJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val hideKeyboard = {
        // Un reintento pendiente no debe reabrir el teclado tras Atrás.
        openJob?.cancel()
 // ocultar no quita el foco; el siguiente toque solo llama a show().
        if (SoftKeyboardPolicy.hideClearsFocus()) {
            focusManager.clearFocus(force = true)
            inputFocused = false
        }
        keyboard?.hide()
    }
    val kbScope = androidx.compose.runtime.rememberCoroutineScope()
    val view = androidx.compose.ui.platform.LocalView.current
 // visibilidad real del teclado (un inset residual tras desbloquear no cuenta como teclado abierto).
    val imeShownNow by androidx.compose.runtime.rememberUpdatedState(
        org.nivoshell.penguinshell.core.BottomInsetPolicy.showExtraKeys(WindowInsets.isImeVisible),
    )
    var secretFocusTick by remember { mutableIntStateOf(0) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val hasPhysicalKeyboard = configuration.keyboard == android.content.res.Configuration.KEYBOARD_QWERTY &&
        configuration.hardKeyboardHidden != android.content.res.Configuration.HARDKEYBOARDHIDDEN_YES
 // en pantalla completa la entrada va por una vista cruda propia (RawInputView).
    val rawInput = remember { org.nivoshell.penguinshell.ui.linux.RawInputHandle() }
    val inFullScreen = vm.vtScreen != null
    val openKeyboard: () -> Unit = open@{
        openJob?.cancel()
        if (vm.screen != org.nivoshell.penguinshell.ui.Screen.Terminal || vm.tabs.current != null) return@open
        if (vm.vtScreen != null && !vm.linuxPassword) {
            rawInput.show()
            return@open
        }
 // Con la contraseña de Linux pendiente, el toque enfoca su campo propio (SecretField).
        if (vm.linuxPassword) {
            secretFocusTick++
            return@open
        }
        openJob = kbScope.launch {
            if (SoftKeyboardPolicy.openSteps(inputFocused) == SoftKeyboardPolicy.OpenStep.FocusThenShow) {
                runCatching { focusRequester.requestFocus() }
 // El IME no acepta show() hasta que la sesión de entrada existe: un frame después.
                androidx.compose.runtime.withFrameNanos { }
            }
            keyboard?.show()
            // Con un teclado físico Android puede ocultar el IME a propósito.
            // No recrear la conexión al escribir ya con ese teclado.
            if (hasPhysicalKeyboard || imeShownNow) return@launch
            delay(SoftKeyboardPolicy.SHOW_RETRY_MS)
            if (!view.hasWindowFocus() || vm.screen != org.nivoshell.penguinshell.ui.Screen.Terminal ||
                vm.vtScreen != null || vm.linuxPassword || vm.tabs.current != null
            ) return@launch
            if (SoftKeyboardPolicy.shouldRetryShow(imeShownNow)) {
 // Respaldo: foco de nuevo (la sesión se recrea) y petición directa al sistema.
                focusManager.clearFocus(force = true)
                androidx.compose.runtime.withFrameNanos { }
                runCatching { focusRequester.requestFocus() }
                androidx.compose.runtime.withFrameNanos { }
                keyboard?.show()
                view.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    ?.showSoftInput(view, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }
 // al entrar o salir de la pantalla completa cambia quién tiene el foco de entrada; si el teclado
 // estaba abierto se mantiene abierto sobre la vista que corresponde.
    LaunchedEffect(inFullScreen) {
        inputFocused = false
 // al ENTRAR en pantalla completa el foco y el teclado se reafirman siempre (en el móvil el
 // teclado se cerraba al quitar la línea y nano se quedaba sin entrada). Al salir, como antes.
        if (inFullScreen) {
            delay(150)
            openKeyboard()
            delay(SoftKeyboardPolicy.SHOW_RETRY_MS)
            if (!imeShownNow) openKeyboard()
        } else if (imeShownNow) {
            delay(150)
            openKeyboard()
        }
    }
 // teclado al abrir la app, al volver, al cerrar un panel/overlay y al cerrar un diálogo.
    val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val terminalOnTop = vm.screen == org.nivoshell.penguinshell.ui.Screen.Terminal
    LaunchedEffect(windowFocused, terminalOnTop, vm.linuxPassword, vm.tabs.index) {
        if (!windowFocused || !terminalOnTop || vm.linuxPassword || vm.tabs.index != 0) openJob?.cancel()
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
 // guarda scrollback y cwd (privado, fuera del backup) al pasar a segundo plano.
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) runCatching { vm.onBackground() }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val linuxShell = remember { runCatching { org.nivoshell.penguinshell.ui.AppDependencies.linuxProvider.shellState }.getOrNull() }
    val linuxStatus = linuxShell?.collectAsStateWithLifecycle()?.value?.let { org.nivoshell.penguinshell.ui.linux.LinuxStatusLine.text(it) }
 // al volver a primer plano, ocultar el IME (no basta con no abrirlo: el foco lo restaura el sistema).
    LaunchedEffect(resumeTick) {
        if (SoftKeyboardPolicy.shouldHideOnReturn() && !vm.linuxPassword) hideKeyboard()
    }

 // la terminal sigue el final por defecto. Si el usuario arrastra hacia arriba se queda
 // leyendo; vuelve a seguir al llegar al final, al escribir, al ejecutar o al volver a la app.
 // Se mira el id de la última línea (no el tamaño): con el scrollback lleno el tamaño ya no cambia.
    val follow = remember { FollowBottom() }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is androidx.compose.foundation.interaction.DragInteraction.Start) follow.following = false
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { !listState.isScrollInProgress && !listState.canScrollForward }.collect { atEnd ->
            if (atEnd) follow.following = true
        }
    }
    LaunchedEffect(listState) {
        var lastTick = vm.followTick
        snapshotFlow { Triple(vm.lines.lastOrNull()?.id, vm.lines.size, vm.followTick) }.collect { (_, size, tick) ->
            if (tick != lastTick) follow.following = true
            lastTick = tick
            if (size > 0 && follow.following) listState.scrollToEnd(size)
        }
    }
 // Escribir (o recorrer el historial) vuelve a seguir el final.
    LaunchedEffect(listState) {
        var first = true
        snapshotFlow { vm.input.text }.collect {
            if (first) { first = false; return@collect }
            if (!follow.following) {
                follow.following = true
                if (vm.lines.isNotEmpty()) listState.scrollToEnd(vm.lines.size)
            }
        }
    }
 // Teclado que se abre o se cierra, volver a la app o salir de la pantalla completa: al final si se seguía.
 // altura efectiva (0 si el teclado no está visible: sin re-anclajes por un inset residual).
    // El viewport ya se observa abajo. No recomponer la terminal por cada
    // píxel de la animación del IME, solo cuando aparece o desaparece.
    val imeInsets = WindowInsets.ime
    val density = LocalDensity.current
    val imeHasHeight by remember(imeInsets, density) {
        derivedStateOf {
            org.nivoshell.penguinshell.core.BottomInsetPolicy.effectiveImeBottom(
                imeShownNow, imeInsets.getBottom(density),
            ) > 0
        }
    }
    val screenH = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    LaunchedEffect(imeHasHeight, resumeTick, inFullScreen, screenH) {
 // solo VOLVER a la app fuerza seguir el final; teclado, giro o pantalla completa respetan
 // que el usuario esté leyendo arriba.
        if (follow.onResume(resumeTick)) follow.following = true
        if (!inFullScreen && follow.following && vm.lines.isNotEmpty()) {
 // esperar al layout del fotograma con los insets nuevos y anclar con el viewport real.
            androidx.compose.runtime.withFrameNanos { }
            if (follow.following && !listState.isScrollInProgress) listState.scrollToEnd(vm.lines.size)
        }
    }
 // re-anclaje con el layout REAL. Cualquier cambio del viewport (insets, teclado, línea de estado,
 // prompt en dos líneas, vuelta del segundo plano) o de la altura de la última línea vuelve a dejar el último
 // elemento entero a la vista, si se seguía el final. Si el usuario subió a propósito, no se fuerza.
    val inFullScreenNow by androidx.compose.runtime.rememberUpdatedState(inFullScreen)
    LaunchedEffect(listState) {
        snapshotFlow {
            val li = listState.layoutInfo
            val last = li.visibleItemsInfo.lastOrNull()
            org.nivoshell.penguinshell.core.BottomPin.Snapshot(
                total = li.totalItemsCount,
                lastVisibleIndex = last?.index ?: -1,
                lastOffset = last?.offset ?: 0,
                lastSize = last?.size ?: 0,
                viewportEnd = li.viewportEndOffset,
                scrolling = listState.isScrollInProgress,
                canScrollBackward = listState.canScrollBackward,
            )
        }.collect { s ->
            if (org.nivoshell.penguinshell.core.BottomPin.needsPin(follow.following, inFullScreenNow, s)) {
                listState.scrollToEnd(s.total)
            }
        }
    }

    LauncherBackHandler(enabled = inputFocused && terminalOnTop && vm.search == null && imeShownNow &&
        SoftKeyboardPolicy.shouldDismissOnBack()) {
        hideKeyboard()
    }
 // en pantalla completa «Atrás» es la salida de emergencia (^C → SIGTERM → SIGKILL al grupo
 // en primer plano). Va después del anterior: es el que gana. Si hay un panel o una búsqueda, los
 // cierra primero (este BackHandler tapa el de TerminalApp).
    LauncherBackHandler(enabled = inFullScreen) {
        when (org.nivoshell.penguinshell.ui.linux.AltBackPolicy.decide(vm.search != null, vm.screen == org.nivoshell.penguinshell.ui.Screen.Terminal)) {
            org.nivoshell.penguinshell.ui.linux.AltBackPolicy.Target.SEARCH -> vm.cancelSearch()
            org.nivoshell.penguinshell.ui.linux.AltBackPolicy.Target.PANEL -> vm.closePanels()
            org.nivoshell.penguinshell.ui.linux.AltBackPolicy.Target.EMERGENCY -> vm.onAltBack()
        }
    }

 // el prompt sale de UN solo sitio (PromptSource) y nunca va al scrollback.
    val resolvedPrompt = org.nivoshell.penguinshell.ui.currentPromptOf(vm, compact = settings.promptStyle == "corto")
 // pestañas («+», «n/N», «×» en la fila de teclas extra; solo con Linux).
    val tabBar = if (vm.tabsEnabled()) org.nivoshell.penguinshell.ui.terminal.TabBar(
        index = vm.tabs.index, total = vm.tabs.total, closeArmed = vm.tabs.closeArmed,
        onNew = { vm.newTabFromBar() }, onNext = { vm.tabs.next() }, onClose = { vm.tabs.closeButton() },
    ) else null
 // Al volver a la pestaña 1, el teclado vuelve a su línea de órdenes.
    androidx.compose.runtime.LaunchedEffect(vm.tabs.switchTick) {
        if (vm.tabs.switchTick > 0 && vm.tabs.index == 0) {
            kotlinx.coroutines.delay(48)
            openKeyboard()
        }
    }
    val state = TerminalUiState(
        lines = vm.lines,
        prompt = resolvedPrompt.text,
        promptPlain = resolvedPrompt.plain,
        input = vm.input,
        suggestions = vm.suggestions.items,
        running = vm.running,
        search = vm.search,
        wrap = vm.wrapLines,
        maxLineChars = vm.maxLineChars,
        toast = vm.toast,
        confirm = vm.pendingConfirm,
        showHint = settings.showHint,
        prediction = vm.prediction.takeIf { vm.predictionFor == vm.input.text },
        haptic = settings.haptic,
        edgeBounce = vm.edgeBounce,
        edgeBounceUp = vm.edgeBounceUp,
        acceptTick = vm.acceptTick,
        acceptFrom = vm.acceptFrom,
        clearFading = vm.clearFading,
        exitCode = if (vm.linuxActive) org.nivoshell.penguinshell.ui.AppDependencies.linuxPromptState?.lastExit else vm.promptExit,
        promptColor = settings.promptColor,
        ctrlHint = settings.extraKeys,
        ctrlArmed = vm.ctrlArmed,
        linux = vm.linuxActive,
        password = vm.linuxPassword,
        swipeSpeed = vm.swipeSpeed,
        vtScreen = vm.vtScreen,
        screenVersion = vm.screenVersion,
        netOn = vm.netOn,
        routeTarget = vm.routeTarget,
        rawSession = vm.linuxActive && vm.pendingConfirm == null && vm.search == null && !vm.awaitingCommandPrompt(),
        tabBar = tabBar,
    )
    val tab = vm.tabs.current
    if (tab != null) {
        org.nivoshell.penguinshell.ui.tabs.TabScreen(
            tab = tab,
            controller = vm.tabs,
            tabBar = tabBar!!,
            theme = theme,
            fontSizeSp = fontSizeSp,
            rawInput = rawInput,
            modifier = modifier,
 // pulsación larga = copiar la fila (si `gesture-hold` es copy), como en la pestaña 1.
            onCopyRow = if (settings.gestureLongPress == "copy") { t -> vm.copyLine(org.nivoshell.penguinshell.ui.TermLine(0L, t, org.nivoshell.penguinshell.ui.LineKind.Output)) } else null,
        )
        return
    }
    TerminalContent(
        state = state,
        theme = theme,
        fontSizeSp = fontSizeSp,
        actions = actions,
        listState = listState,
        focusRequester = focusRequester,
        onInputFocusChange = { inputFocused = it },
        rawInput = rawInput,
        secretFocusTick = secretFocusTick,
        linuxStatus = vm.emergencyNotice ?: linuxStatus,
        onTapFullScreen = { openKeyboard() },
        onTapOutput = { x, width, split ->
 // con el teclado abierto, en vertical solo la mitad izquierda lo oculta.
 // el toque derecho no mueve el teclado; si hay línea y prompt, ejecuta como Intro.
 // en nano/vim el toque limpio de la rejilla ya abre el teclado;
 // el padre no actúa (si no, la mitad izquierda cerraría el IME).
            val full = inFullScreen
            when (SoftKeyboardPolicy.tapAction(split, x, width, imeShownNow, inFullScreen = full)) {
                SoftKeyboardPolicy.TapAction.OpenKeyboard -> if (SoftKeyboardPolicy.shouldOpenOnTapTerminal()) openKeyboard()
                SoftKeyboardPolicy.TapAction.HideKeyboard -> hideKeyboard()
                SoftKeyboardPolicy.TapAction.Nothing -> Unit
            }
            if (!full && !vm.running && !vm.clearFading && vm.input.selection.collapsed &&
                RightTapEnter.shouldExecute(split, x, width, vm.input.text.isBlank(), vm.awaitingCommandPrompt())
            ) {
                vm.onEnter()
            }
        },
        onDismissKeyboard = { split ->
            if (SoftKeyboardPolicy.shouldDismissOnScroll(split)) hideKeyboard()
        },
        onScrollAway = { follow.following = false },
        blinkCursor = windowFocused && terminalOnTop && (imeShownNow || hasPhysicalKeyboard) && !vm.running &&
            vm.linuxSetupUser==null && !vm.linuxPassword && !inFullScreen,
        modifier = modifier,
        gestureDoubleTap = settings.gestureDoubleTap,
        gestureLongPress = settings.gestureLongPress,
    )
}

/**
 * Terminal 1.1.0 sin estado propio: salida + (sugerencias) + línea de órdenes.
 * Sin botones fijos. Se usa en la app y en las capturas de Paparazzi.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TerminalContent(
    state: TerminalUiState,
    theme: TerminalTheme,
    fontSizeSp: Float,
    actions: TerminalActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    focusRequester: FocusRequester = remember { FocusRequester() },
    onInputFocusChange: (Boolean) -> Unit = {},
    rawInput: org.nivoshell.penguinshell.ui.linux.RawInputHandle? = null,
    secretFocusTick: Int = 0,
    linuxStatus: String? = null,
    onTapOutput: (x: Float, width: Float, splitHalves: Boolean) -> Unit = { _, _, _ -> },
    onTapFullScreen: () -> Unit = {},
    onDismissKeyboard: (splitHalves: Boolean) -> Unit = {},
    blinkCursor: Boolean = true,
    gestureDoubleTap: String = "none",
    gestureLongPress: String = "copy",
    onScrollAway: () -> Unit = {},
) {
    val style = remember(fontSizeSp, theme) { terminalTextStyle(theme, fontSizeSp) }
    val dimSmall = remember(theme) { TextStyle(color = theme.dim, fontFamily = TermFont, fontSize = 13.sp) }
    val a by rememberUpdatedState(actions)
    // The pointer handler survives recomposition. Each new pinch starts at the latest size.
    val latestSize = rememberUpdatedState(fontSizeSp)
 // la selección y el menú flotante del sistema se cierran al llegar salida,
 // al escribir, al hacer scroll y al tocar fuera (no se quedan pegados encima del terminal).
    val textToolbar = androidx.compose.ui.platform.LocalTextToolbar.current
    val selectionGuard = remember { SelectionGuard() }
    val selectionActive = {
        !state.input.selection.collapsed ||
            textToolbar.status == androidx.compose.ui.platform.TextToolbarStatus.Shown
    }
    val dismissSelection = {
        if (textToolbar.status == androidx.compose.ui.platform.TextToolbarStatus.Shown) textToolbar.hide()
        val cur = state.input
        if (!cur.selection.collapsed) {
            a.onInputChange(cur.copy(selection = androidx.compose.ui.text.TextRange(cur.selection.end)))
        }
    }
 // en vertical, mitad derecha = historial, mitad izquierda = desplazar la salida.
    val winSize = LocalWindowInfo.current.containerSize
    val orientation = androidx.compose.ui.platform.LocalConfiguration.current.orientation
    val splitHalves = org.nivoshell.penguinshell.ui.components.HistorySwipeZone.splitFor(
        winSize.width, winSize.height, orientation
    )
    val scrolling = listState.isScrollInProgress
 // con un dedo en la mitad de historial la lista no se desplaza ni hace fling.
    var historyFingerDown by remember { mutableStateOf(false) }
    val historyScrollLock = remember { org.nivoshell.penguinshell.ui.components.HistoryScrollLock() }
    val listScope = rememberCoroutineScope()
    val scrollAway by rememberUpdatedState(onScrollAway)
    val flingBlocker = remember(historyScrollLock) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset =
                if (historyScrollLock.locked) available else Offset.Zero
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): Offset {
                // La rueda del ratón y el trackpad no siempre emiten DragInteraction.Start.
                if (consumed.y > 0f && source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                    scrollAway()
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity =
                if (historyScrollLock.locked) available else androidx.compose.ui.unit.Velocity.Zero
        }
    }
    val userDraggingList = listState.interactionSource.collectIsDraggedAsState().value
    LaunchedEffect(userDraggingList) {
        if (userDraggingList && state.vtScreen == null) onDismissKeyboard(splitHalves)
    }
    LaunchedEffect(state.lines.size, state.lines.lastOrNull()?.id, state.input.text, scrolling) {
        val signals = SelectionGuard.Signals(
            lineCount = state.lines.size,
            lastLineId = state.lines.lastOrNull()?.id ?: -1L,
            text = state.input.text,
            scrolling = scrolling,
        )
        if (selectionGuard.shouldDismiss(signals, selectionActive())) dismissSelection()
    }
    val editorBounds = remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val tapOutput: (Float, Float, Boolean) -> Unit = { x, w, outsideEditor ->
        // Tocar el editor deja actuar a la selección nativa. El primer toque
        // fuera solo descarta la selección, incluso en la mitad de Intro.
        if (outsideEditor && selectionGuard.onTapOutside(selectionActive())) {
            dismissSelection()
        } else if (RightTapEnter.dispatchTap(splitHalves, x, w, outsideEditor, scrolling, userDraggingList)) {
            onTapOutput(x, w, splitHalves && outsideEditor)
        }
    }
    val showPrediction = state.showHint && !state.password &&
        state.input.selection.collapsed && state.input.selection.end == state.input.text.length
    val ghost = remember(state.input.text, state.prediction, showPrediction) {
        SuggestionView.ghost(state.input.text, state.prediction, showPrediction)
    }

 // 1.3.0: margen lateral algo mayor en tablet y en 4K 32:9; 4 dp en el móvil (móvil grande incluido).
    val density0 = LocalDensity.current
    val windowWidthDp = with(density0) { LocalWindowInfo.current.containerSize.width.toDp().value }
    val side = TerminalLayout.sideMarginDp(windowWidthDp).dp
    Column(modifier.fillMaxSize().padding(horizontal = side)) {
        val measurer = rememberTextMeasurer(cacheSize = 2)
        val charWidthPx = remember(measurer, style) { measurer.measure("M", style).size.width.coerceAtLeast(1) }
 // avance real (fraccionario) de una celda, para que las columnas del pty coincidan con lo pintado.
        val advancePx = remember(measurer, style) {
            TerminalGrid.advance(measurer.measure("M".repeat(TerminalGrid.SAMPLE), style, softWrap = false).size.width)
        }
        val lineHeightPx = remember(measurer, style) { measurer.measure("M", style).size.height.coerceAtLeast(1) }
        val density = LocalDensity.current
        val hapticFb = androidx.compose.ui.platform.LocalHapticFeedback.current
        var outputHeightPx by remember { mutableIntStateOf(0) }
        var viewportWidthPx by remember { mutableIntStateOf(0) }
 // al limpiar, la salida se desvanece y sube un poco y, A LA VEZ, el prompt se desliza hacia
 // arriba hasta donde quedará tras vaciar (transición única, sin quedarse abajo). Todo en capa (draw
 // phase): el desplazamiento del prompt se calcula con la altura REAL de la salida, así que al vaciarse
 // de verdad vale 0 en el mismo fotograma, sin salto. Sin animar con `set anim off`.
        val clearAnim = LocalAnimationsEnabled.current
        val clearAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
        val clearShift = remember { androidx.compose.animation.core.Animatable(0f) }
        val clearSlide = remember { androidx.compose.animation.core.Animatable(0f) }
        LaunchedEffect(state.clearFading, clearAnim) {
            if (state.clearFading && clearAnim) {
                val spec = androidx.compose.animation.core.tween<Float>(
                    org.nivoshell.penguinshell.core.ClearFx.SLIDE_MS, easing = org.nivoshell.penguinshell.core.ClearFx.EASING,
                )
                launch { clearAlpha.animateTo(org.nivoshell.penguinshell.core.ClearFx.END_ALPHA, spec) }
                launch { clearSlide.animateTo(1f, spec) }
                clearShift.animateTo(-org.nivoshell.penguinshell.core.ClearFx.SHIFT_DP, spec)
            } else {
                clearAlpha.snapTo(1f)
                clearShift.snapTo(0f)
                clearSlide.snapTo(0f)
            }
        }
        val promptSlide = Modifier.graphicsLayer {
            val p = clearSlide.value
            if (p > 0f) translationY = -org.nivoshell.penguinshell.core.ClearFx.promptShiftPx(outputHeightPx, 0, p)
        }
 // Estilo Termux: la salida baja desde arriba y la línea de órdenes va justo detrás de la
 // última línea (con la pantalla llena, queda abajo, encima del teclado).
 // la zona de gestos es ESTA columna (weight + fillMaxSize), que llena el viewport
 // residual (pantalla menos teclado, teclas extra y el hueco inferior). Antes el pellizco
 // vivía en la caja interior con fill=false y solo recibía eventos en el wrap del contenido
 // (en el móvil, la esquina superior izquierda).
        Column(
            Modifier
                .weight(1f, fill = true)
                .fillMaxWidth()
                .fillMaxSize()
                .onSizeChanged { viewportWidthPx = it.width }
                .onPreviewKeyEvent { e ->
                    val code = e.nativeKeyEvent.keyCode
                    val up = code == android.view.KeyEvent.KEYCODE_PAGE_UP
                    if ((!up && code != android.view.KeyEvent.KEYCODE_PAGE_DOWN) ||
                        state.rawSession || state.vtScreen != null || state.password || state.search != null ||
                        e.isShiftPressed || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed
                    ) return@onPreviewKeyEvent false
                    if (e.type == KeyEventType.KeyDown) {
                        val info = listState.layoutInfo
                        val step = OutputMotion.pageStep(info.viewportEndOffset - info.viewportStartOffset, lineHeightPx, up)
                        if (step != 0f && (if (up) listState.canScrollBackward else listState.canScrollForward)) {
                            if (up) scrollAway()
                            listScope.launch { listState.scrollBy(step) }
                        }
                    }
                    true
                }
                .pinchToZoom(currentSize = { latestSize.value }, onZoom = { a.onZoom(it) }, onZoomEnd = { a.onZoomEnd() })
 // derecha = autocompletar, izquierda = borrar, en cualquier punto (pasada Initial).
 // Sin ajuste de línea y con salida más ancha que la pantalla se deja el desplazamiento horizontal.
                .horizontalLineSwipes(
                    enabled = state.vtScreen == null && !state.password && state.search == null &&
                        state.input.selection.collapsed && (state.wrap || state.maxLineChars * charWidthPx <= viewportWidthPx),
                    onAccept = { a.onAccept() },
                    onDelete = { a.onClearLine() },
                )
                .swipeVerticalHistory(
                    canScrollBackward = { false },
                    canScrollForward = { false },
                    onHistoryPrev = { a.onHistoryPrev() },
                    onHistoryNext = { a.onHistoryNext() },
                    pass = PointerEventPass.Main,
                    speed = state.swipeSpeed,
                    splitHalves = splitHalves,
                )
                .outputGestures(
                    onTap = tapOutput,
                    onMouseClick = {
                        if (state.vtScreen == null && !state.password) {
                            if (selectionActive()) dismissSelection()
                            runCatching { focusRequester.requestFocus() }
                        }
                    },
                    isOutput = { y -> RightTapEnter.outsideEditor(y, editorBounds.value) },
                    onDoubleTap = {
 // doble toque en la salida = al final y a seguirlo (nunca en pantalla completa).
 // `clear` sigue siendo solo la orden.
                        if (state.vtScreen == null) a.onJumpEnd()
                    },
                    onLongPress = { pos ->
 // un dedo mantenido sobre una línea de salida la copia. Sobre la línea de órdenes
 // pega (lo hace la propia línea) y en pantalla completa no hace nada.
                        if (OutputLongPress.target(pos.y, outputHeightPx.toFloat(), state.vtScreen != null) == OutputLongPress.Target.OUTPUT) {
                            BackgroundGestures.run(gestureLongPress, onClear = { a.onClear() }, onCopy = {
                                val y = pos.y.toInt()
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
                                hit?.let { state.lines.getOrNull(it.index) }?.let {
                                    if (state.haptic) hapticFb.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                    a.onCopyLine(it)
                                }
                            })
                        }
                    },
                    longPressEnabled = BackgroundGestures.longPressEnabled(gestureLongPress),
                    holdClearEnabled = org.nivoshell.penguinshell.core.HoldClear.enabled(state.vtScreen != null),
                    onHoldClear = { a.onHoldClear() },
                )
 // la paleta pasa a dos dedos mantenidos (también la orden `palette`).
                .twoFingerHold(enabled = state.vtScreen == null) { pos ->
                    if (state.haptic) hapticFb.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    val y = pos.y.toInt()
                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }
                    a.onPalette(hit?.let { state.lines.getOrNull(it.index) })
                },
        ) {
            val vt = state.vtScreen
 // pantalla completa (nano, less, htop): rejilla VT en lugar de la salida.
            if (vt != null) VtScreenView(
                screen = vt,
                version = state.screenVersion,
                theme = theme,
                style = style,
                onSize = { c, r -> a.onScreenSize(c, r) },
 // tocar la pantalla completa abre el teclado (antes no hacía nada).
                onTap = onTapFullScreen,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) else BoxWithConstraints(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .onSizeChanged { outputHeightPx = it.height }
                    .swipeVerticalHistory(
                        canScrollBackward = { listState.canScrollBackward },
                        canScrollForward = { listState.canScrollForward },
                        onHistoryPrev = { a.onHistoryPrev() },
                        onHistoryNext = { a.onHistoryNext() },
                        pass = PointerEventPass.Initial,
                        speed = state.swipeSpeed,
                        splitHalves = splitHalves,
                        onHistoryFinger = { down ->
                            historyScrollLock.set(down)
                            historyFingerDown = down
                            if (org.nivoshell.penguinshell.ui.components.HistorySwipeZone.shouldCancelFling(down, listState.isScrollInProgress)) {
                                listScope.launch { listState.scroll { } }
                            }
                        },
                    ),
            ) {
                val viewportPx = constraints.maxWidth
                LaunchedEffect(viewportPx, advancePx) {
                    TerminalMetrics.update(TerminalGrid.columns(viewportPx, advancePx))
                }
 // 2.0.0-alpha1: filas visibles para `resize` del pty (cambian con el teclado y al girar).
                val viewportH = if (constraints.hasBoundedHeight) constraints.maxHeight else 0
                LaunchedEffect(viewportH, lineHeightPx) {
                    if (viewportH > 0) TerminalMetrics.updateRows(viewportH / lineHeightPx)
                }
                val listModifier = if (state.wrap) {
                    Modifier.fillMaxWidth()
                } else {
                    val contentPx = maxOf(viewportPx, state.maxLineChars * charWidthPx + charWidthPx)
                    Modifier.width(with(density) { contentPx.toDp() })
                }
                val initialLastId = remember { state.lines.lastOrNull()?.id ?: -1L }
                val fadeBlock = if (LocalAnimationsEnabled.current) {
                    OutputMotion.latestFadeBlock(state.lines, initialLastId)
                } else 0L
                Box(
                    (if (state.wrap) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()))
                        .then(Modifier.nestedScroll(flingBlocker))
                        .graphicsLayer {
                            alpha = clearAlpha.value
                            translationY = clearShift.value * density.density
                        },
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = listModifier,
                        userScrollEnabled = org.nivoshell.penguinshell.ui.components.HistorySwipeZone.listScrollEnabled(historyFingerDown),
                    ) {
                        items(state.lines, key = { it.id }, contentType = { it.kind }) { line ->
                            val fadeIn = fadeBlock != 0L && line.blockId == fadeBlock
                            LineRow(line, theme, style, state.wrap, promptColor = state.promptColor, fadeIn = fadeIn)
                        }
                    }
                }
                if (state.toast != null) {
                    BasicText(
                        text = state.toast,
                        style = dimSmall,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }

 // sin fila de chips de sugerencias encima del prompt (las apps van con `apps`).
            if (state.confirm != null) {
                BasicText(
                    text = state.confirm,
                    style = style.copy(color = theme.prompt),
                    modifier = Modifier.then(promptSlide).fillMaxWidth().padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
 // «starting…», órdenes encoladas o instalación de paquetes, en una línea atenuada.
            if (linuxStatus != null) {
                BasicText(
                    text = linuxStatus,
                    style = style.copy(color = theme.dim),
                    maxLines = 1,
                    modifier = Modifier.then(promptSlide).fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (vt != null && rawInput != null) {
 // en pantalla completa la entrada es CRUDA (nada pasa por la línea del launcher).
                org.nivoshell.penguinshell.ui.linux.RawTerminalInput(
                    handle = rawInput,
                    onInput = { a.onRawInput(it) },
                    appCursor = { vt.appCursorKeys },
                )
            } else InputLine(
                state = state,
                theme = theme,
                style = style,
                focusRequester = focusRequester,
                actions = a,
                ghost = ghost,
                onFocusChange = onInputFocusChange,
                blinkCursor = blinkCursor,
                secretFocusTick = secretFocusTick,
 // 1.2.0: mientras se ejecuta una orden no se pinta el prompt; sale al terminar.
 // Se oculta sin quitarlo, para no perder el foco ni cerrar el teclado.
 // 2.0.0-alpha1: oculto tampoco lo lee TalkBack (el foco de entrada se mantiene).
 // en pantalla completa la línea sigue (foco y teclado) pero no se ve.
                modifier = Modifier
                    .onGloballyPositioned { editorBounds.value = it.boundsInParent() }
                    .then(promptSlide)
                    .alpha(if (state.running || vt != null) 0f else 1f)
                    .then(if (state.running || vt != null) Modifier.clearAndSetSemantics { } else Modifier),
            )
        }
 // fila de teclas extra sobre el teclado. solo si el teclado está visible
 // (ni un inset residual ni la pantalla completa por sí sola la muestran).
        val imeVisible = WindowInsets.isImeVisible
        if (org.nivoshell.penguinshell.core.BottomInsetPolicy.showExtraKeys(imeVisible)) {
            ExtraKeysRow(theme = theme, ctrlArmed = state.ctrlArmed, onKey = { key ->
                val selected = if (state.vtScreen == null && !state.rawSession && !state.password &&
                    state.search == null && !state.ctrlArmed
                ) PromptEditing.extraKey(state.input, key) else null
                if (selected == null) a.onExtraKey(key) else a.onInputChange(selected)
            }, tabs = state.tabBar)
        }
        BottomGap()
    }
}

/** hueco inferior mínimo y constante; no suma systemGestures ni un inset IME residual. */
@Composable
private fun BottomGap() {
    Spacer(Modifier.height(org.nivoshell.penguinshell.core.BottomInsetPolicy.gapDp().dp))
}


@Composable
private fun LineRow(line: TermLine, theme: TerminalTheme, style: TextStyle, wrap: Boolean, promptColor: String = "default", fadeIn: Boolean = false) {
    val color = when (line.kind) {
        LineKind.Error -> theme.error
        LineKind.System -> theme.dim
        else -> theme.foreground
    }
    val rowStyle = if (line.tight) {
        val base = if (color == style.color) style else style.copy(color = color)
        base.copy(lineHeight = (style.fontSize.value * 1.10f).sp)
    } else {
        if (color == style.color) style else style.copy(color = color)
    }
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    val text: AnnotatedString = remember(line, theme, promptColor) {
        val body = AnsiParser.parse(line.text, theme, color)
        val joined = if (line.prefix.isEmpty()) body
        else buildAnnotatedString {
            append(promptText(line.prefix, theme, promptColor))
            append(body)
        }
 // URLs http(s) pulsables (subrayado discreto; las abre el navegador del sistema).
        val urls = org.nivoshell.penguinshell.core.UrlSpans.find(joined.text)
        if (urls.isEmpty()) joined
        else buildAnnotatedString {
            append(joined)
            val linkStyle = androidx.compose.ui.text.TextLinkStyles(
                androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
            )
 // Sin navegador instalado, openUri lanza: se ignora en vez de cerrar la app.
            val open = androidx.compose.ui.text.LinkInteractionListener { a ->
                (a as? androidx.compose.ui.text.LinkAnnotation.Url)?.let { runCatching { uriHandler.openUri(it.url) } }
            }
            for (u in urls) addLink(androidx.compose.ui.text.LinkAnnotation.Url(u.url, linkStyle, open), u.start, u.end)
        }
    }
    // La salida del PTY y las líneas antiguas no necesitan una corutina de
    // animación ni una capa de dibujo por fila.
    val appearance = if (fadeIn) {
        val alpha = remember(line.id) { Animatable(0f) }
        LaunchedEffect(line.id) {
            alpha.animateTo(1f, tween(org.nivoshell.penguinshell.core.OutputFx.MS, easing = org.nivoshell.penguinshell.core.OutputFx.EASING))
        }
        Modifier.graphicsLayer {
            val a = alpha.value
            this.alpha = a
            if (a < 1f) translationY = org.nivoshell.penguinshell.core.OutputFx.riseDp(a) * density
        }
    } else Modifier
    BasicText(
        text = text,
        style = rowStyle,
        softWrap = wrap,
        modifier = Modifier.fillMaxWidth().then(appearance),
    )
}

/** ¿la terminal sigue el final? Sin estado de Compose: no provoca recomposiciones. */
internal class FollowBottom {
    var following: Boolean = true
    private var lastResume = -1

 /** true solo si [resumeTick] cambió desde la última vez (el primer valor no cuenta como volver). */
    fun onResume(resumeTick: Int): Boolean {
        val changed = lastResume != -1 && resumeTick != lastResume
        lastResume = resumeTick
        return changed
    }
}

/** hasta el final de la última línea, aunque sea más alta que la vista (línea larga ajustada). */
internal suspend fun LazyListState.scrollToEnd(size: Int) {
    if (size <= 0) return
    // Un desplazamiento manual puede cancelar scrollToItem/scrollBy. Aislar
    // esa cancelación para que no se pierda el observador de salida futura.
    coroutineScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            val before = layoutInfo
            val tail = before.visibleItemsInfo.lastOrNull()
            if (tail == null || tail.index != size - 1 ||
                (tail.offset + tail.size < before.viewportEndOffset && canScrollBackward)
            ) {
                scrollToItem(size - 1)
            }
            // Una línea larga puede ocupar varias pantallas. Si ya era visible,
            // desplazar solo lo que sobresale en lugar de volver a su comienzo.
            repeat(2) {
                val info = layoutInfo
                val last = info.visibleItemsInfo.lastOrNull() ?: return@launch
                val overflow = last.offset + last.size - info.viewportEndOffset
                if (overflow <= 0) return@launch
                scrollBy(overflow.toFloat())
            }
        }
    }
}
