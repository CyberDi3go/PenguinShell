/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui.components

import android.content.res.Configuration
import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.nivoshell.penguinshell.core.GestureMap
import org.nivoshell.penguinshell.core.HoldClear
import org.nivoshell.penguinshell.ui.terminal.PressPhase
import kotlin.math.abs
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Observe the padded root, never a sibling overlay. Even an unconsumed down on
 * a transparent overlay prevents hit testing the controls underneath it.
 * A tap, drag or second pointer leaves the gesture with the normal controls.
 */
fun Modifier.panicCorner(
    description: String,
    holdMillis: Long = GestureMap.PANIC_CORNER_MS,
    onTrigger: () -> Unit,
): Modifier = composed {
    val trigger by rememberUpdatedState(onTrigger)
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    semantics {
        customActions = listOf(CustomAccessibilityAction(description) { trigger(); true })
    }.pointerInput(holdMillis, rtl) {
        val slop = viewConfiguration.touchSlop
        val edge = GestureMap.PANIC_CORNER_DP.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            val start = down.position
            val fromEnd = if (rtl) start.x else size.width - start.x
            if (start.y !in 0f..edge || fromEnd !in 0f..edge) return@awaitEachGesture
            val released = withTimeoutOrNull(holdMillis) {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id }
                    if (c == null || !c.pressed || (c.position - start).getDistance() > slop ||
                        ev.changes.count { it.pressed } > 1) return@withTimeoutOrNull true
                }
                @Suppress("UNREACHABLE_CODE") true
            }
            if (released == null) {
                trigger()
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitCleanRelease(
    down: PointerInputChange,
    slopPx: Float,
    rejectConsumed: Boolean,
): Boolean {
    while (true) {
        val ev = awaitPointerEvent(PointerEventPass.Main)
        val change = ev.changes.singleOrNull { it.id == down.id }
        val phase = PressPhase.of(
            pressed = change?.pressed,
            pointers = ev.changes.size,
            cancelled = HoldClear.isCancelAction(ev.motionEvent?.actionMasked) ||
                (rejectConsumed && change?.isConsumed == true),
            distancePx = change?.let { (it.position - down.position).getDistance() } ?: 0f,
            slopPx = slopPx,
        )
        when (phase) {
            PressPhase.HELD -> Unit
            PressPhase.CANCELLED -> return false
            PressPhase.RELEASED -> return true
        }
    }
}

/**
 * La línea ya gestiona la selección y el pegado. El fondo observa los toques
 * en la pasada Main, tras los enlaces y el editor. Un enlace, un arrastre o
 * una cancelación nunca deben interpretarse además como Intro.
 */
fun Modifier.outputGestures(
 /** recibe la x del toque y el ancho de la zona (para repartir izquierda/derecha). */
    onTap: (x: Float, width: Float, outsideEditor: Boolean) -> Unit,
    isOutput: (y: Float) -> Boolean,
    onDoubleTap: () -> Unit,
    onLongPress: (Offset) -> Unit,
    extraWaitMillis: Long = GestureMap.PALETTE_DELAY_MS,
    longPressEnabled: Boolean = true,
 /** mantener ~2,8 s limpia (ver [org.nivoshell.penguinshell.core.HoldClear]). false en pantalla completa. */
    holdClearEnabled: Boolean = false,
    onHoldClear: () -> Unit = {},
    onMouseClick: () -> Unit = {},
): Modifier = composed {
    val mouseClick by rememberUpdatedState(onMouseClick)
    val tap by rememberUpdatedState(onTap)
    val outputAt by rememberUpdatedState(isOutput)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val longPress by rememberUpdatedState(onLongPress)
    val holdClear by rememberUpdatedState(onHoldClear)
    val windowWidthTap = LocalWindowInfo.current.containerSize.width
    var nodeCoordsTap by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onGloballyPositioned { nodeCoordsTap = it }.pointerInput(longPressEnabled, windowWidthTap, holdClearEnabled, extraWaitMillis) {
        val slop = viewConfiguration.touchSlop
        val pressMs = maxOf(viewConfiguration.longPressTimeoutMillis, extraWaitMillis)
        val doubleMs = viewConfiguration.doubleTapTimeoutMillis
        var lastTapUp = 0L
        var lastTapPos = Offset.Zero
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            val start = down.position
            val outsideEditor = outputAt(start.y)
            val previousUp = lastTapUp
            lastTapUp = 0L
            if (down.type != PointerType.Touch) {
                // El ratón y el lápiz pueden seleccionar y enfocar, pero un clic
                // no envía una orden, pega el portapapeles ni limpia la salida.
                if (outsideEditor && !down.isConsumed && awaitCleanRelease(down, slop, rejectConsumed = true)) {
                    mouseClick()
                }
                return@awaitEachGesture
            }
            if (outsideEditor && down.isConsumed) return@awaitEachGesture
            val released = if (longPressEnabled || holdClearEnabled) {
                withTimeoutOrNull(pressMs) { awaitCleanRelease(down, slop, rejectConsumed = outsideEditor) }
            } else {
                awaitCleanRelease(down, slop, rejectConsumed = outsideEditor)
            }
            if (released == false) return@awaitEachGesture
            if (released == null) {
                if (holdClearEnabled) {
                    val outcome = withTimeoutOrNull(HoldClear.CLEAR_MS - pressMs) {
                        awaitCleanRelease(down, slop, rejectConsumed = outsideEditor)
                    }
                    when (HoldClear.armedEnd(
                        timeout = outcome == null,
                        releasedCleanly = outcome == true,
                        longPressEnabled = longPressEnabled,
                    )) {
                        HoldClear.ArmedEnd.CLEAR -> holdClear()
                        HoldClear.ArmedEnd.LONG_PRESS -> if (outsideEditor && outputAt(start.y)) longPress(start)
                        HoldClear.ArmedEnd.NONE -> Unit
                    }
                    if (outcome != null) return@awaitEachGesture
                } else if (outsideEditor) {
                    longPress(start)
                }
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Main)
                    ev.changes.forEach { it.consume() }
                    if (ev.changes.none { it.pressed }) break
                }
                return@awaitEachGesture
            }
            // El teclado, un giro o una línea nueva pueden haber movido el editor.
            if (outsideEditor && !outputAt(start.y)) return@awaitEachGesture
            val now = SystemClock.uptimeMillis()
            if (outsideEditor && previousUp > 0L && org.nivoshell.penguinshell.ui.terminal.BackgroundTapPolicy.isDoubleTap(
                    now - previousUp, (start - lastTapPos).getDistance(), doubleMs, slop,
                )
            ) {
                doubleTap()
            } else {
                lastTapUp = if (outsideEditor) now else 0L
                lastTapPos = start
                val originX = nodeCoordsTap?.takeIf { it.isAttached }?.localToWindow(Offset.Zero)?.x ?: 0f
                val visibleW = windowWidthTap.toFloat().takeIf { it > 0f } ?: size.width.toFloat()
                tap(HistorySwipeZone.toVisibleX(start.x, originX), visibleW, outsideEditor)
            }
        }
    }
}

