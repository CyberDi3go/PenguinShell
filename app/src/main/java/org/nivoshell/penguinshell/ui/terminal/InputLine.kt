/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.terminal

import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.password
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.R
import org.nivoshell.penguinshell.ui.linux.SessionKeys
import org.nivoshell.penguinshell.ui.linux.SessionSentinel
import org.nivoshell.penguinshell.ui.theme.TerminalTheme
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.em

/**
 * El indicador y el editor se miden una vez. Cambiar el zoom o el ancho no
 * sustituye el campo activo ni reinicia la conexión con el teclado.
 */
@Composable
private fun CommandRow(
    modifier: Modifier,
    inputRoomPx: Int,
    lineHeightPx: Int,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { children, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        // Reservar una línea para escribir si el directorio es largo. Solo hay que
        // consultar el ancho intrínseco si queda una única fila sobre el teclado.
        val limit = PromptPlacement.heightLimit(loose.maxHeight, lineHeightPx)
        val shareLastRow = limit < lineHeightPx && PromptPlacement.fits(
            loose.maxWidth, children[0].maxIntrinsicWidth(lineHeightPx), inputRoomPx,
        )
        val prompt = children[0].measure(if (shareLastRow) loose else loose.copy(maxHeight = limit))
        val inline = PromptPlacement.fits(loose.maxWidth, prompt.width, inputRoomPx)
        val x = if (inline) prompt.width else 0
        val y = if (inline) 0 else prompt.height
        val editor = children[1].measure(loose.offset(horizontal = -x, vertical = -y))
        val width = constraints.constrainWidth(maxOf(prompt.width, x + editor.width))
        val height = constraints.constrainHeight(maxOf(prompt.height, y + editor.height))
        layout(width, height) {
            prompt.placeRelative(0, 0)
            editor.placeRelative(x, y)
        }
    }
}

/**
 * Línea de órdenes con sugerencia tenue y cursor de bloque.
 * Con la línea vacía solo se ven el prompt y el cursor (sin pista).
 *
 * Gestos SOLO dentro de la franja de esta línea (que nunca queda en los bordes del sistema),
 * clasificados por [LineGestureTracker] (sin fila de teclas extra):
 * tocar el texto mueve el cursor, deslizar a la derecha completa la orden,
 * a la izquierda la borra y hacia arriba o abajo recorre el historial.
 */
@Composable
fun InputLine(
    state: TerminalUiState,
    theme: TerminalTheme,
    style: TextStyle,
    focusRequester: FocusRequester,
    actions: TerminalActions,
    ghost: String,
    modifier: Modifier = Modifier,
    blinkCursor: Boolean = true,
    onFocusChange: (Boolean) -> Unit = {},
    secretFocusTick: Int = 0,
) = PrivateIme {
    InputLineBody(state, theme, style, focusRequester, actions, ghost, modifier, blinkCursor, onFocusChange, secretFocusTick)
}

