/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.api

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/*
 * Contrato entre la capa UI (APK-UI) y el motor (APK-LOGICA).
 * La UI solo depende de estas interfaces; LOGICA las implementa.
 * Cambios en este archivo: se acuerdan entre UI y LOGICA en el grupo.
 */

/** Datos del prompt `usuario@equipo:cwd$`. */
data class PromptInfo(
    val user: String = "user",
    val host: String = "android",
    val cwd: String = "~",
)

/** Lo que el motor devuelve al ejecutar una línea. */
sealed interface EngineEvent {
 /** Texto de salida; puede llevar secuencias ANSI (colores). */
    data class Output(val text: String, val isError: Boolean = false) : EngineEvent
 /** `clear`: limpiar la pantalla. */
    data object Clear : EngineEvent
 /** `theme <nombre>`: la UI aplica el tema (ids en ui.theme.TerminalThemes). */
    data class SetTheme(val themeId: String) : EngineEvent
 /** Abrir pantallas propias de la UI. */
    data object OpenSettings : EngineEvent
    data class OpenManual(val topic: String? = null) : EngineEvent
 /**
 * Pedir un permiso de Android en el momento de usarlo (nunca al arrancar).
 * La UI solo acepta una lista cerrada (hoy: POST_NOTIFICATIONS). Si se concede y hay
 * [retryLine], la UI la vuelve a ejecutar UNA sola vez.
 */
    data class RequestPermission(val permission: String, val retryLine: String? = null) : EngineEvent
 /** `screenshot`: no disponible ; la UI responde que no está disponible. */
    data object CaptureTerminal : EngineEvent
 /** `palette`: la UI abre la paleta (igual que la pulsación larga en el fondo). */
    data object OpenPalette : EngineEvent
 /** `config import`: no disponible ; los ajustes van dentro de `backup export/import`. */
    data object PickConfigFile : EngineEvent
 /** `btop`: monitor moderno en vivo a pantalla completa (estética btop++). */
    data object OpenBtop : EngineEvent
 /** `htop`: monitor clásico interactivo a pantalla completa (estética htop). */
    data object OpenHtop : EngineEvent
 /** `cmatrix`: la UI abre la animación lluvia Matrix a pantalla completa. */
    data object OpenCmatrix : EngineEvent
 /** 1.2.9: `sl` animado (SlFrames). La salida estática del comando queda como respaldo. */
    data object OpenSl : EngineEvent
 /** `config export file`: no disponible ; los ajustes van dentro de `backup export/import`. */
    data class ExportConfigFile(val name: String, val text: String) : EngineEvent
 /** `pipes`: salvapantallas animado de tuberías Unicode (1..8 tuberías, estilo 0..2). */
    data class OpenPipes(val pipes: Int = 5, val style: Int = 0) : EngineEvent
 /** `cbonsai` / `bonsai`: bonsái ASCII procedural (`-l` vivo, `-i` infinito, `-b` cerezo). */
    data class OpenBonsai(
        val live: Boolean = true,
        val infinite: Boolean = false,
        val blossom: Boolean = false,
    ) : EngineEvent
 /** `tty-clock` / `clock`: reloj digital gigante de bloques Unicode (`-C color`). */
    data class OpenTtyClock(val color: String = "green") : EngineEvent
    /** `servidores`, `ordenes`: panel de administración o una acción sobre un servidor (ver CommandResult). */
    data class FindOutput(val query: String) : EngineEvent
    data class CopyOutput(val which: String) : EngineEvent
    data class OpenAdmin(val target: String) : EngineEvent
 /**
 * 2.0.0-alpha1: `linux`: la UI pide la sesión a `AppDependencies.linuxProvider.open()` (fuera del
 * hilo principal) y la muestra en la terminal. Si no hay Linux o devuelve null, avisa en pantalla.
 */
    data object OpenLinux : EngineEvent
}

/** Motor de comandos. LOGICA lo implementa; la UI usa un falso mientras tanto. */
interface TerminalEngine {
    val prompt: StateFlow<PromptInfo>

 /** Ejecuta una línea. Emite eventos y termina al acabar el comando. */
    fun execute(line: String): Flow<EngineEvent>

 /** Sugerencias para TAB / barra de sugerencias a partir de lo escrito. */
    fun complete(partial: String): List<String>

 /**
 * Sugerencias en vivo mientras se escribe: primero salidas de emergencia, luego comandos
 * y alias, y al final apps como «open <nombre>» (la UI puede mostrar solo el nombre).
 */
    fun suggest(partial: String): List<String> = complete(partial)

 /** Olvida la lista de apps en caché (la UI lo llama al volver a primer plano o al cambiar paquetes). */
    fun invalidateApps() {}

 /** Nº de apps abribles (sin este launcher), para «Packages» de fastfetch. Sin permisos nuevos. */
    fun appCount(): Int = 0