/**
 * 1.2.0: deslizar a la derecha en cualquier punto de la zona equivale a Tab ([onAccept]):
 * solo rellena la línea, nunca ejecuta. No arranca en las franjas laterales del gesto
 * «atrás» del sistema ni en la esquina de pánico (arriba a la derecha). Escucha en la
 * pasada Main: si un hijo ya consumió el gesto (línea de órdenes, scroll horizontal), no
 * hace nada; así no se dispara dos veces.
 */
fun Modifier.swipeRightToAccept(onAccept: () -> Unit): Modifier = composed {
    val accept by rememberUpdatedState(onAccept)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val edgeLeft by rememberUpdatedState(gestures.getLeft(density, dir).toFloat())
    val edgeRight by rememberUpdatedState(gestures.getRight(density, dir).toFloat())
    pointerInput(Unit) {
        val threshold = 40.dp.toPx()
        val corner = GestureMap.PANIC_CORNER_DP.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            val left = edgeLeft
            val right = size.width - edgeRight
            val p = down.position
            if (p.x < left || p.x > right) return@awaitEachGesture
            if (p.x > size.width - corner && p.y < corner) return@awaitEachGesture
            var dx = 0f
            var dy = 0f
            var fired = false
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Main)
                if (ev.changes.count { it.pressed } > 1) return@awaitEachGesture
                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!c.pressed) return@awaitEachGesture
                if (fired) { c.consume(); continue }
                if (c.isConsumed) return@awaitEachGesture
                val d = c.position - c.previousPosition
                dx += d.x
                dy += d.y
                if (dx > threshold && dx > abs(dy) * 1.5f) {
                    accept()
                    fired = true
                    c.consume()
                } else if (abs(dy) > threshold && abs(dy) > abs(dx)) {
                    return@awaitEachGesture // scroll vertical
                }
            }
        }
    }
}


