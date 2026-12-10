/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.core

/**
 * mantener UN dedo quieto ~2,8 s en cualquier punto de la terminal limpia la pantalla (como `clear`).
 * Sin indicador visual. La pulsación larga de siempre (copiar una línea de salida, pegar en la línea de órdenes) pasa a hacerse AL
 * SOLTAR si se suelta entre su umbral y [CLEAR_MS]; pasado [CLEAR_MS] se limpia y no se copia ni se pega.
 * No hace nada en pantalla completa (nano, vim, less), con dos dedos, al pellizcar ni al desplazar.
 */
object HoldClear {
    const val CLEAR_MS = 2800L

    enum class Release { NONE, LONG_PRESS }

    fun enabled(altScreen: Boolean): Boolean = !altScreen

 /** Se dispara al llegar a [CLEAR_MS] con un solo dedo y sin moverse más allá del touchSlop. */
    fun shouldFire(elapsedMs: Long, multi: Boolean, moved: Boolean, altScreen: Boolean): Boolean =
        enabled(altScreen) && !multi && !moved && elapsedMs >= CLEAR_MS

 /** Qué hacer al soltar tras [elapsedMs] (la pulsación larga empezó en [longMs]). */
    fun onRelease(elapsedMs: Long, longMs: Long, longPressEnabled: Boolean, multi: Boolean, moved: Boolean): Release =
        if (longPressEnabled && !multi && !moved && elapsedMs >= longMs && elapsedMs < CLEAR_MS) Release.LONG_PRESS else Release.NONE

 /**
 * resultado de la fase armada (sin indicador visual ). Un cancel (teclado, giro,
 * ACTION_CANCEL, o que `pointerInput` se recomponga) no es un soltar: no copia, no pega y no limpia.
 */
    enum class ArmedEnd { CLEAR, LONG_PRESS, NONE }

    fun armedEnd(timeout: Boolean, releasedCleanly: Boolean, longPressEnabled: Boolean): ArmedEnd = when {
        timeout -> ArmedEnd.CLEAR
        releasedCleanly && longPressEnabled -> ArmedEnd.LONG_PRESS
        else -> ArmedEnd.NONE
    }

 /** [android.view.MotionEvent.ACTION_CANCEL] (3). Un cancel no es un soltar. */
    const val MOTION_CANCEL = 3
    fun isCancelAction(actionMasked: Int?): Boolean = actionMasked == MOTION_CANCEL
}


/**
 * microanimaciones de la línea de órdenes. Con `set anim off` o las animaciones del sistema
 * apagadas no se mueve nada.
 */
object LineFx {
 /** Desplazamiento máximo del rebote al llegar al tope del historial, en dp (↑ sube, ↓ baja). */
    const val BOUNCE_DP = 5f
 /** Opacidad de partida del texto recién aceptado con Tab/deslizar (se funde a 1). */
    const val THEME_FADE_MS = 280

    fun bounceDp(up: Boolean, anim: Boolean): Float = if (!anim) 0f else if (up) -BOUNCE_DP else BOUNCE_DP
    fun themeFadeMs(anim: Boolean): Int = if (anim) THEME_FADE_MS else 0
}

/**
 * animación de la parte autocompletada (Tab / deslizar →). Un velo del color del fondo cubre solo
 * los caracteres añadidos y se desvanece de forma continua ([MS], desaceleración); se dibuja en la fase de
 * dibujo (un `Animatable` leído en `drawWithContent`): ni la línea ni la salida se recomponen por fotograma.
 */
object AcceptFx {
    const val MS = 220
 /** desaceleración enfática (Material 3 emphasized decelerate). */
    val EASING = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
 /** anchura del borde suave del barrido, como fracción del tramo completado. */
    const val SOFT = 0.35f

 /** x del frente del barrido para un progreso 0..1 (empieza antes del tramo y acaba pasado). */
    fun sweepFront(left: Float, width: Float, soft: Float, progress: Float): Float =
        left + (width + soft) * progress.coerceIn(0f, 1f)

 /** Opacidad con la que arranca lo completado (0 = invisible, 1 = normal). */
    const val START_VISIBLE = 0.25f

    fun durationMs(anim: Boolean): Int = if (anim) MS else 0

 /** Primer carácter nuevo: longitud del prefijo común entre la línea antes y después de completar. */
    fun fromIndex(before: String, after: String): Int {
        val n = minOf(before.length, after.length)
        var i = 0
        while (i < n && before[i] == after[i]) i++
        return i
    }

