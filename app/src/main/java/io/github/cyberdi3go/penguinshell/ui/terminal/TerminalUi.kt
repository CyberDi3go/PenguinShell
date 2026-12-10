/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.input.TextFieldValue
import io.github.cyberdi3go.penguinshell.ui.SearchState
import io.github.cyberdi3go.penguinshell.ui.TermLine

/**
 * Estado que pinta la terminal (1.1.0). Sin dependencias de Android ni del ViewModel:
 * así se puede renderizar en tests (Paparazzi) con datos de ejemplo.
 */
@Immutable
data class TerminalUiState(
    val lines: List<TermLine>,
    val prompt: String,
 /** [prompt] es la línea en curso de una orden de Linux (sin colores del launcher). */
    val promptPlain: Boolean = false,
    val input: TextFieldValue,
 /** Sugerencias tal cual las da el motor (`suggest`): salidas, órdenes y `open <app>`. */
    val suggestions: List<String> = emptyList(),
    val running: Boolean = false,
    val search: SearchState? = null,
    val wrap: Boolean = true,
    val maxLineChars: Int = 0,
 /** Cabecera tenue (`set header on`), p. ej. «15:42 · 85 %». null = apagada. */
    val header: String? = null,
 /** Aviso breve y tenue (p. ej. «línea copiada»). null = nada. */
    val toast: String? = null,
 /** Confirmación pendiente del motor (importar configuración…): se enseña en la línea vacía. */
    val confirm: String? = null,
 /** Pista en la línea vacía: desde la 1.1.0 no se pinta (solo prompt y cursor). */
    val showHint: Boolean = true,
 /** Predicción del motor (`predict`) para lo escrito: la línea completa, o null. */
    val prediction: String? = null,
 /** 1.2.2: color elegido para `user@host` ("default" = verde en minimo, tema en el resto). */
    val promptColor: String = "default",
 /** código de salida de la última orden si no es 0 (se pinta en el color de error del tema). */
    val exitCode: Int? = null,
 /** vibración breve en copiar/pegar/paleta (`set haptic on`). */
    val haptic: Boolean = true,
 /** contador del rebote en el tope del historial y su dirección (true = arriba). */
    val edgeBounce: Int = 0,
    val edgeBounceUp: Boolean = true,
 /** contador de «predicción aceptada» (fundido breve del texto). */
    val acceptTick: Int = 0,
 /** desde qué carácter de la línea llega lo autocompletado (solo esa parte se anima). */
    val acceptFrom: Int = 0,
 /** la salida se está desvaneciendo antes de limpiarse. */
    val clearFading: Boolean = false,
 /** enseñar el indicador «ctrl» con el Ctrl fijo armado (`set ctrl-hint`). */
    val ctrlHint: Boolean = true,
 /** Ctrl fijo armado (pulsación larga en la línea): la siguiente letra va con Ctrl. */
    val ctrlArmed: Boolean = false,
 /** controles de pestañas en la fila de teclas extra (null = sin pestañas: versión sin Linux). */
    val tabBar: TabBar? = null,
 /**
 * 2.0.0-alpha1: sesión Linux abierta. Se ve el indicador «Linux», [prompt] es la línea en curso
 * del shell (sin colores del launcher) y la entrada va al pty.
 */
    val linux: Boolean = false,
 /**
 * la sesión pide una contraseña (eco apagado): la línea se enmascara, sin
 * predicción, y TalkBack solo dice "Password input".
 */
    val password: Boolean = false,
 /** velocidad de los gestos de historial arriba/abajo (Ajustes). */
    val swipeSpeed: io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed =
        io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed.DEFAULT,
 /** pantalla completa (`ESC[?1049h`): rejilla a pintar, o null; [screenVersion] sube con cada cambio. */
    val vtScreen: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen? = null,
    val screenVersion: Int = 0,
 /** red del guest (`linux red`), o null si no se sabe (no se enseña). */
    val netOn: Boolean? = null,
 /** destino de la línea según [LineRouter] (launcher, Linux o desconocido). */
    val routeTarget: io.github.cyberdi3go.penguinshell.core.LineRouter.Target =
        io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER,
)