/**
 * política de los deslizamientos horizontales de toda la zona de salida (derecha =
 * autocompletar, izquierda = borrar). Pura y probada en JVM. En el móvil la derecha solo
 * iba sobre la línea (la mitad derecha de la salida consumía todo en la pasada Main y la derecha-
 * izquierda de la línea se interpretaba como mover el cursor), y la izquierda no iba en ningún sitio.
 */
object HorizontalSwipePolicy {
    enum class Action { NONE, ACCEPT, DELETE }

 /** ¿Puede empezar un gesto horizontal en (x, y)? Fuera de las franjas «atrás» del sistema y la esquina de pánico. */
    fun startAllowed(
        x: Float,
        y: Float,
        widthPx: Float,
        edgeLeftPx: Float,
        edgeRightPx: Float,
        cornerPx: Float,
    ): Boolean {
        if (widthPx <= 0f) return false
        if (x < edgeLeftPx || x > widthPx - edgeRightPx) return false
        if (x > widthPx - cornerPx && y < cornerPx) return false
        return true
    }

 /**
 * Sigue UN dedo: más allá del [slopPx] decide el eje. Horizontal (dominante 1,5×) = el gesto es
 * nuestro ([claimed]: la UI consume los eventos para que no los vean la lista, el scroll horizontal
 * ni el campo de texto) y al llegar a [thresholdPx] dispara UNA acción. Vertical = nunca lo reclama.
 */
    class Tracker(private val slopPx: Float, private val thresholdPx: Float) {
        private var dx = 0f
        private var dy = 0f
        private var vertical = false
        private var fired = false
        var claimed = false
            private set

        fun onMove(ddx: Float, ddy: Float): Action {
            if (vertical) return Action.NONE
            dx += ddx
            dy += ddy
            if (!claimed) {
                val ax = abs(dx)
                val ay = abs(dy)
                if (ax >= slopPx && ax > ay * 1.5f) claimed = true
                else if (ay >= slopPx && ay >= ax / 1.5f) { vertical = true; return Action.NONE }
                else return Action.NONE
            }
            if (!fired && abs(dx) >= thresholdPx) {
                fired = true
                return if (dx > 0) Action.ACCEPT else Action.DELETE
            }
            return Action.NONE
        }
    }
}

/**
 * derecha = autocompletar ([onAccept]), izquierda = borrar ([onDelete]), en CUALQUIER punto
 * de la zona (salida o línea, con o sin teclado, vertical u horizontal). Va en la pasada Initial de la
 * capa que llena el viewport, así ningún hijo (lista, scroll horizontal, campo de texto, mitad de
 * historial) se lo come. Solo rellena o borra la línea: nunca ejecuta. [enabled] = false (pantalla
 * completa, o salida sin ajuste que se desplaza en horizontal) deja pasar todo.
 */
