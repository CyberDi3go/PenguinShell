/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.ui.linux.SessionKeys
import io.github.cyberdi3go.penguinshell.ui.linux.SessionSentinel
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalTheme
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.em

/**
 * Línea de órdenes 1.1.0: prompt + texto + sugerencia fantasma tenue + cursor de bloque.
 * Con la línea vacía solo se ven el prompt y el cursor (sin pista).
 *
 * Gestos SOLO dentro de la franja de esta línea (que nunca queda en los bordes del sistema),
 * clasificados por [LineGestureTracker] (sin fila de teclas extra):
 * arrastre horizontal sobre el texto = mover el cursor · deslizar → fuera del texto o fling = TAB ·
 * ← fuera del texto = borrar palabra · ↑/↓ = historial · mantener pulsado = Ctrl fijo.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
 // Solo al entrar en la búsqueda inversa (el usuario la ha pedido). Nunca al componer la línea.
    LaunchedEffect(searching) {
        if (searching) runCatching { focusRequester.requestFocus() }
    }
    if (searching) {
        SearchLine(state, theme, style, focusRequester, actions, modifier, onFocusChange)
        return
    }
    val a by rememberUpdatedState(actions)
    var focused by remember { mutableStateOf(false) }
    val reportFocus by rememberUpdatedState(onFocusChange)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val charWidth = remember(style) { measurer.measure("M", style).size.width.toFloat() }
 // parpadeo con fundido suave (curva, no encendido/apagado) y leído SOLO en la fase de dibujo:
 // el estado no se lee al componer, así que el parpadeo no recompone la línea en cada fotograma.
    val blinkState: androidx.compose.runtime.State<Float> = if (blinkCursor && io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled.current) {
        val transition = rememberInfiniteTransition(label = "cursor")
        transition.animateFloat(
            initialValue = 1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                keyframes {
                    durationMillis = io.github.cyberdi3go.penguinshell.core.CursorBlink.PERIOD_MS
                    1f at 0
                    1f at io.github.cyberdi3go.penguinshell.core.CursorBlink.HOLD_ON_MS using io.github.cyberdi3go.penguinshell.core.CursorBlink.FADE
                    0f at io.github.cyberdi3go.penguinshell.core.CursorBlink.OFF_AT_MS
                    0f at io.github.cyberdi3go.penguinshell.core.CursorBlink.HOLD_OFF_MS using io.github.cyberdi3go.penguinshell.core.CursorBlink.FADE
                    1f at io.github.cyberdi3go.penguinshell.core.CursorBlink.PERIOD_MS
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
    var rowCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var fieldCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val ghostColor = theme.suggestion
    val text = state.input.text
 // la línea se tiñe según LineRouter (launcher, Linux o desconocido).
    val routeStyle = when (state.routeTarget) {
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER -> style
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LINUX -> style.copy(color = theme.prompt)
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.APP -> style
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.UNKNOWN,
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.NO_LINUX -> style.copy(color = theme.suggestion)
    }
 // contraseña (eco apagado en la sesión Linux): puntos y sin predicción.
    val password = state.password
 // lo autocompletado entra con un velo que se desvanece (fase de dibujo, sin recomponer). Sin animar
 // con `set anim off` o con las animaciones del sistema apagadas.
    val fxAnim = io.github.cyberdi3go.penguinshell.ui.LocalAnimationsEnabled.current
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
                io.github.cyberdi3go.penguinshell.core.AcceptFx.durationMs(true),
                easing = io.github.cyberdi3go.penguinshell.core.AcceptFx.EASING,
            ),
        )
    }
    val transformation = remember(ghost, ghostColor, password) {
        if (password) PasswordVisualTransformation() else GhostTransformation(ghost, ghostColor)
    }
 // en la sesión Linux el campo lleva delante un centinela invisible para detectar el
 // Retroceso del teclado en pantalla con la línea vacía (ver SessionSentinel). Nunca sale del campo.
    val sessionMode = state.linux
 // En pantalla completa el campo está oculto: sin VisualTransformation, el IME ve el
 // centinela (NBSP) y el Retroceso lo borra; si se oculta al IME, no manda nada.
    val hideLine = state.running || state.vtScreen != null
    val fieldValue = if (sessionMode) wrapSentinel(state.input) else state.input
    val fieldTransformation = remember(sessionMode, hideLine, transformation) {
        if (sessionMode && !hideLine) SentinelTransformation(transformation) else transformation
    }

    val promptWidthPx = remember(state.prompt, style) { measurer.measure(state.prompt, style).size.width }
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
 // Con pantalla estrecha o letra grande el prompt va en su propia línea, encima de lo escrito.
    val stacked = promptWidthPx > constraints.maxWidth * 0.45f
 // rebote en el tope del historial (nada con `set anim off`).
    val bounce = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(state.edgeBounce) {
        if (state.edgeBounce == 0 || !fxAnim) return@LaunchedEffect
        bounce.snapTo(io.github.cyberdi3go.penguinshell.core.LineFx.bounceDp(state.edgeBounceUp, true))
        bounce.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 900f))
    }
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier
            .graphicsLayer {
                translationY = bounce.value * density
            }
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(top = 2.dp, bottom = 8.dp)
            .onGloballyPositioned { rowCoords = it }
            .pointerInput(Unit) {
                val threshold = 32.dp.toPx()
                val holdMs = (viewConfiguration.longPressTimeoutMillis * 0.8f).toLong()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val tracker = LineGestureTracker(
                        thresholdPx = threshold,
                        curve = io.github.cyberdi3go.penguinshell.ui.components.VerticalStepCurve.of(st.swipeSpeed, density),
                        charWidthPx = charWidth.coerceAtLeast(1f),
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
                                if (state.haptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
 // mantener pulsada la línea pega. se pega AL SOLTAR (antes de
 // HoldClear.CLEAR_MS); si se sigue manteniendo, la pantalla se limpia y no se pega.
                                pastePending = true
                            }
                        }
                    }
                    var held = false
                    while (true) {
                        val ev = if (!held && !tracker.claimed) {
                            withTimeoutOrNull(holdMs) { awaitPointerEvent(PointerEventPass.Initial) }
                        } else {
                            awaitPointerEvent(PointerEventPass.Initial)
                        }
                        if (ev == null) {
                            held = true
                            run(tracker.onHold())
                            continue
                        }
 // ACTION_CANCEL no es un soltar (no pega).
                        if (io.github.cyberdi3go.penguinshell.core.HoldClear.isCancelAction(ev.motionEvent?.actionMasked)) { pastePending = false; break }
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (ev.changes.count { it.pressed } > 1) { pastePending = false; break } // pellizco o pánico
                        if (c.isConsumed) break // la capa de gestos de la pantalla ya reclamó este deslizamiento horizontal
                        velocity.addPosition(c.uptimeMillis, c.position)
                        if (!c.pressed) {
                            if (pastePending && c.uptimeMillis - down.uptimeMillis < io.github.cyberdi3go.penguinshell.core.HoldClear.CLEAR_MS) a.onPaste()
                            pastePending = false
                            run(tracker.onUp(velocity.calculateVelocity().x))
                            if (tracker.claimed) c.consume()
                            break
                        }
                        val d = c.position - c.previousPosition
                        run(tracker.onMove(d.x, d.y, c.uptimeMillis))
                        if (tracker.claimed) c.consume()
                    }
 // Ctrl con pulsación larga: si el sistema llegó a seleccionar texto, se deshace
 // para que la siguiente letra se combine con Ctrl en vez de sustituir la selección.
                    if (tracker.axis == LineGestureTracker.Axis.HOLD) {
                        val cur = st.input
                        if (!cur.selection.collapsed) a.onInputChange(cur.copy(selection = TextRange(cur.selection.end)))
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
        maxItemsInEachRow = if (stacked) 1 else 2,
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
            maxLines = 2,
            modifier = if (stacked) Modifier.fillMaxWidth() else Modifier,
        )
        Box(Modifier.weight(1f).onGloballyPositioned { fieldCoords = it }) {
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
                io.github.cyberdi3go.penguinshell.ui.linux.SecretField(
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
                    if (v.text.contains('\n')) {
                        a.onInputChange(v.copy(text = v.text.replace("\n", "")))
                        a.onSubmit()
                    } else {
                        a.onInputChange(v)
                    }
                },
                textStyle = routeStyle,
                cursorBrush = SolidColor(Color.Transparent),
                singleLine = false,
                maxLines = 6,
                visualTransformation = fieldTransformation,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (password) KeyboardType.Password else KeyboardType.Text,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { a.onSubmit() }),
                onTextLayout = { layout = it },
                modifier = Modifier
                    .fillMaxWidth()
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
                    .onPreviewKeyEvent { e ->
                        val down = e.type == KeyEventType.KeyDown
                        when {
 // Retroceso físico con la línea local vacía en sesión Linux → DEL.
                            e.key == Key.Backspace &&
                                SessionKeys.backspaceGoesToSession(state.linux, state.input.text) -> {
                                if (down) a.onSessionBackspace()
                                true
                            }
                            e.key == Key.Tab -> { if (down) a.onExtraKey(ExtraKey.TAB); true }
                            e.key == Key.Enter || e.key == Key.NumPadEnter -> { if (down) a.onSubmit(); true }
                            e.key == Key.DirectionUp -> { if (down) a.onHistoryPrev(); true }
                            e.key == Key.DirectionDown -> { if (down) a.onHistoryNext(); true }
 // Ctrl+letra al pty en TUI (nano: ^X=0x18, ^C=0x03) antes de Cortar/Ctrl+L local.
                            e.isCtrlPressed -> {
                                val letter = ctrlLetterKey(e.key)
                                if (letter == null) false
                                else {
                                    if (down) {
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
 // velo sobre el tramo recién completado (índices del texto visible).
                        val veil = acceptVeil.value
                        if (veil > 0f && io.github.cyberdi3go.penguinshell.core.AcceptFx.applies(state.acceptFrom, state.input.text.length, password)) {
                            val end = minOf(state.input.text.length, l.layoutInput.text.length)
                            if (state.acceptFrom in 0 until end) {
                                runCatching { l.getPathForRange(state.acceptFrom, end) }.getOrNull()?.let { path ->
 // barrido suave (frente con degradado) que descubre los caracteres
 // de izquierda a derecha mientras el velo se desvanece. Solo dibujo.
                                    val p = 1f - veil
                                    val b = path.getBounds()
                                    val soft = maxOf(charWidth * 2f, b.width * io.github.cyberdi3go.penguinshell.core.AcceptFx.SOFT)
                                    val front = io.github.cyberdi3go.penguinshell.core.AcceptFx.sweepFront(b.left, b.width, soft, p)
                                    drawPath(
                                        path,
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            0f to theme.background.copy(alpha = 0f),
                                            1f to theme.background,
                                            startX = front - soft,
                                            endX = front,
                                        ),
                                        alpha = io.github.cyberdi3go.penguinshell.core.AcceptFx.veilAlpha(p),
                                    )
                                }
                            }
                        }
                        val tf = state.input
                        val offset = tf.selection.end.coerceIn(0, tf.text.length)
                        val rect = runCatching { l.getCursorRect(offset) }.getOrNull() ?: return@drawWithContent
                        val h = rect.bottom - rect.top
 // Cursor de BLOQUE parpadeante (estilo Termux), en el color del texto. La letra de
 // debajo (también la fantasma) se invierte con Difference y sigue legible.
                        val layoutLen = l.layoutInput.text.length
                        val w = if (offset < layoutLen) {
                            l.getBoundingBox(offset).width.takeIf { it > 0f } ?: charWidth
                        } else {
                            charWidth
                        }
                        if (focused || !blinkCursor) {
 // halo sutil del cursor en los temas de fondo negro puro (OLED), con el mismo
 // fundido del parpadeo. Un rectángulo redondeado translúcido: sin blur ni sombras.
                            if (io.github.cyberdi3go.penguinshell.core.CursorBlink.glows(theme.background.luminance())) {
                                val g = io.github.cyberdi3go.penguinshell.core.CursorBlink.GLOW_DP * density
                                drawRoundRect(
                                    color = theme.cursor,
                                    topLeft = Offset(rect.left - g, rect.top - g),
                                    size = Size(w + 2 * g, h + 2 * g),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(g * 1.5f),
                                    alpha = io.github.cyberdi3go.penguinshell.core.CursorBlink.GLOW_ALPHA * blinkState.value,
                                )
                            }
                            drawRect(
                                color = theme.cursor,
                                topLeft = Offset(rect.left, rect.top),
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
                                topLeft = Offset(rect.left, rect.top),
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
}

/** ¿La pulsación empezó sobre lo escrito? Entonces un arrastre horizontal mueve el cursor. */
private fun startsOnText(
    pos: Offset,
    row: LayoutCoordinates?,
    field: LayoutCoordinates?,
    layout: TextLayoutResult?,
    state: TerminalUiState,
    charWidth: Float,
): Boolean {
    if (row == null || field == null || layout == null || !row.isAttached || !field.isAttached) return false
    val local = runCatching { field.localPositionOf(row, pos) }.getOrNull() ?: return false
    val shown = layout.layoutInput.text.length
 // En la sesión Linux va un centinela delante; la fantasma va detrás y no cuenta.
    val end = (state.input.text.length + if (state.linux) 1 else 0).coerceAtMost(shown)
    val lastEnd = runCatching { layout.getHorizontalPosition(end, usePrimaryDirection = true) }.getOrDefault(0f)
    return LineGestureTracker.isOnText(
        x = local.x,
        y = local.y,
        textLength = state.input.text.length,
        textHeightPx = layout.size.height.toFloat(),
        lastLineEndPx = lastEnd,
        lineCount = layout.lineCount,
        charWidthPx = charWidth,
    )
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

/**
 * oculta el centinela de la sesión Linux (no se pinta, TalkBack no lo lee y el cursor no
 * puede ponerse delante) y aplica después la transformación normal ([inner]) a lo que queda.
 */
/** lo único que anuncia TalkBack mientras se escribe una contraseña. */
const val PASSWORD_INPUT_LABEL = "Password input"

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
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        BasicText("(reverse-i-search)'", style = dimStyle, maxLines = 1)
        BasicTextField(
            value = st.query,
            onValueChange = { q -> if (q.contains('\n')) a.onSearchRun() else a.onSearchQuery(q) },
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
                .width(IntrinsicSize.Max)
                .widthIn(min = 12.dp, max = 160.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChange(it.isFocused) }
                .semantics { contentDescription = label }
                .onPreviewKeyEvent { e ->
                    val down = e.type == KeyEventType.KeyDown
                    when {
                        e.isCtrlPressed && e.key == Key.R -> { if (down) a.onSearchOlder(); true }
                        e.isCtrlPressed && (e.key == Key.G || e.key == Key.C) -> { if (down) a.onSearchCancel(); true }
                        e.key == Key.Escape -> { if (down) a.onSearchCancel(); true }
                        e.key == Key.Enter || e.key == Key.NumPadEnter -> { if (down) a.onSearchRun(); true }
                        e.key == Key.Tab || e.key == Key.DirectionUp || e.key == Key.DirectionDown ||
                            e.key == Key.DirectionLeft || e.key == Key.DirectionRight -> { if (down) a.onSearchAccept(); true }
                        else -> false
                    }
                },
        )
        BasicText(
            text = "': " + (st.match ?: if (st.query.isEmpty()) "" else noMatch),
            style = if (st.match == null) dimStyle else style,
            maxLines = 3,
            modifier = Modifier
                .weight(1f)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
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