 /**
 * Hay algo que animar y es seguro hacerlo (sin contraseña). El modo sesión Linux no lo apaga: [from] y
 * [length] son del texto visible (la transformación del centinela ya lo quita antes de medir el texto).
 */
    fun applies(from: Int, length: Int, password: Boolean): Boolean = !password && from in 0 until length

 /** Opacidad del velo (1 - visible) para una fracción [fraction] 0..1 de la animación. */
    fun veilAlpha(fraction: Float): Float = (1f - (START_VISIBLE + (1f - START_VISIBLE) * fraction.coerceIn(0f, 1f))).coerceIn(0f, 1f)
}

/**
 * limpiar con un desvanecimiento breve (alpha + subida ligera, solo capa). La limpieza real se
 * aplaza [MS]; cualquier salida o línea nueva que llegue antes la completa al instante (nada se retrasa,
 * nada se pierde). Nunca en pantalla completa ni con `set anim off` / animaciones del sistema apagadas.
 */
object ClearFx {
    const val MS = 260

 /**
 * duración de la animación visible (historial + prompt). Acaba ANTES del vaciado real ([MS]),
 * para que cuando la lista se vacíe el prompt ya esté arriba y no haya ningún fotograma intermedio.
 */
    const val SLIDE_MS = 220

 /** curva enfática (Material 3 «emphasized decelerate»). */
    val EASING = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

 /**
 * cuánto sube el prompt (px) con la salida aún en pantalla: hasta donde quedará con la lista
 * vacía. Con la altura real ya vacía devuelve 0 aunque [progress] sea 1 (sin salto al vaciar).
 */
    fun promptShiftPx(outputHeightPx: Int, emptyHeightPx: Int, progress: Float): Float =
        (outputHeightPx - emptyHeightPx).coerceAtLeast(0) * progress.coerceIn(0f, 1f)
    const val SHIFT_DP = 14f
    const val END_ALPHA = 0f

    fun shouldAnimate(anim: Boolean, systemAnim: Boolean, altScreen: Boolean, hasLines: Boolean): Boolean =
        anim && systemAnim && !altScreen && hasLines
}

/** Estado del desvanecimiento de `clear`: un único aplazado; [flush] lo completa de inmediato (idempotente). */
class ClearFader(private val doClear: () -> Unit, private val onFading: (Boolean) -> Unit) {
    var pending = false
        private set

 /** @return true si queda aplazado (la UI debe animar y llamar a [complete] tras [ClearFx.MS]). */
    fun request(animate: Boolean): Boolean {
        if (pending) return true
        if (!animate) { doClear(); return false }
        pending = true
        onFading(true)
        return true
    }

    fun complete() = flush()

    fun flush() {
        if (!pending) return
        pending = false
        doClear()
        onFading(false)
    }

 /**
 * cualquier mutación de la lista que no sea el propio [doClear] pasa por aquí.
 * Si hay un fade en curso, lo completa antes, para que un aviso, un `ping` o un `clear` de bash
 * no se borren cuando llegue [complete].
 */
    inline fun ahead(block: () -> Unit) {
        flush()
        block()
    }
}

/**
 * paneles y ajustes: fundido con una escala mínima (solo capa). Con `set anim off`, al instante.
 */
object PanelFx {
    const val ENTER_MS = 240
    const val EXIT_MS = 160
    const val ENTER_SCALE = 0.97f
    const val EXIT_SCALE = 0.985f

    fun enterMs(anim: Boolean): Int = if (anim) ENTER_MS else 0
    fun exitMs(anim: Boolean): Int = if (anim) EXIT_MS else 0
}

/**
 * fundido cruzado al cambiar de tema: el fondo pasa del color viejo al nuevo y el contenido emerge
 * de él (velo del fondo que se desvanece). Curva estándar enfatizada; sin animar con `set anim off`.
 */
object ThemeFx {
    const val VEIL_MS = 320
    const val VEIL_START = 0.9f
    val EASING = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
}

/**
 * micro-fundido de la salida nueva: 180 ms con desaceleración y una subida de 3 dp que se posa.
 * Solo capa (alfa + traslación); bloques grandes (> 200 líneas) entran sin animar.
 */
object OutputFx {
    const val MS = 180
    const val RISE_DP = 3f
    val EASING = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
 /** Desplazamiento (dp, hacia abajo) para una opacidad [alpha] en curso: 0 al terminar. */
    fun riseDp(alpha: Float): Float = RISE_DP * (1f - alpha.coerceIn(0f, 1f))
}