fun Modifier.horizontalLineSwipes(
    enabled: Boolean,
    onAccept: () -> Unit,
    onDelete: () -> Unit,
): Modifier = composed {
    val accept by rememberUpdatedState(onAccept)
    val delete by rememberUpdatedState(onDelete)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val edgeLeft by rememberUpdatedState(gestures.getLeft(density, dir).toFloat())
    val edgeRight by rememberUpdatedState(gestures.getRight(density, dir).toFloat())
    pointerInput(enabled) {
        if (!enabled) return@pointerInput
        val slop = viewConfiguration.touchSlop
        val threshold = 40.dp.toPx()
        val corner = GestureMap.PANIC_CORNER_DP.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            if (!HorizontalSwipePolicy.startAllowed(down.position.x, down.position.y, size.width.toFloat(), edgeLeft, edgeRight, corner)) {
                return@awaitEachGesture
            }
            val tracker = HorizontalSwipePolicy.Tracker(slop, threshold)
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                if (ev.changes.count { it.pressed } > 1) return@awaitEachGesture
                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!c.pressed) { if (tracker.claimed) c.consume(); return@awaitEachGesture }
                if (c.isConsumed && !tracker.claimed) return@awaitEachGesture
                // Un arrastre tras mantener pulsado pertenece a la selección de texto.
                if (!tracker.claimed && c.uptimeMillis - down.uptimeMillis >= viewConfiguration.longPressTimeoutMillis) {
                    return@awaitEachGesture
                }
                val d = c.position - c.previousPosition
                when (tracker.onMove(d.x, d.y)) {
                    HorizontalSwipePolicy.Action.ACCEPT -> accept()
                    HorizontalSwipePolicy.Action.DELETE -> delete()
                    HorizontalSwipePolicy.Action.NONE -> Unit
                }
                if (tracker.claimed) c.consume()
            }
        }
    }
}


/** Resultado de un paso del detector de deslizamiento vertical para historial. */
enum class HistorySwipeAction {
    NONE,
    HISTORY_PREV,
    HISTORY_NEXT,
    IGNORE_OTHER_AXIS,
}

/**
 * Máquina de estados pura (sin dependencias de Android, comprobable en JVM) para detectar
 * deslizar arriba (orden anterior) y abajo (orden siguiente) respetando el scroll de la
 * lista, el deslizamiento horizontal (Tab) y los gestos multi-dedo (pellizco / pánico).
 */
/** zonas del deslizamiento vertical en vertical (retrato). Lógica pura. */
object HistorySwipeZone {
 /**
 * true si el dedo está en la mitad derecha. [x] y [width] deben estar en el mismo
 * espacio: el ancho real visible de la terminal (no el contenedor con padding,
 * insets de recorte/navegación ni una barra de scroll).
 */
    fun isHistoryHalf(x: Float, width: Float, split: Boolean): Boolean = split && width > 0f && x >= width / 2f

 /** Pasa una x local de un hijo al espacio de la vista visible: [childLeftInVisible] + x. */
    fun toVisibleX(localX: Float, childLeftInVisible: Float): Float = localX + childLeftInVisible

 /** Un arrastre que empezó en la mitad derecha nunca debe desplazar la lista. */
    fun blockListScroll(historyFingerDown: Boolean): Boolean = historyFingerDown

 /** Si el dedo cae a la derecha con un fling en curso, hay que cancelar la inercia. */
    fun shouldCancelFling(historyFingerDown: Boolean, scrollInProgress: Boolean): Boolean =
        historyFingerDown && scrollInProgress

 /** ¿el movimiento acumulado ya es claramente vertical (y por tanto de historial)? */
 // basta con que lo vertical no pierda (antes 1,5×): un primer movimiento en diagonal ya no se escapa a la lista.
    fun claimsVertical(sumX: Float, sumY: Float, minPx: Float = 1f): Boolean = kotlin.math.abs(sumY) >= minPx && kotlin.math.abs(sumY) >= kotlin.math.abs(sumX)

 /** ¿la lista puede desplazarse por el usuario? No mientras haya un dedo en la mitad de historial. */
    fun listScrollEnabled(historyFingerDown: Boolean): Boolean = !historyFingerDown

    // An IME can shrink the terminal below its own width in a portrait window.
    // The orientation of the activity remains stable through that resize.
    fun splitFor(windowWidth: Int, windowHeight: Int,
                 orientation: Int = Configuration.ORIENTATION_UNDEFINED): Boolean = when (orientation) {
        Configuration.ORIENTATION_PORTRAIT -> true
        Configuration.ORIENTATION_LANDSCAPE -> false
        else -> windowWidth > 0 && windowHeight > windowWidth
    }