@Composable
private fun InputLineBody(
    state: TerminalUiState,
    theme: TerminalTheme,
    style: TextStyle,
    focusRequester: FocusRequester,
    actions: TerminalActions,
    ghost: String,
    modifier: Modifier,
    blinkCursor: Boolean,
    onFocusChange: (Boolean) -> Unit,
    secretFocusTick: Int,
) {
    val searching = state.search != null
    // La búsqueda sustituye el editor y al cerrarla se pierde el foco físico.
    // Recuperarlo tras Tab/Esc, sin pedirlo al crear la terminal.
    var wasSearching by remember { mutableStateOf(false) }
    LaunchedEffect(searching) {
        if (searching || (wasSearching && !state.password && !state.running)) {
            runCatching { focusRequester.requestFocus() }
        }
        wasSearching = searching
    }
    if (searching) {
        SearchLine(state, theme, style, focusRequester, actions, modifier, onFocusChange)
        return
    }
    val a by rememberUpdatedState(actions)
    var focused by remember { mutableStateOf(false) }
    val reportFocus by rememberUpdatedState(onFocusChange)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var editorHeight by remember { mutableIntStateOf(0) }
    // Al desplazarse un comando largo, solo el editor conoce la traslación
    // interna. Usar su cursor evita dibujar el bloque fuera del área visible.
    val useEditorCursor by remember {
        derivedStateOf { editorHeight > 0 && (layout?.size?.height ?: 0) > editorHeight }
    }
    val measurer = rememberTextMeasurer(cacheSize = 1)
    // Medir juntas una celda de texto y otra de cursor evita redondearlas dos veces.
    val inputRoom = remember(measurer, style) { measurer.measure("MM", style, softWrap = false).size }
    val charWidth = (inputRoom.width / 2f).coerceAtLeast(1f)
 // parpadeo con fundido suave (curva, no encendido/apagado) y leído SOLO en la fase de dibujo:
 // el estado no se lee al componer, así que el parpadeo no recompone la línea en cada fotograma.
    val blinkState: androidx.compose.runtime.State<Float> = if (
        blinkCursor && focused && state.input.selection.collapsed && !useEditorCursor &&
        !state.running && state.vtScreen == null && org.nivoshell.penguinshell.ui.LocalAnimationsEnabled.current
    ) {
        val transition = rememberInfiniteTransition(label = "cursor")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                keyframes {
                    durationMillis = org.nivoshell.penguinshell.core.CursorBlink.PERIOD_MS
                    1f at 0
                    1f at org.nivoshell.penguinshell.core.CursorBlink.HOLD_ON_MS using org.nivoshell.penguinshell.core.CursorBlink.FADE
                    0f at org.nivoshell.penguinshell.core.CursorBlink.OFF_AT_MS
                    0f at org.nivoshell.penguinshell.core.CursorBlink.HOLD_OFF_MS using org.nivoshell.penguinshell.core.CursorBlink.FADE
                    1f at org.nivoshell.penguinshell.core.CursorBlink.PERIOD_MS
                },
            ),
            label = "blink",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    val prevLabel = stringResource(R.string.history_prev)
    val nextLabel = stringResource(R.string.history_next)
    val inputLabel = stringResource(R.string.input_desc)
    val acceptLabel = stringResource(R.string.tab_desc)
    val deleteWordLabel = stringResource(R.string.delete_word_desc)
    val paletteLabel = stringResource(R.string.palette_desc)
    val settingsLabel = stringResource(R.string.settings_open_desc)
    val searchLabel = stringResource(R.string.search_desc)
    val panicLabel = stringResource(R.string.panic_desc)
    val clearLabel = stringResource(R.string.clear_desc)
    val ctrlLabel = stringResource(R.string.extra_key_ctrl)
    val ctrlArmedLabel = stringResource(R.string.ctrl_armed)
    val haptic = LocalHapticFeedback.current
    val st by rememberUpdatedState(state)
    val ghostColor = theme.suggestion
    val text = state.input.text
 // la línea se tiñe según LineRouter (launcher, Linux o desconocido).
    val routeStyle = when (state.routeTarget) {
        org.nivoshell.penguinshell.core.LineRouter.Target.LAUNCHER -> style
        org.nivoshell.penguinshell.core.LineRouter.Target.LINUX -> style.copy(color = theme.prompt)
        org.nivoshell.penguinshell.core.LineRouter.Target.APP -> style
        org.nivoshell.penguinshell.core.LineRouter.Target.UNKNOWN,
        org.nivoshell.penguinshell.core.LineRouter.Target.NO_LINUX -> style.copy(color = theme.suggestion)
    }
 // contraseña (eco apagado en la sesión Linux): puntos y sin predicción.
    val password = state.password
 // lo autocompletado entra con un velo que se desvanece (fase de dibujo, sin recomponer). Sin animar
 // con `set anim off` o con las animaciones del sistema apagadas.
    val fxAnim = org.nivoshell.penguinshell.ui.LocalAnimationsEnabled.current
    val acceptVeil = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(state.acceptTick, fxAnim) {
 // si se apagan las animaciones a mitad, el velo no se queda.
        if (!fxAnim) { acceptVeil.snapTo(0f); return@LaunchedEffect }
        if (state.acceptTick == 0) return@LaunchedEffect
 // acceptVeil = 1 - progreso. Barrido de izquierda a derecha + fundido, curva enfática.
        acceptVeil.snapTo(1f)
        acceptVeil.animateTo(
            0f,
            androidx.compose.animation.core.tween(
                org.nivoshell.penguinshell.core.AcceptFx.durationMs(true),
                easing = org.nivoshell.penguinshell.core.AcceptFx.EASING,
            ),
        )
    }
    val transformation = remember(ghost, ghostColor, password) {
        if (password) PasswordVisualTransformation() else GhostTransformation(ghost, ghostColor)
    }
    // El centinela solo hace falta cuando un programa lee Retroceso en crudo.
    // En el prompt local, seleccionar y copiar toda la orden debe dar el texto exacto.
    val sessionMode = state.rawSession
 // En pantalla completa el campo está oculto: sin VisualTransformation, el IME ve el
 // centinela (NBSP) y el Retroceso lo borra; si se oculta al IME, no manda nada.
    val hideLine = state.running || state.vtScreen != null
    val fieldValue = if (sessionMode) wrapSentinel(state.input) else state.input
    val fieldTransformation = remember(sessionMode, hideLine, transformation) {
        if (sessionMode && !hideLine) SentinelTransformation(transformation) else transformation
    }

 // rebote en el tope del historial (nada con `set anim off`).
    val bounce = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(state.edgeBounce) {
        if (state.edgeBounce == 0 || !fxAnim) return@LaunchedEffect
        bounce.snapTo(org.nivoshell.penguinshell.core.LineFx.bounceDp(state.edgeBounceUp, true))
        bounce.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 900f))
    }
    CommandRow(
        inputRoomPx = inputRoom.width,
        lineHeightPx = inputRoom.height,
        modifier = modifier
            .graphicsLayer {
                translationY = bounce.value * density
            }
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(top = 2.dp, bottom = 8.dp)
            .pointerInput(charWidth, password, hideLine, sessionMode) {
                if (password || hideLine) return@pointerInput
                val threshold = 32.dp.toPx()
                val holdMs = viewConfiguration.longPressTimeoutMillis
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Dejar que BasicTextField controle el ratón, el lápiz y los tiradores.
                    val initial = st.input
                    if (down.type != PointerType.Touch || !initial.selection.collapsed) return@awaitEachGesture
                    val tracker = LineGestureTracker(
                        thresholdPx = threshold,
                        curve = org.nivoshell.penguinshell.ui.components.VerticalStepCurve.of(st.swipeSpeed, density),
                        charWidthPx = charWidth,
 // izquierda/derecha sobre la línea = borrar/autocompletar también encima del texto
 // (antes arrastrar sobre lo escrito movía el cursor y el borrar «no iba»). El cursor se
 // mueve tocando el texto.
                        startsOnText = false,
                    )
                    val velocity = VelocityTracker()
                    velocity.addPosition(down.uptimeMillis, down.position)
                    var pastePending = false
                    fun run(steps: List<LineStep>) = steps.forEach { step ->
                        when (step) {
                            LineStep.Tab -> a.onAccept()
                            LineStep.DeleteWord -> a.onClearLine()
                            LineStep.HistoryPrev -> a.onHistoryPrev()
                            LineStep.HistoryNext -> a.onHistoryNext()
                            is LineStep.Cursor -> a.onMoveCursor(step.delta)
                            LineStep.ToggleCtrl -> {
                                pastePending = !st.rawSession
                                if (pastePending && st.haptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }
                    var held = false
                    var moved = false
                    while (true) {
                        val ev = if (!held && !moved && !tracker.claimed) {
                            // El temblor de un dedo quieto no reinicia el temporizador.
                            val remaining = holdMs - (android.os.SystemClock.uptimeMillis() - down.uptimeMillis)
                            withTimeoutOrNull(remaining.coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Initial) }
                        } else {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                        if (ev == null) {
                            held = true
                            run(tracker.onHold())
                            continue
                        }
                        if (org.nivoshell.penguinshell.core.HoldClear.isCancelAction(ev.motionEvent?.actionMasked)) break
                        val c = ev.changes.singleOrNull()?.takeIf { it.id == down.id } ?: break
                        if (c.isConsumed) break
                        if ((c.position - down.position).getDistance() > slop) moved = true
                        // Tras una pulsación larga, arrastrar es seleccionar. No pegar
                        // aunque el dedo vuelva al punto inicial antes de soltarse.
                        if (moved && held) break
                        velocity.addPosition(c.uptimeMillis, c.position)
                        if (!c.pressed) {
                            val elapsed = c.uptimeMillis - down.uptimeMillis
                            val current = st.input
                            if (pastePending && current.text == initial.text &&
                                org.nivoshell.penguinshell.core.HoldClear.onRelease(
                                    elapsed, holdMs, longPressEnabled = true, multi = false, moved = moved,
                                ) == org.nivoshell.penguinshell.core.HoldClear.Release.LONG_PRESS
                            ) {
                                // El editor puede haber seleccionado una palabra al vencer
                                // el plazo. Restablecer el cursor ANTES de insertar, nunca
                                // reescribir el valor anterior después de pegar.
                                if (current.selection != initial.selection) {
                                    a.onInputChange(current.copy(selection = initial.selection, composition = null))
                                }
                                a.onPaste()
                            }
                            run(tracker.onUp(velocity.calculateVelocity().x))
                            if (tracker.claimed) c.consume()
                            break
                        }
                        val d = c.position - c.previousPosition
                        run(tracker.onMove(d.x, d.y, c.uptimeMillis))
                        if (tracker.claimed) c.consume()
                    }
                }
            }
            .semantics(mergeDescendants = false) {
                customActions = listOf(
                    CustomAccessibilityAction(panicLabel) { a.onPanic(); true },
                    CustomAccessibilityAction(paletteLabel) { a.onPalette(null); true },
                    CustomAccessibilityAction(settingsLabel) { a.onSettings(); true },
                    CustomAccessibilityAction(acceptLabel) { a.onAccept(); true },
                    CustomAccessibilityAction(deleteWordLabel) { a.onClearLine(); true },
                    CustomAccessibilityAction(prevLabel) { a.onHistoryPrev(); true },
                    CustomAccessibilityAction(nextLabel) { a.onHistoryNext(); true },
                    CustomAccessibilityAction(ctrlLabel) { a.onToggleCtrl(); true },
                    CustomAccessibilityAction(clearLabel) { a.onClear(); true },
                    CustomAccessibilityAction(searchLabel) { a.onSearchStart(); true },
                )
            },
    ) {
        BasicText(
            text = remember(state.prompt, theme, state.promptColor, state.promptPlain, state.exitCode) {
 // prompt único con colores; solo la línea en curso de una orden de Linux va sin ellos.
                val base = if (state.promptPlain) androidx.compose.ui.text.AnnotatedString(state.prompt) else promptText(state.prompt, theme, state.promptColor)
 // sin números. Si la última orden falló, solo el símbolo `$`/`#` en el color de error.
 // rojo suave legible en todos los temas (Carbon incluido): theme.promptFail.
                val sym = ExitCodeFormat.symbolIndex(base.text)
                if (!ExitCodeFormat.failed(state.exitCode) || state.promptPlain || sym < 0) base
                else androidx.compose.ui.text.buildAnnotatedString {
                    append(base)
                    addStyle(androidx.compose.ui.text.SpanStyle(color = theme.promptFail), sym, sym + 1)
                }
            },
            style = style,
        )
        Box(Modifier.fillMaxWidth()) {
            val confirm = state.confirm
            if (text.isEmpty() && confirm != null) {
                BasicText(
                    text = stringResource(R.string.confirm_hint),
                    style = style.copy(color = theme.dim),
                    maxLines = 2,
                )
            }
            if (password) {
 // EditText de la plataforma: la contraseña nunca pasa a String,
 // sin predicción, historial, aprendizaje del teclado, autofill ni portapapeles.
                org.nivoshell.penguinshell.ui.linux.SecretField(
                    textColor = style.color,
                    textSizeSp = style.fontSize.value,
                    modifier = Modifier.fillMaxWidth(),
                    description = PASSWORD_INPUT_LABEL,
                    requestFocus = SoftKeyboardPolicy.passwordMayRequestFocus(
                        flowActive = true,
                        userTappedOrDialogRequires = secretFocusTick > 0,
                    ),
 // cada toque en el terminal durante la contraseña enfoca este campo.
                    focusTick = secretFocusTick,
                    onDone = { src -> a.onSecretSubmit(src) },
                    onInterrupt = { a.onCtrl('c') },
                )
            } else BasicTextField(
                value = fieldValue,
                onValueChange = { raw: TextFieldValue ->
                    val v = if (sessionMode) {
                        val change = unwrapSentinel(raw, state.input.text)
                        if (change.backspace) {
                            a.onSessionBackspace()
                            return@BasicTextField
                        }
                        change.value
                    } else {
                        raw
                    }
                    if (state.rawSession && v.text == "\n") {
                        a.onSubmit()
                    } else if (v.text == state.input.text) {
                        a.onInputChange(v)
                    } else {
                        val line = PromptInput.singleLine(v.text)
                        a.onInputChange(if (line === v.text) v else v.copy(text = line))
                    }
                },
                textStyle = routeStyle,
                cursorBrush = SolidColor(if (useEditorCursor) theme.cursor else Color.Transparent),
                singleLine = false,
                maxLines = 6,
                visualTransformation = fieldTransformation,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(
                    onSend = { a.onSubmit() },
                    onDone = { a.onSubmit() },
                    onGo = { a.onSubmit() },
                ),
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { editorHeight = it.height }
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        focused = it.isFocused
                        reportFocus(it.isFocused)
                    }
                    .semantics {
                        if (password) {
 // Nada del texto ni de la predicción: solo el aviso fijo.
                            contentDescription = PASSWORD_INPUT_LABEL
                            password()
                            return@semantics
                        }
                        contentDescription = inputLabel
 // TalkBack anuncia la predicción en gris (condición de QA).
                        val parts = listOfNotNull(
                            if (state.ctrlArmed) ctrlArmedLabel else null,
                            if (ghost.isNotEmpty()) "prediction: " + text + ghost else null,
                        )
                        if (parts.isNotEmpty()) stateDescription = parts.joinToString(", ")
                    }
                    .keypadEnter(enabled = state.input.composition == null) { a.onSubmit() }
                    .onPreviewKeyEvent { e ->
                        val down = e.type == KeyEventType.KeyDown
                        val rawKey = if (state.rawSession) {
                            PromptEditing.rawNavigation(e.nativeKeyEvent.keyCode, e.isShiftPressed)
                        } else null
                        when {
                            rawKey != null -> {
                                if (down) a.onRawInput(rawKey)
                                true
                            }
                            // En teclados internacionales AltGr puede llegar como Ctrl+Alt.
                            e.isCtrlPressed && e.isAltPressed -> false
                            !state.rawSession && e.isShiftPressed &&
                                (e.key == Key.DirectionUp || e.key == Key.DirectionDown) -> false
                            e.key == Key.Backspace &&
                                SessionKeys.backspaceGoesToSession(state.rawSession, state.input.text) -> {
                                if (down) a.onSessionBackspace()
                                true
                            }
                            e.key == Key.Tab -> { if (down) a.onExtraKey(ExtraKey.TAB); true }
                            e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                                if (down && e.nativeKeyEvent.repeatCount == 0) a.onSubmit()
                                true
                            }
                            e.key == Key.Escape && (state.ctrlArmed || state.rawSession) -> {
                                if (down) a.onExtraKey(ExtraKey.ESC)
                                true
                            }
                            state.rawSession && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight) -> {
                                if (down) a.onExtraKey(if (e.key == Key.DirectionLeft) ExtraKey.LEFT else ExtraKey.RIGHT)
                                true
                            }
                            // Con selección local, Ctrl+C copia con el editor del sistema.
                            // Sin selección mantiene la interrupción de la terminal.
                            !state.rawSession && e.isCtrlPressed && e.key == Key.C && !state.input.selection.collapsed -> false
                            !state.rawSession && e.isCtrlPressed && e.key == Key.V -> {
                                if (down && e.nativeKeyEvent.repeatCount == 0) a.onPaste()
                                true
                            }
                            e.key == Key.DirectionUp -> { if (down) a.onHistoryPrev(); true }
                            e.key == Key.DirectionDown -> { if (down) a.onHistoryNext(); true }
 // Ctrl+letra al pty en TUI (nano: ^X=0x18, ^C=0x03) antes de Cortar/Ctrl+L local.
                            e.isCtrlPressed -> {
                                val letter = ctrlLetterKey(e.key)
                                if (letter == null) false
                                else {
                                    if (down) {
                                        if (!state.rawSession) {
                                            if (PromptEditing.suppressRepeat(letter, e.nativeKeyEvent.repeatCount, text.isEmpty())) {
                                                return@onPreviewKeyEvent true
                                            }
                                            val edit = PromptEditing.control(state.input, letter)
                                            if (edit != null) {
                                                a.onInputChange(edit)
                                                return@onPreviewKeyEvent true
                                            }
                                        }
                                        val handled = a.onCtrl(letter)
                                        if (!handled) when (letter) {
                                            'c' -> a.onCancel()
                                            'l' -> a.onClear()
                                            'r' -> a.onSearchStart()
                                            'w' -> a.onDeleteWord()
                                            else -> return@onPreviewKeyEvent false
                                        }
                                    }
                                    true
                                }
                            }
                            else -> false
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        val l = layout ?: return@drawWithContent
                        if (useEditorCursor) return@drawWithContent
 // velo sobre el tramo recién completado (índices del texto visible).
                        val veil = acceptVeil.value
                        if (veil > 0f && org.nivoshell.penguinshell.core.AcceptFx.applies(state.acceptFrom, state.input.text.length, password)) {
                            val end = minOf(state.input.text.length, l.layoutInput.text.length)
                            if (state.acceptFrom in 0 until end) {
                                runCatching { l.getPathForRange(state.acceptFrom, end) }.getOrNull()?.let { path ->
 // barrido suave (frente con degradado) que descubre los caracteres
 // de izquierda a derecha mientras el velo se desvanece. Solo dibujo.
                                    val p = 1f - veil
                                    val b = path.getBounds()
                                    val soft = maxOf(charWidth * 2f, b.width * org.nivoshell.penguinshell.core.AcceptFx.SOFT)
                                    val front = org.nivoshell.penguinshell.core.AcceptFx.sweepFront(b.left, b.width, soft, p)
                                    drawPath(
                                        path,
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            0f to theme.background.copy(alpha = 0f),
                                            1f to theme.background,
                                            startX = front - soft,
                                            endX = front,
                                        ),
                                        alpha = org.nivoshell.penguinshell.core.AcceptFx.veilAlpha(p),
                                    )
                                }
                            }
                        }
                        val tf = state.input
                        if (!tf.selection.collapsed) return@drawWithContent
                        val offset = tf.selection.end.coerceIn(0, tf.text.length)
                        val layoutLen = l.layoutInput.text.length
                        if (offset > layoutLen || size.width <= 0f) return@drawWithContent
                        val rect = l.getCursorRect(offset)
                        val h = rect.bottom - rect.top
 // Cursor de BLOQUE parpadeante (estilo Termux), en el color del texto. La letra de
 // debajo (también la fantasma) se invierte con Difference y sigue legible.
                        val glyph = if (offset < layoutLen) l.getBoundingBox(offset).takeIf { it.width > 0f } else null
                        val left = glyph?.left ?: rect.left
                        val w = PromptEditing.cursorWidth(left, glyph?.width ?: charWidth, size.width, 2.dp.toPx())
                        val cursorX = left.coerceIn(0f, size.width - w)
                        if (focused || !blinkCursor) {
 // halo sutil del cursor en los temas de fondo negro puro (OLED), con el mismo
 // fundido del parpadeo. Un rectángulo redondeado translúcido: sin blur ni sombras.
                            if (org.nivoshell.penguinshell.core.CursorBlink.glows(theme.background.luminance())) {
                                val g = org.nivoshell.penguinshell.core.CursorBlink.GLOW_DP * density
                                drawRoundRect(
                                    color = theme.cursor,
                                    topLeft = Offset(cursorX - g, rect.top - g),
                                    size = Size(w + 2 * g, h + 2 * g),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(g * 1.5f),
                                    alpha = org.nivoshell.penguinshell.core.CursorBlink.GLOW_ALPHA * blinkState.value,
                                )
                            }
                            drawRect(
                                color = theme.cursor,
                                topLeft = Offset(cursorX, rect.top),
                                size = Size(w, h),
                                alpha = blinkState.value,
 // Oscuro: Difference invierte la letra. Claro: Multiply deja la letra oscura.
                                blendMode = if (theme.background.luminance() < 0.5f) {
                                    androidx.compose.ui.graphics.BlendMode.Difference
                                } else {
                                    androidx.compose.ui.graphics.BlendMode.Multiply
                                },
                            )
                        } else {
                            drawRect(
                                color = theme.cursor,
                                topLeft = Offset(cursorX, rect.top),
                                size = Size(w, h),
                                alpha = 0.7f,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                            )
                        }
                    },
            )
 // indicador mínimo de Ctrl fijo (se oculta con `set ctrl-hint off`).
            if (state.ctrlArmed && state.ctrlHint) {
                BasicText(
                    text = "ctrl",
                    style = style.copy(color = theme.prompt, fontSize = style.fontSize * 0.7f, letterSpacing = 0.05.em),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.TopEnd).padding(end = 2.dp),
                )
            }
        }
    }
}