 /** Predicción en gris tras el cursor: la línea completa que se propone, o null. Nunca ejecuta. */
    fun predict(partial: String): String? = null

 /** código de salida de la última orden del launcher (`$?`); null = no se sabe. */
    fun lastExitCode(): Int? = null

 /** La UI avisa del ancho real en columnas (al medir o girar); help y apps se ajustan a él. */
    fun setColumns(columns: Int) {}

 /** Historial, del más antiguo al más reciente. */
    fun history(): List<String>

 /**
 * Lee un archivo de configuración elegido con SAF (tras [EngineEvent.PickConfigFile]),
 * lo valida y enseña el diff. No aplica nada: deja una confirmación pendiente.
 */
    fun importConfig(uri: android.net.Uri): Flow<EngineEvent> = emptyFlow()

 /**
 * Texto de la confirmación pendiente (p. ej. «Aplicar 3 cambios de configuración») o null.
 * Mientras no sea null, la UI debe enviar a [execute] también la línea VACÍA al pulsar Intro:
 * Intro en la línea vacía (o «config apply») confirma; cualquier otra orden cancela.
 */
    fun pendingConfirmation(): String? = null

 /**
 * Líneas para pintar una sola vez al arrancar: aviso si la configuración guardada está rota
 * y la leyenda de gestos del primer arranque de la 1.1.0. Se consumen al leerlas.
 */
    fun startupMessages(): List<EngineEvent> = emptyList()

 /** etiqueta de la app con ese nombre exacto, o null. Sin parecidos. */
    fun appFor(name: String): String? = null

    /** Texto del alias [name] guardado en el launcher, o null. */
    fun alias(name: String): String? = null

 /** etiquetas de las apps para TAB sin Linux encendido. */
    fun appLabels(): List<String> = emptyList()

    /** Existing launcher list, with its sort order and hidden packages applied. */
    fun visibleApps(): List<org.nivoshell.penguinshell.core.AppMatcher.App> = emptyList()

 /** app predicha en gris en la línea (null si no hay o si la primera palabra es una orden real). */
    fun predictApp(
        text: String,
        isCommand: (String) -> Boolean,
        isGuestOnly: (String) -> Boolean = { false },
    ): org.nivoshell.penguinshell.core.AppGhost.Ghost? = null

 /** abre la app con esa clave; null si se abrió, o el mensaje de error. */
    fun launchApp(key: String): String? = "Las aplicaciones no están disponibles."

    /** Shortcuts published by an app (id to label). Empty unless this is the default launcher. */
    fun appShortcuts(key: String): List<Pair<String, String>> = emptyList()

    /** Opens one of them. Returns null, or a message for the user. */
    fun launchShortcut(key: String, id: String): String? = "Los accesos rápidos no están disponibles."
}

/** Ajustes persistentes. LOGICA (módulo data) lo implementa. */
interface SettingsStore {
    val settings: StateFlow<TerminalSettings>
    fun update(transform: (TerminalSettings) -> TerminalSettings)
}