    // System edges and the panic corner exclude history swipes. A clean tap
    // still belongs to the terminal or a child link, including its release.
    internal fun blockEdgeMotion(dragged: Boolean, pointers: Int, distance: Float, slop: Float) =
        dragged || pointers != 1 || distance !in 0f..slop
}

/**
 * bandera inmediata (sin esperar a una recomposición) para que el nested scroll
 * trague el desplazamiento en cuanto el dedo baja en la mitad derecha, también si ya
 * había un fling en curso.
 */
class HistoryScrollLock {
    @Volatile var locked: Boolean = false
        private set
    fun set(downInHistoryHalf: Boolean) { locked = downInHistoryHalf }
}

class VerticalHistorySwipeDetector(
    private val thresholdPx: Float,
    private val dominanceRatio: Float = 1.5f,
 /** pasos repetidos con umbral y amortiguación; null = como antes. */
    private val curve: VerticalStepCurve? = null,
) {
    private var dx = 0f
    private var dy = 0f
    private var lockedVertical = false
    private var aborted = false

    val isLockedVertical: Boolean get() = lockedVertical
    val isAborted: Boolean get() = aborted

 /** Comprueba si el punto inicial queda fuera de los márgenes del sistema y la esquina de pánico. */
    companion object {
        fun isStartAllowed(
            x: Float,
            y: Float,
            width: Float,
            edgeLeft: Float,
            edgeRight: Float,
            panicCornerPx: Float,
        ): Boolean {
            if (width <= 0f) return true
            if (x < edgeLeft || x > width - edgeRight) return false
            if (x > width - panicCornerPx && y < panicCornerPx) return false
            return true
        }

 /**
 * Indica si la lista puede desplazarse en el sentido del dedo:
 * - Dedo hacia arriba (`dy < 0`) desplaza hacia abajo (`canScrollForward`).
 * - Dedo hacia abajo (`dy > 0`) desplaza hacia arriba (`canScrollBackward`).
 */
        fun listCanScrollInDirection(
            dy: Float,
            canScrollBackward: Boolean,
            canScrollForward: Boolean,
        ): Boolean = when {
            dy < 0f -> canScrollForward
            dy > 0f -> canScrollBackward
            else -> false
        }
    }

    fun onMultiTouch() {
        aborted = true
    }

    fun onMove(
        deltaX: Float,
        deltaY: Float,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
        nowMs: Long = 0L,
    ): HistorySwipeAction {
        if (aborted) return HistorySwipeAction.IGNORE_OTHER_AXIS
        dx += deltaX
        dy += deltaY

        if (lockedVertical && curve != null) {
            return when (curve.onMove(deltaY, nowMs)) {
                -1 -> HistorySwipeAction.HISTORY_PREV
                1 -> HistorySwipeAction.HISTORY_NEXT
                else -> HistorySwipeAction.NONE
            }
        }
        if (lockedVertical) {
            return when {
                dy <= -thresholdPx -> {
                    dy = 0f
                    dx = 0f
                    HistorySwipeAction.HISTORY_PREV
                }
                dy >= thresholdPx -> {
                    dy = 0f
                    dx = 0f
                    HistorySwipeAction.HISTORY_NEXT
                }
                else -> HistorySwipeAction.NONE
            }
        }

        if (abs(dx) >= thresholdPx && abs(dx) > abs(dy) * dominanceRatio) {
            aborted = true
            return HistorySwipeAction.IGNORE_OTHER_AXIS
        }

        if (abs(dy) >= thresholdPx && abs(dy) > abs(dx) * dominanceRatio) {
            if (listCanScrollInDirection(dy, canScrollBackward, canScrollForward)) {
                aborted = true
                return HistorySwipeAction.IGNORE_OTHER_AXIS
            }
            lockedVertical = true
            val action = if (dy < 0f) HistorySwipeAction.HISTORY_PREV else HistorySwipeAction.HISTORY_NEXT
            curve?.primed(nowMs, if (dy < 0f) -1 else 1)
            dy = 0f
            dx = 0f
            return action
        }

        return HistorySwipeAction.NONE
    }
}