private fun TextFieldValue.toField() = SessionSentinel.Field(
    text = text,
    selStart = selection.start,
    selEnd = selection.end,
    compStart = composition?.start ?: -1,
    compEnd = composition?.end ?: -1,
)

private fun SessionSentinel.Field.toValue() = TextFieldValue(
    text = text,
    selection = TextRange(selStart, selEnd),
    composition = if (compStart >= 0 && compEnd > compStart) TextRange(compStart, compEnd) else null,
)

private fun wrapSentinel(local: TextFieldValue): TextFieldValue = SessionSentinel.wrap(local.toField()).toValue()

private class SentinelChange(val value: TextFieldValue, val backspace: Boolean)

private fun unwrapSentinel(raw: TextFieldValue, previousLocal: String): SentinelChange {
    val c = SessionSentinel.unwrap(raw.toField(), previousLocal)
    return SentinelChange(c.local.toValue(), c.backspace)
}

/** Lo único que anuncia TalkBack mientras se escribe una contraseña. */
const val PASSWORD_INPUT_LABEL = "Password input"

/** Oculta el centinela de la sesión y aplica [inner] al texto visible. */
private class SentinelTransformation(private val inner: VisualTransformation) : VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): TransformedText {
        if (!text.startsWith(SessionSentinel.CHAR)) return inner.filter(text)
        val stripped = text.subSequence(1, text.length)
        val innerT = inner.filter(stripped)
        val n = text.length
        return TransformedText(
            innerT.text,
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int =
                    innerT.offsetMapping.originalToTransformed(SessionSentinel.visibleOffset(offset, text))
                        .coerceIn(0, innerT.text.length)

                override fun transformedToOriginal(offset: Int): Int =
                    SessionSentinel.fieldOffset(innerT.offsetMapping.transformedToOriginal(offset), text)
                        .coerceIn(1, n)
            },
        )
    }
}

