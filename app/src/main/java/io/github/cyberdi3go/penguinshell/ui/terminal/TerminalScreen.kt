/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import io.github.cyberdi3go.penguinshell.ui.linux.VtScreenView
import io.github.cyberdi3go.penguinshell.ui.components.BackgroundGestures
import androidx.core.graphics.scale
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.ui.LineKind
import io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled
import io.github.cyberdi3go.penguinshell.ui.OUTPUT_FADE_MS
import io.github.cyberdi3go.penguinshell.ui.TermLine
import io.github.cyberdi3go.penguinshell.ui.TerminalViewModel
import io.github.cyberdi3go.penguinshell.ui.ansi.AnsiParser
import io.github.cyberdi3go.penguinshell.ui.components.TermFont
import io.github.cyberdi3go.penguinshell.ui.components.outputGestures
import io.github.cyberdi3go.penguinshell.ui.components.pinchToZoom
import io.github.cyberdi3go.penguinshell.ui.components.horizontalLineSwipes
import io.github.cyberdi3go.penguinshell.ui.components.OutputLongPress
import io.github.cyberdi3go.penguinshell.ui.components.twoFingerHold
import io.github.cyberdi3go.penguinshell.ui.components.swipeVerticalHistory
import io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val header = if (settings.showHeader) headerText(vm, settings) else null
    var inputFocused by remember { mutableStateOf(false) }
    val hideKeyboard = {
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
        io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.showExtraKeys(WindowInsets.isImeVisible),
    )
    var secretFocusTick by remember { mutableStateOf(0) }
    var openJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
 // en pantalla completa la entrada va por una vista cruda propia (RawInputView).
    val rawInput = remember { io.github.cyberdi3go.penguinshell.ui.linux.RawInputHandle() }
    val inFullScreen = vm.vtScreen != null
    val openKeyboard: () -> Unit = open@{
        if (vm.vtScreen != null && !vm.linuxPassword) {
            openJob?.cancel()
            rawInput.show()
            return@open
        }
 // Con la contraseña de Linux pendiente, el toque enfoca su campo propio (SecretField).
        if (vm.linuxPassword) {
            secretFocusTick++
            return@open
        }
        openJob?.cancel()
        openJob = kbScope.launch {
            if (SoftKeyboardPolicy.openSteps(inputFocused) == SoftKeyboardPolicy.OpenStep.FocusThenShow) {
                runCatching { focusRequester.requestFocus() }
 // El IME no acepta show() hasta que la sesión de entrada existe: un frame después.
                androidx.compose.runtime.withFrameNanos { }
            }
            keyboard?.show()
            delay(SoftKeyboardPolicy.SHOW_RETRY_MS)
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
    val terminalOnTop = vm.screen == io.github.cyberdi3go.penguinshell.ui.Screen.Terminal
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var resumeTick by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++
 // guarda scrollback y cwd (privado, fuera del backup) al pasar a segundo plano.
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) runCatching { vm.onBackground() }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    val keyboardAuto = vm.settings.collectAsState().value.keyboardAuto
    val linuxShell = remember { runCatching { io.github.cyberdi3go.penguinshell.ui.AppDependencies.linuxProvider.shellState }.getOrNull() }
    val linuxStatus = linuxShell?.collectAsState()?.value?.let { io.github.cyberdi3go.penguinshell.ui.linux.LinuxStatusLine.text(it) }
    LaunchedEffect(windowFocused, terminalOnTop, resumeTick, keyboardAuto) {
        val allowed = SoftKeyboardPolicy.autoOpenAllowed(
            event = SoftKeyboardPolicy.AutoEvent.Resume,
            terminalOnTop = terminalOnTop,
            windowFocused = windowFocused,
            passwordPending = vm.linuxPassword,
            keyboardAuto = keyboardAuto,
        )
        if (allowed) {
            delay(SoftKeyboardPolicy.AUTO_OPEN_DELAY_MS)
            openKeyboard()
        }
    }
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
    val imeBottom = io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.effectiveImeBottom(
        WindowInsets.isImeVisible, WindowInsets.ime.getBottom(LocalDensity.current),
    )
    val screenH = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    LaunchedEffect(imeBottom, resumeTick, inFullScreen, screenH) {
 // solo VOLVER a la app fuerza seguir el final; teclado, giro o pantalla completa respetan
 // que el usuario esté leyendo arriba.
        if (follow.onResume(resumeTick)) follow.following = true
        if (!inFullScreen && follow.following && vm.lines.isNotEmpty()) {
 // esperar al layout del fotograma con los insets nuevos y anclar con el viewport real.
            androidx.compose.runtime.withFrameNanos { }
            listState.scrollToEnd(vm.lines.size)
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
            io.github.cyberdi3go.penguinshell.core.BottomPin.Snapshot(
                total = li.totalItemsCount,
                lastVisibleIndex = last?.index ?: -1,
                lastOffset = last?.offset ?: 0,
                lastSize = last?.size ?: 0,
                viewportEnd = li.viewportEndOffset,
                scrolling = listState.isScrollInProgress,
                canScrollBackward = listState.canScrollBackward,
            )
        }.collect { s ->
            if (io.github.cyberdi3go.penguinshell.core.BottomPin.needsPin(follow.following, inFullScreenNow, s)) {
                listState.scrollToEnd(s.total)
            }
        }
    }

    BackHandler(enabled = inputFocused && SoftKeyboardPolicy.shouldDismissOnBack()) {
        hideKeyboard()
    }
 // en pantalla completa «Atrás» es la salida de emergencia (^C → SIGTERM → SIGKILL al grupo
 // en primer plano). Va después del anterior: es el que gana. Si hay un panel o una búsqueda, los
 // cierra primero (este BackHandler tapa el de TerminalApp).
    BackHandler(enabled = inFullScreen) {
        when (io.github.cyberdi3go.penguinshell.ui.linux.AltBackPolicy.decide(vm.search != null, vm.screen == io.github.cyberdi3go.penguinshell.ui.Screen.Terminal)) {
            io.github.cyberdi3go.penguinshell.ui.linux.AltBackPolicy.Target.SEARCH -> vm.cancelSearch()
            io.github.cyberdi3go.penguinshell.ui.linux.AltBackPolicy.Target.PANEL -> vm.closePanels()
            io.github.cyberdi3go.penguinshell.ui.linux.AltBackPolicy.Target.EMERGENCY -> vm.onAltBack()
        }
    }

    val captureLayer = rememberGraphicsLayer()

 // el prompt sale de UN solo sitio (PromptSource) y nunca va al scrollback.
    val resolvedPrompt = io.github.cyberdi3go.penguinshell.ui.currentPromptOf(vm)
 // pestañas («+», «n/N», «×» en la fila de teclas extra; solo con Linux).
    val tabBar = if (vm.tabsEnabled()) io.github.cyberdi3go.penguinshell.ui.terminal.TabBar(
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
        header = header,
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
        exitCode = if (vm.linuxActive) io.github.cyberdi3go.penguinshell.ui.AppDependencies.linuxPromptState?.lastExit else vm.promptExit,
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
        tabBar = tabBar,
    )
    val tab = vm.tabs.current
    if (tab != null) {
        io.github.cyberdi3go.penguinshell.ui.tabs.TabScreen(
            tab = tab,
            controller = vm.tabs,
            tabBar = tabBar!!,
            theme = theme,
            fontSizeSp = fontSizeSp,
            rawInput = rawInput,
            modifier = modifier,
 // pulsación larga = copiar la fila (si `gesture-hold` es copy), como en la pestaña 1.
            onCopyRow = if (settings.gestureLongPress == "copy") { t -> vm.copyLine(io.github.cyberdi3go.penguinshell.ui.TermLine(0L, t, io.github.cyberdi3go.penguinshell.ui.LineKind.Output)) } else null,
        )
        return
    }
    TerminalContent(
        state = state,
        theme = theme,
        fontSizeSp = fontSizeSp,
        actions = actions.copy(
            onInputChange = { vm.onInputChange(it) },
        ),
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
            if (!full && RightTapEnter.shouldExecute(split, x, width, vm.input.text.isBlank(), vm.awaitingCommandPrompt())) {
                vm.onEnter()
            }
        },
        onDismissKeyboard = { split ->
            if (SoftKeyboardPolicy.shouldDismissOnScroll(split)) hideKeyboard()
        },
        captureLayer = captureLayer,
        modifier = modifier,
        gestureDoubleTap = settings.gestureDoubleTap,
        gestureLongPress = settings.gestureLongPress,
    )
}