/**
 * 1.2.4: deslizar arriba ([onHistoryPrev]) o abajo ([onHistoryNext]) para recorrer el historial
 * de órdenes sin romper el scroll con mucha salida, ni `swipeRightToAccept`, ni pellizco ni pánico.
 *
 * - En la zona de salida (`LazyColumn`) se usa con [pass] = [PointerEventPass.Initial] y
 * [canScrollBackward]/[canScrollForward] conectados al `LazyListState`: si la lista puede
 * hacer scroll en esa dirección, el gesto cede sin consumir nada.
 * - En el contenedor principal (espacio vacío debajo de `InputLine`) se usa con
 * [pass] = [PointerEventPass.Main]: si `InputLine` o la salida ya consumieron el gesto,
 * no se dispara dos veces.
 */
fun Modifier.swipeVerticalHistory(
    canScrollBackward: () -> Boolean,
    canScrollForward: () -> Boolean,
    onHistoryPrev: () -> Unit,
    onHistoryNext: () -> Unit,
    pass: PointerEventPass = PointerEventPass.Main,
    speed: SwipeSpeed = SwipeSpeed.FAST,
 /** en vertical, la mitad derecha es solo historial (la izquierda sigue desplazando). */
    splitHalves: Boolean = false,
 /** true al poner el dedo en la mitad de historial, false al levantarlo (la lista no se mueve mientras). */
    onHistoryFinger: (Boolean) -> Unit = {},
): Modifier = composed {
    val split by rememberUpdatedState(splitHalves)
    val finger by rememberUpdatedState(onHistoryFinger)
    val scrollBack by rememberUpdatedState(canScrollBackward)
    val scrollFwd by rememberUpdatedState(canScrollForward)
    val prev by rememberUpdatedState(onHistoryPrev)
    val next by rememberUpdatedState(onHistoryNext)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dir = androidx.compose.ui.platform.LocalLayoutDirection.current
    val gestures = WindowInsets.systemGestures
    val edgeLeft by rememberUpdatedState(gestures.getLeft(density, dir).toFloat())
    val edgeRight by rememberUpdatedState(gestures.getRight(density, dir).toFloat())
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    var nodeCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    onGloballyPositioned { nodeCoords = it }.pointerInput(pass, speed, windowWidthPx) {
        val thresholdPx = speed.firstDp.dp.toPx()
        val cornerPx = GestureMap.PANIC_CORNER_DP.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
            if (down.type != PointerType.Touch) return@awaitEachGesture
            if (pass == PointerEventPass.Main && down.isConsumed) return@awaitEachGesture
            val p = down.position
            val visibleWidth = windowWidthPx.toFloat().takeIf { it > 0f } ?: size.width.toFloat()
            val originX = nodeCoords?.localToWindow(Offset.Zero)?.x ?: 0f
            val visibleX = HistorySwipeZone.toVisibleX(p.x, originX)
 // Mitad según el 50 % del ancho visible de la terminal, no del hijo con padding/insets.
            val historyOnly = HistorySwipeZone.isHistoryHalf(visibleX, visibleWidth, split)
            if (split && !historyOnly) return@awaitEachGesture
            val startAllowed = VerticalHistorySwipeDetector.isStartAllowed(
                x = p.x,
                y = p.y,
                width = size.width.toFloat(),
                edgeLeft = edgeLeft,
                edgeRight = edgeRight,
                panicCornerPx = cornerPx,
            )
 // un drag que empieza a la derecha NUNCA hace scroll, ni en el borde,
 // ni con un fling en curso, ni con un segundo dedo, ni si el evento se cancela.
            // Bloquear el desplazamiento de inmediato mediante nestedScroll.
            // No consumir el toque inicial: un enlace aún puede recibir el clic.
            if (historyOnly) finger(true)
            try {
            if (!startAllowed) {
                if (historyOnly) {
                    var dragged = false
                    while (true) {
                        val ev = awaitPointerEvent(pass)
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        dragged = HistorySwipeZone.blockEdgeMotion(dragged, ev.changes.size,
                            (c.position - p).getDistance(), viewConfiguration.touchSlop)
                        if (dragged) c.consume()
                        if (!c.pressed) break
                    }
                }
                return@awaitEachGesture
            }
            val detector = VerticalHistorySwipeDetector(thresholdPx = thresholdPx, curve = VerticalStepCurve.of(speed, density.density))
            var sumX = 0f
            var sumY = 0f
            while (true) {
                val ev = awaitPointerEvent(pass)
                if (ev.changes.count { it.pressed } > 1) {
                    detector.onMultiTouch()
                    if (historyOnly) {
                        ev.changes.forEach { it.consume() }
                        while (true) {
                            val rest = awaitPointerEvent(pass)
                            rest.changes.forEach { it.consume() }
                            val c = rest.changes.firstOrNull { it.id == down.id }
                            if (c == null || !c.pressed) break
                        }
                    }
                    return@awaitEachGesture
                }
                val c = ev.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                // La salida decide primero en Initial. Si ya tomó el arrastre,
                // el contenedor en Main no vuelve a avanzar por el historial.
                if (pass == PointerEventPass.Main && c.isConsumed && !detector.isLockedVertical) return@awaitEachGesture
                if (historyOnly && (c.position - p).getDistance() > viewConfiguration.touchSlop) c.consume()
                if (!c.pressed) return@awaitEachGesture
                if (!historyOnly && !detector.isLockedVertical && c.isConsumed) return@awaitEachGesture
                val d = c.position - c.previousPosition
                sumX += d.x
                sumY += d.y
                when (detector.onMove(d.x, d.y, !historyOnly && scrollBack(), !historyOnly && scrollFwd(), c.uptimeMillis)) {
                    HistorySwipeAction.HISTORY_PREV -> {
                        prev()
                        c.consume()
                    }
                    HistorySwipeAction.HISTORY_NEXT -> {
                        next()
                        c.consume()
                    }
                    HistorySwipeAction.IGNORE_OTHER_AXIS -> {
                        if (historyOnly) {
 // Eje horizontal en la mitad derecha: sigue bloqueando el scroll hasta soltar.
                            while (c.pressed) {
                                val rest = awaitPointerEvent(pass)
                                rest.changes.forEach { ch -> if (ch.id == down.id) ch.consume() }
                                val n = rest.changes.firstOrNull { it.id == down.id }
                                if (n == null || !n.pressed) break
                            }
                        }
                        return@awaitEachGesture
                    }
                    HistorySwipeAction.NONE -> {
                        if (detector.isLockedVertical) c.consume()
                    }
                }
            }
            } finally {
                if (historyOnly) finger(false)
            }
        }
    }
}