data class TerminalSettings(
    val user: String = "user",
    val host: String = "android",
    val themeId: String = "carbon",
    val fontSizeSp: Float = 15f,
 /** Widgets de cabecera (fase 2). */
    val showClock: Boolean = true,
    val showBattery: Boolean = true,
    val showNotifications: Boolean = false,
 /** Apps favoritas (etiqueta visible o nombre de paquete) para `open <fav>`. */
    val favorites: List<String> = emptyList(),
 /** 1.1.0: cabecera (hora/batería) visible. Apagada por defecto (`set header on`). */
    val showHeader: Boolean = false,
 /** Predicciones en línea al escribir (`set hint off`). */
    val showHint: Boolean = true,
 /** 1.1.0: «largo» = `usuario@equipo:~$` (por defecto), «corto» = `~ ›`. */
    val promptStyle: String = "largo",
 /** 1.1.0: partir las líneas largas (`set wrap off` = scroll horizontal). */
    val wrap: Boolean = true,
 /** 1.1.0: microanimaciones (cursor, fundido). La UI además respeta «Quitar animaciones» del sistema. */
    val anim: Boolean = true,
 /** 1.2.2: color del prompt (`user@host`). "default" = verde en minimo y color del tema en el resto. */
    val promptColor: String = "default",
 /** 1.2.2: ocultar la barra inferior de navegación/gestos (`set hide-nav on|off`). Oculta por defecto. */
    val hideNavBar: Boolean = true,
 /** vibración breve (historial, ejecutar, copiar, pegar, paleta) (`set haptic on|off`). Activada por defecto. */
    val haptic: Boolean = true,
 /** 1.2.9: líneas que se guardan en pantalla (memoria en sesiones largas). `set scrollback N`. */
    val scrollback: Int = 5000,
 /** 1.2.10 / doble toque reservado (`none`). */
    val gestureDoubleTap: String = "none",
 /** 1.2.10: pulsación larga en el fondo: palette|clear|none (`set gesture-hold`). */
    val gestureLongPress: String = "copy",
 /** 1.2.13: orden de `apps` y de las sugerencias de apps: name|recent|frequent (`set app-sort`). */
    val appSort: String = "name",
 /** indicador «ctrl» del Ctrl fijo por pulsación larga (`set ctrl-hint`, alias `extra-keys`). */
    val extraKeys: Boolean = true,
 /**
 * abrir el teclado solo al abrir la app y al volver a ella (`set keyboard auto on|off`).
 * Por defecto on. No se abre con un diálogo, una superposición o una contraseña pendiente (lo decide UI).
 */
    val keyboardAuto: Boolean = true,
    /** Forma del cursor de la terminal: block, bar o underline. */
    val cursorStyle: String = "block",
    /** Dice cuánto ha tardado una orden larga y avisa con una vibración breve. */
    val showDuration: Boolean = true,
    /** Diámetro preferido en dp. La superficie puede reducirlo para que quepan todas las apps. */
    val mobileIconSize: Int = 80,
    val mobileIntensity: Int = 100,
    val mobileGravity: Boolean = false,
    val mobileAutoRotate: Boolean = false,
    val mobilePauseOnSaver: Boolean = false,
    val mobileMinimalIcons: Boolean = false,
    /** Android system status bar on the mobile home and app drawer only. */
    val mobileStatusBar: Boolean = true,
    /** Vibration for icon impacts. Needs `haptic`, like every other vibration. */
    val mobileCollisionHaptics: Boolean = true,
    /** Local motion cues, suspended automatically during power saving. */
    val mobileMotionLight: Boolean = false,
    val mobileDrawerButton: Boolean = false,
    val mobileSearchButton: Boolean = false,
    val mobileReduceFps: Boolean = false,
    /** 0 suppresses sensor impulses without changing gravity or touch. */
    val mobileShakeSensitivity: Int = 100,
    /** Icon arrangement while gravity is off: free|order|orbit (`set icon-layout`). */
    val mobileLayout: String = "free",
    /** How much an icon flattens and wobbles. 0 keeps every icon rigid. */
    val mobileElasticity: Int = 50,
    /** Up to 120 fps during gestures and fast motion on screens that support it. */
    val mobileSmooth: Boolean = true,
    /** Tap the background to push nearby icons with a wave. */
    val mobileFieldGestures: Boolean = true,
    /** Long rebounds, spin and showy openings. Off keeps one soft rebound for everything. */
    val mobileLively: Boolean = false,
    /** Connections between nearby icons on Home, and with the finger while it pulls. */
    val mobileLinks: Boolean = true,
    /** Look of the connections: line|elastic|energy|dots|stars (`set link-style`). */
    val mobileLinkStyle: String = "line",
    /** Actions for gestures on the empty mobile background. See HomeAction for the tokens. */
    val mobileSwipeUp: String = "drawer",
    val mobileSwipeDown: String = "notifications",
    val mobileSwipeLeft: String = "search",
    val mobileSwipeRight: String = "search",
    val mobileDoubleTap: String = "reach",
    val mobileHold: String = "magnet",
    /** Draw every icon with the accent color. Takes precedence over simplified artwork. */
    val mobileTintIcons: Boolean = false,
    /** Package name of an installed icon pack, or empty for the original icons. */
    val mobileIconPack: String = "",
    /** App drawer as floating balls or as a grid with names: balls|names (`set drawer-style`). */
    val mobileDrawerStyle: String = "balls",
    /** Letters along the side of the drawer to jump to an app. */
    val mobileLetterRail: Boolean = true,
    /** The apps that are opened most, next to the search bar of the drawer. */
    val mobileFrequent: Boolean = true,
    /** Soft shadow under every icon. */
    val mobileShadow: Boolean = true,
    /** App groups (see AppTags) with their own ball on Home, separated by commas. */
    val mobileGroups: String = "",
    /** Icons that drift, bounce and follow the phone. Off keeps them still, in order and easy to place. */
    val mobilePhysics: Boolean = true,
    /** Order of the balls of Home after placing them by hand. See HomeOrder. */
    val mobileOrder: String = "",
)

/** Copia de seguridad e importación de la configuración (fichero local). LOGICA (data) lo implementa. */
interface BackupService {
 /** Exporta la configuración; devuelve un texto para el usuario (p. ej. dónde quedó la copia). */
    suspend fun export(): Result<String>

 /** Importa desde un documento elegido con el selector del sistema (sin permisos de almacenamiento). */
    suspend fun import(uri: android.net.Uri): Result<Unit>
}

/**
 * Salida de emergencia. Debe funcionar SIEMPRE, sin depender del motor ni de proot.
 * LOGICA (módulo system) la implementa; el botón de pánico de la UI la llama directa.
 */
interface EmergencyExit {
 /** Abre el selector de pantalla de inicio de Android / ajustes de launcher. */
    fun openHomeChooser(context: Context)
}