/** Añade el texto fantasma tenue detrás de lo escrito, sin tocar el valor real. */
private class GhostTransformation(private val ghost: String, private val color: Color) : VisualTransformation {
    override fun filter(text: androidx.compose.ui.text.AnnotatedString): TransformedText {
        if (ghost.isEmpty() || text.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val out = buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = color)) { append(ghost) }
        }
        val n = text.length
        return TransformedText(
            out,
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = offset.coerceAtMost(n)
                override fun transformedToOriginal(offset: Int) = offset.coerceAtMost(n)
            },
        )
    }

    override fun equals(other: Any?) = other is GhostTransformation && other.ghost == ghost && other.color == color
    override fun hashCode() = ghost.hashCode() * 31 + color.hashCode()
}

/**
 * Búsqueda inversa estilo bash: `(reverse-i-search)'consulta': coincidencia`.
 * Intro ejecuta, Ctrl+R repetido busca más atrás, Esc/Ctrl+G/Ctrl+C cancelan,
 * flechas/TAB dejan la coincidencia en la línea para editarla.
 */
@Composable
private fun SearchLine(
    state: TerminalUiState,
    theme: TerminalTheme,
    style: TextStyle,
    focusRequester: FocusRequester,
    actions: TerminalActions,
    modifier: Modifier,
    onFocusChange: (Boolean) -> Unit = {},
) {
    val st = state.search ?: return
    val a by rememberUpdatedState(actions)
    val label = stringResource(R.string.search_desc)
    val noMatch = stringResource(R.string.search_no_match)
    val dimStyle = style.copy(color = theme.dim)
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val cell = remember(measurer, style) { measurer.measure("M", style, softWrap = false).size.width }
    val match = st.match ?: if (st.query.isEmpty()) "" else noMatch
    val matchStyle = if (st.match == null) dimStyle else style
    val announce = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 8.dp),
    ) {
        val compact = PromptInput.compactSearch(constraints.maxWidth, cell)
        val editorWidth = if (compact) maxWidth * 0.8f else minOf(200.dp, maxWidth * 0.26f)
        // Un solo editor conserva foco y composición al girar o cambiar el zoom.
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                BasicText(if (compact) "^R " else "(reverse-i-search)'", style = dimStyle, maxLines = 1)
                BasicTextField(
                    value = st.query,
                    onValueChange = { q -> a.onSearchQuery(PromptInput.singleLine(q)) },
                    textStyle = style.copy(color = theme.prompt),
                    cursorBrush = SolidColor(theme.cursor),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(onSearch = { a.onSearchRun() }),
                    modifier = Modifier
                        .widthIn(min = 12.dp, max = editorWidth.coerceAtLeast(12.dp))
                        .width(IntrinsicSize.Max)
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChange(it.isFocused) }
                        .semantics { contentDescription = label }
                        .keypadEnter { a.onSearchRun() }
                        .onPreviewKeyEvent { e ->
                            val down = e.type == KeyEventType.KeyDown
                            when {
                                e.isCtrlPressed && e.isAltPressed -> false
                                e.isCtrlPressed && e.key == Key.R -> { if (down) a.onSearchOlder(); true }
                                e.isCtrlPressed && (e.key == Key.G || e.key == Key.C) -> { if (down) a.onSearchCancel(); true }
                                e.key == Key.Escape -> { if (down) a.onSearchCancel(); true }
                                e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                                    if (down && e.nativeKeyEvent.repeatCount == 0) a.onSearchRun()
                                    true
                                }
                                e.key == Key.Tab || e.key == Key.DirectionUp || e.key == Key.DirectionDown ||
                                    e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> { if (down) a.onSearchAccept(); true }
                                else -> false
                            }
                        },
                )
                if (!compact) {
                    BasicText(
                        text = "': " + match,
                        style = matchStyle,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).then(announce),
                    )
                }
            }
            if (compact && match.isNotEmpty()) {
                BasicText(match, style = matchStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = announce)
            }
        }
    }
}

/** Letra de Ctrl+A…Ctrl+Z del teclado (físico o IME con Ctrl). */
internal fun ctrlLetterKey(key: Key): Char? = when (key) {
    Key.A -> 'a'; Key.B -> 'b'; Key.C -> 'c'; Key.D -> 'd'; Key.E -> 'e'; Key.F -> 'f'
    Key.G -> 'g'; Key.H -> 'h'; Key.I -> 'i'; Key.J -> 'j'; Key.K -> 'k'; Key.L -> 'l'
    Key.M -> 'm'; Key.N -> 'n'; Key.O -> 'o'; Key.P -> 'p'; Key.Q -> 'q'; Key.R -> 'r'
    Key.S -> 's'; Key.T -> 't'; Key.U -> 'u'; Key.V -> 'v'; Key.W -> 'w'; Key.X -> 'x'
    Key.Y -> 'y'; Key.Z -> 'z'
    else -> null
}