/** Todo lo que la terminal puede pedir. Cada gesto tiene aquí su acción y su orden equivalente. */
@Immutable
data class TerminalActions(
    val onInputChange: (TextFieldValue) -> Unit = {},
    val onSubmit: () -> Unit = {},
 /** Deslizar → o TAB: aceptar la sugerencia. */
    val onAccept: () -> Unit = {},
 /** Ctrl+W / TalkBack: borrar la última palabra. */
    val onDeleteWord: () -> Unit = {},
 /** deslizar ← borra TODA la línea de órdenes (nunca ejecuta). */
    val onClearLine: () -> Unit = {},
    val onHistoryPrev: () -> Unit = {},
    val onHistoryNext: () -> Unit = {},
 /** Pulsación larga de un dedo en el fondo o la salida: paleta (con la línea pulsada, si hay). */
    val onPalette: (TermLine?) -> Unit = {},
 /** pulsación larga de un dedo sobre una línea de salida: copiarla. */
    val onCopyLine: (TermLine) -> Unit = {},
 /** pulsación larga sobre la línea de órdenes: pegar el portapapeles (solo inserta). */
    val onPaste: () -> Unit = {},
 /** doble toque en la salida: saltar al final y volver a seguirlo. */
    val onJumpEnd: () -> Unit = {},
 /** Doble toque: limpiar la pantalla (`clear`). */
    val onClear: () -> Unit = {},
 /** mantener pulsado ~2,8 s: limpiar la pantalla. */
    val onHoldClear: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onPanic: () -> Unit = {},
    val onZoom: (Float) -> Unit = {},
    val onZoomEnd: () -> Unit = {},
 // Ctrl+R
    val onSearchStart: () -> Unit = {},
    val onSearchQuery: (String) -> Unit = {},
    val onSearchOlder: () -> Unit = {},
    val onSearchRun: () -> Unit = {},
    val onSearchAccept: () -> Unit = {},
    val onSearchCancel: () -> Unit = {},
 /** arrastre horizontal sobre el texto: mover el cursor [Int] caracteres. */
    val onMoveCursor: (Int) -> Unit = {},
 /** pulsación larga en la línea (o acción de TalkBack): armar/desarmar Ctrl fijo. */
    val onToggleCtrl: () -> Unit = {},
 /** 1.3.0: Ctrl+letra desde un teclado físico (A, E, U, K, C, L…). false = sin efecto. */
    val onCtrl: (Char) -> Boolean = { false },
 /**
 * Retroceso con la línea local vacía en una sesión Linux (manda DEL al pty).
 * false = no aplica (fuera de la sesión o con texto local).
 */
    val onSessionBackspace: () -> Boolean = { false },
 /**
 * Intro en el campo de contraseña (modo oculto). Se lee del `EditText` sin
 * `String`, se manda y se vacía ([io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.submit]).
 */
    val onSecretSubmit: (io.github.cyberdi3go.penguinshell.ui.linux.SecretSource) -> Unit = {},
 /** bytes crudos al pty desde la vista de entrada de la pantalla completa. */
    val onRawInput: (String) -> Unit = {},
 /** tecla de la fila extra. */
    val onExtraKey: (ExtraKey) -> Unit = {},
 /** celdas que caben en la pantalla completa (columnas, filas). */
    val onScreenSize: (Int, Int) -> Unit = { _, _ -> },
 /** abrir el panel de estado de Linux al tocar el indicador. */
    val onOpenLinuxStatus: () -> Unit = {},
)

/**
 * Reservado para `TerminalViewModel.pickSuggestion`. La fila de chips ya no se pinta;
 * las apps se abren con el comando `apps`.
 */
@Immutable
data class SuggestionItem(val label: String, val line: String, val isApp: Boolean)

object SuggestionView {
 /**
 * Predicción tras el cursor (estilo fish/zsh): lo que falta de [prediction] si empieza
 * por lo escrito. Solo se ve; Tab o deslizar → la escribe, e Intro la ejecuta.
 * El motor (`Suggester.predict`) solo predice comandos y alias, no nombres de apps.
 */
    fun ghost(input: String, prediction: String?): String =
        if (prediction != null && input.isNotBlank() && prediction.length > input.length && prediction.startsWith(input)) {
            prediction.substring(input.length)
        } else {
            ""
        }
}