@Composable
private fun headerText(vm: TerminalViewModel, settings: TerminalSettings): String? {
    val context = LocalContext.current
    val status by vm.headerStatus.collectAsStateWithLifecycle()
    val time by produceState(initialValue = formatNow(context), context) {
        while (true) {
            value = formatNow(context)
            val now = System.currentTimeMillis()
            delay(60_000 - now % 60_000 + 20)
        }
    }
    val parts = buildList {
        if (settings.showClock) add(time)
        val pct = status.batteryPercent
        if (settings.showBattery && pct != null) add("$pct %" + if (status.charging) " +" else "")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString("  ·  ")
}

private fun formatNow(context: android.content.Context): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return android.text.format.DateFormat.format(pattern, java.util.Date()).toString()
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
    rawInput: io.github.cyberdi3go.penguinshell.ui.linux.RawInputHandle? = null,
    secretFocusTick: Int = 0,
    linuxStatus: String? = null,
    onTapOutput: (x: Float, width: Float, splitHalves: Boolean) -> Unit = { _, _, _ -> },
    onTapFullScreen: () -> Unit = {},
    onDismissKeyboard: (splitHalves: Boolean) -> Unit = {},
    captureLayer: GraphicsLayer? = null,
    blinkCursor: Boolean = true,
    gestureDoubleTap: String = "none",
    gestureLongPress: String = "copy",
) {
    val style = remember(fontSizeSp, theme) { terminalTextStyle(theme, fontSizeSp) }
    val dimSmall = remember(theme) { TextStyle(color = theme.dim, fontFamily = TermFont, fontSize = 13.sp) }
    val a by rememberUpdatedState(actions)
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
    val splitHalves = io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone.splitFor(winSize.width, winSize.height)
    val scrolling = listState.isScrollInProgress
 // con un dedo en la mitad de historial la lista no se desplaza ni hace fling.
    var historyFingerDown by remember { mutableStateOf(false) }
    val historyScrollLock = remember { io.github.cyberdi3go.penguinshell.ui.components.HistoryScrollLock() }
    val listScope = rememberCoroutineScope()
    val flingBlocker = remember(historyScrollLock) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): Offset =
                if (historyScrollLock.locked) available else Offset.Zero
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
    val tapOutput = { x: Float, w: Float ->
        if (selectionGuard.onTapOutside(selectionActive())) dismissSelection()
        onTapOutput(x, w, splitHalves)
    }
    val ghost = remember(state.input.text, state.prediction, state.password) {
        if (state.password) "" else SuggestionView.ghost(state.input.text, state.prediction)
    }

 // 1.3.0: margen lateral algo mayor en tablet y en 4K 32:9; 4 dp en el móvil (móvil grande incluido).
    val density0 = LocalDensity.current
    val windowWidthDp = with(density0) { LocalWindowInfo.current.containerSize.width.toDp().value }
    val side = TerminalLayout.sideMarginDp(windowWidthDp).dp
    Column(modifier.fillMaxSize().padding(horizontal = side)) {
 // nada arriba (ni «● Linux», ni «net on/off», ni cabecera hora/batería).

        val measurer = rememberTextMeasurer(cacheSize = 2)
        val charWidthPx = remember(style) { measurer.measure("M", style).size.width.coerceAtLeast(1) }
 // avance real (fraccionario) de una celda, para que las columnas del pty coincidan con lo pintado.
        val advancePx = remember(style) {
            TerminalGrid.advance(measurer.measure("M".repeat(TerminalGrid.SAMPLE), style, softWrap = false).size.width)
        }
        val lineHeightPx = remember(style) { measurer.measure("M", style).size.height.coerceAtLeast(1) }
        val density = LocalDensity.current
        val hapticFb = androidx.compose.ui.platform.LocalHapticFeedback.current
        val captureBg = theme.background
        var outputHeightPx by remember { mutableIntStateOf(0) }
        val viewportWidthPx = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * density.density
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
                    io.github.cyberdi3go.penguinshell.core.ClearFx.SLIDE_MS, easing = io.github.cyberdi3go.penguinshell.core.ClearFx.EASING,
                )
                launch { clearAlpha.animateTo(io.github.cyberdi3go.penguinshell.core.ClearFx.END_ALPHA, spec) }
                launch { clearSlide.animateTo(1f, spec) }
                clearShift.animateTo(-io.github.cyberdi3go.penguinshell.core.ClearFx.SHIFT_DP, spec)
            } else {
                clearAlpha.snapTo(1f)
                clearShift.snapTo(0f)
                clearSlide.snapTo(0f)
            }
        }
        val emptyOutputPx = with(LocalDensity.current) { (if (state.header != null) 4.dp else 0.dp).roundToPx() }
        val promptSlide = Modifier.graphicsLayer {
            val p = clearSlide.value
            if (p > 0f) translationY = -io.github.cyberdi3go.penguinshell.core.ClearFx.promptShiftPx(outputHeightPx, emptyOutputPx, p)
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
                .pinchToZoom(currentSize = { fontSizeSp }, onZoom = { a.onZoom(it) }, onZoomEnd = { a.onZoomEnd() })
 // derecha = autocompletar, izquierda = borrar, en cualquier punto (pasada Initial).
 // Sin ajuste de línea y con salida más ancha que la pantalla se deja el desplazamiento horizontal.
                .horizontalLineSwipes(
                    enabled = state.vtScreen == null && (state.wrap || state.maxLineChars * charWidthPx <= viewportWidthPx),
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
                    holdClearEnabled = io.github.cyberdi3go.penguinshell.core.HoldClear.enabled(state.vtScreen != null),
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
                            if (io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone.shouldCancelFling(down, listState.isScrollInProgress)) {
                                listScope.launch { listState.scroll { } }
                            }
                        },
                    )
                    .then(
                        if (captureLayer == null) Modifier
                        else Modifier.drawWithContent {
                            captureLayer.record {
                                drawRect(captureBg)
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(captureLayer)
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
                val anim = LocalAnimationsEnabled.current
                val initialIds = remember { state.lines.map { it.id }.toHashSet() }
                val blockSizes = remember(state.lines) { state.lines.groupingBy { it.blockId }.eachCount() }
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
                        userScrollEnabled = io.github.cyberdi3go.penguinshell.ui.components.HistorySwipeZone.listScrollEnabled(historyFingerDown),
                        contentPadding = PaddingValues(top = if (state.header != null) 4.dp else 0.dp),
                    ) {
                        items(state.lines, key = { it.id }, contentType = { it.kind }) { line ->
                            val fadeIn = anim &&
                                line.id !in initialIds &&
                                line.blockId != 0L &&
                                (blockSizes[line.blockId] ?: 0) <= 200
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
                io.github.cyberdi3go.penguinshell.ui.linux.RawTerminalInput(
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
                    .then(promptSlide)
                    .alpha(if (state.running || vt != null) 0f else 1f)
                    .then(if (state.running || vt != null) Modifier.clearAndSetSemantics { } else Modifier),
            )
        }
 // fila de teclas extra sobre el teclado. solo si el teclado está visible
 // (ni un inset residual ni la pantalla completa por sí sola la muestran).
        val imeVisible = WindowInsets.isImeVisible
        if (io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.showExtraKeys(imeVisible)) {
            ExtraKeysRow(theme = theme, ctrlArmed = state.ctrlArmed, onKey = { a.onExtraKey(it) }, tabs = state.tabBar)
        }
 // sin fila de teclas extra ni sugerencias flotantes; todo va por gestos en la línea.
        BottomGap()
    }
}

/** hueco inferior mínimo y constante; no suma systemGestures ni un inset IME residual. */
@Composable
private fun BottomGap() {
    Spacer(Modifier.height(io.github.cyberdi3go.penguinshell.core.BottomInsetPolicy.gapDp().dp))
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
        val urls = io.github.cyberdi3go.penguinshell.core.UrlSpans.find(joined.text)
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
    val alpha = remember(line.id) { Animatable(if (fadeIn) 0f else 1f) }
    LaunchedEffect(line.id, fadeIn) {
 // micro-fundido con desaceleración (y una subida mínima, abajo): la salida nueva «se posa».
        if (fadeIn && alpha.value < 1f) alpha.animateTo(1f, tween(io.github.cyberdi3go.penguinshell.core.OutputFx.MS, easing = io.github.cyberdi3go.penguinshell.core.OutputFx.EASING))
        else if (alpha.value < 1f) alpha.snapTo(1f)
    }
    BasicText(
        text = text,
        style = rowStyle,
        softWrap = wrap,
        modifier = Modifier.fillMaxWidth().graphicsLayer {
            val a = alpha.value
            this.alpha = a
            if (a < 1f) translationY = io.github.cyberdi3go.penguinshell.core.OutputFx.riseDp(a) * density
        },
    )
}

/** Máximo de píxeles por lado de la captura (evita OutOfMemory en pantallas enormes). */
private const val MAX_CAPTURE_SIDE = 2560

private suspend fun captureToBitmap(layer: GraphicsLayer): Pair<Bitmap?, String?> {
    return try {
        val hw = layer.toImageBitmap().asAndroidBitmap()
        if (hw.width <= 0 || hw.height <= 0) return null to "empty screen"
        val soft = withContext(Dispatchers.Default) {
            val copy: Bitmap = hw.copy(Bitmap.Config.ARGB_8888, false)
                ?: return@withContext null
            val maxSide = maxOf(copy.width, copy.height)
            if (maxSide <= MAX_CAPTURE_SIDE) {
                copy
            } else {
                val f = MAX_CAPTURE_SIDE.toFloat() / maxSide
                copy.scale((copy.width * f).toInt().coerceAtLeast(1), (copy.height * f).toInt().coerceAtLeast(1), true)
                    .also { if (it !== copy) copy.recycle() }
            }
        }
        if (soft == null) null to "could not copy image" else soft to null
    } catch (e: OutOfMemoryError) {
        null to "out of memory"
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (t: Throwable) {
        null to "could not copy"
    }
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
    scrollToItem(size - 1)
 // segunda pasada tras el layout (la línea puede ser más alta que la vista o haber cambiado).
    repeat(2) {
        val info = layoutInfo
        val last = info.visibleItemsInfo.lastOrNull() ?: return
        val overflow = last.offset + last.size - info.viewportEndOffset
        if (overflow <= 0) return
        scrollBy(overflow.toFloat())
    }
}