/**
 * pellizco a dos dedos para el tamaño de fuente. Escucha en la pasada Initial y
 * solo consume con 2 dedos, para no pelearse con el scroll, el historial ni el toque.
 * Debe aplicarse a una capa que llene el viewport ([GestureZone]), no al wrap del contenido.
 */
fun Modifier.pinchToZoom(
    currentSize: () -> Float,
    onZoom: (Float) -> Unit,
    onZoomEnd: () -> Unit,
): Modifier = this.then(
    Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var zooming = false
            var size = 0f
            while (true) {
                val ev = awaitPointerEvent(PointerEventPass.Initial)
                val n = ev.changes.count { it.pressed }
                if (n == 0) break
                if (n == 2) {
                    if (!zooming) {
                        zooming = true
                        size = currentSize()
                    }
                    val z = ev.calculateZoom()
                    if (z != 1f) {
                        size = FontZoom.apply(size, z)
                        onZoom(size)
                    }
                    ev.changes.forEach { it.consume() }
                }
            }
            if (zooming) onZoomEnd()
        }
    },
)

/**
 * Toque de un solo dedo, quieto, que no consume un arrastre ni un pellizco.
 * Sustituye a `clickable` en la rejilla: ese se comía los eventos de la zona entera.
 */
fun Modifier.onCleanTap(onTap: () -> Unit): Modifier = pointerInput(onTap) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
        if (down.isConsumed) return@awaitEachGesture
        if (awaitCleanRelease(down, viewConfiguration.touchSlop, rejectConsumed = true)) {
            currentEvent.changes.firstOrNull { it.id == down.id }?.consume()
            onTap()
        }
    }
}
