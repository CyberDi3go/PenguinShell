/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui

import android.annotation.SuppressLint
import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import io.github.cyberdi3go.penguinshell.ui.terminal.EditLine
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKey
import io.github.cyberdi3go.penguinshell.ui.terminal.ExtraKeys
import io.github.cyberdi3go.penguinshell.ui.terminal.KeyAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.cyberdi3go.penguinshell.api.EmergencyExit
import io.github.cyberdi3go.penguinshell.api.EngineEvent
import io.github.cyberdi3go.penguinshell.api.ShellSession
import io.github.cyberdi3go.penguinshell.core.EnterAppGhost
import io.github.cyberdi3go.penguinshell.ui.linux.LineChunk
import io.github.cyberdi3go.penguinshell.ui.linux.OutputBurst
import io.github.cyberdi3go.penguinshell.ui.linux.LinuxSessionController
import io.github.cyberdi3go.penguinshell.ui.linux.SessionKeys
import io.github.cyberdi3go.penguinshell.ui.terminal.SuggestionView
import io.github.cyberdi3go.penguinshell.api.PromptInfo
import io.github.cyberdi3go.penguinshell.api.SettingsStore
import io.github.cyberdi3go.penguinshell.api.TerminalEngine
import io.github.cyberdi3go.penguinshell.api.TerminalSettings
import io.github.cyberdi3go.penguinshell.ui.fake.FakeSettingsStore
import io.github.cyberdi3go.penguinshell.ui.safemode.SafeModeGuard
import io.github.cyberdi3go.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.net.Uri
import android.os.Build
import io.github.cyberdi3go.penguinshell.R
import io.github.cyberdi3go.penguinshell.api.BackupService
import io.github.cyberdi3go.penguinshell.api.HeaderStatus
import io.github.cyberdi3go.penguinshell.api.StatusProvider
import io.github.cyberdi3go.penguinshell.ui.ansi.AnsiParser
import io.github.cyberdi3go.penguinshell.ui.fake.FakeBackupService
import io.github.cyberdi3go.penguinshell.ui.fake.FakeStatusProvider
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

/** Petición de permiso en curso. Igualdad por identidad: cada petición es única. */
class PermissionRequest(val permission: String, val retryLine: String?)

enum class LineKind { Command, Output, Error, System }

/** Una línea de la pantalla. Inmutable; [id] es la clave estable de la lista. */
@Immutable
data class TermLine(
    val id: Long,
    val text: String,
    val kind: LineKind,
 /** Prompt pintado delante (solo en líneas de orden). */
    val prefix: String = "",
 /** Interlineado más prieto (arte ASCII de fastfetch). */
    val tight: Boolean = false,
 /** Bloque de salida para el fundido (0 = ya visible, sin animar). */
    val blockId: Long = 0L,
)

@Immutable
data class Suggestions(val items: List<String> = emptyList())

sealed interface Screen {
    data object Terminal : Screen
    data object Settings : Screen
    data class Manual(val topic: String?) : Screen
    data object Palette : Screen
    data object LinuxStatus : Screen
    data object Distros : Screen
    data object Btop : Screen
    data object Htop : Screen
    data object Cmatrix : Screen
    data object Sl : Screen
    data class Pipes(val pipes: Int = 5, val style: Int = 0) : Screen
    data class Bonsai(val live: Boolean = true, val infinite: Boolean = false, val blossom: Boolean = false) : Screen
    data class TtyClock(val color: String = "green") : Screen
}

/** Búsqueda inversa en el historial (Ctrl+R). [matchIndex] es el índice en history() o -1. */
@Immutable
data class SearchState(
    val query: String = "",
    val matchIndex: Int = -1,
    val match: String? = null,
)

sealed interface EngineStatus {
    data object Starting : EngineStatus
    data object Ready : EngineStatus
    data class Failed(val reason: String) : EngineStatus
}

/**
 * Estado de la terminal. Sobrevive a recreaciones de la actividad.
 * Toda llamada al motor está protegida: una excepción del motor nunca tumba la UI.
 */
@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TerminalViewModel(app: Application) : AndroidViewModel(app) {

    val emergencyExit: EmergencyExit = runCatching { AppDependencies.emergencyExit }
        .getOrDefault(io.github.cyberdi3go.penguinshell.ui.fake.FakeEmergencyExit)

    private val guard = SafeModeGuard(app)

    private val settingsHolder = MutableStateFlow<SettingsStore>(FakeSettingsStore(null))
 /** Ajustes actuales (de memoria hasta que el store real esté listo). */
    private val _settings = MutableStateFlow(TerminalSettings())
    val settings: StateFlow<TerminalSettings> = _settings.asStateFlow()

    private var engine: TerminalEngine? = null

    var engineStatus by mutableStateOf<EngineStatus>(EngineStatus.Starting)
        private set
    var screen by mutableStateOf<Screen>(Screen.Terminal)
    var prompt by mutableStateOf(PromptInfo())
        private set
    var input by mutableStateOf(TextFieldValue(""))
        private set
    var running by mutableStateOf(false)
        private set
    var suggestions by mutableStateOf(Suggestions())
        private set

 /** Predicción en gris (`engine.predict`) y el texto para el que se calculó. */
    var prediction by mutableStateOf<String?>(null)
        private set
    var predictionFor by mutableStateOf("")
 /** ghost de app ya calculado (en segundo plano) para [predictedGhostFor], listo para Intro. */
    private var predictedGhost: io.github.cyberdi3go.penguinshell.core.AppGhost.Ghost? = null
    private var predictedGhostFor: String = ""
 /** app aceptada con Tab/deslizar; Intro la abre mientras el texto no se edite. */
 /** avisos hápticos para la UI (la vista los ejecuta con performHapticFeedback). Nunca bloquea. */
    val hapticEvents = kotlinx.coroutines.flow.MutableSharedFlow<io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind>(
        extraBufferCapacity = 8, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    private val edgeGate = io.github.cyberdi3go.penguinshell.core.HapticPolicy.EdgeGate()
 /** sube en cada tope del historial (una vez por tope): la línea hace un pequeño rebote. */
    var edgeBounce by mutableIntStateOf(0)
        private set
 /** dirección del último rebote (true = arriba). */
    var edgeBounceUp by mutableStateOf(true)
        private set
 /** sube al aceptar una predicción con Tab/deslizar: el texto entra con un fundido breve. */
    var acceptTick by mutableIntStateOf(0)
        private set
 /** primer carácter autocompletado (solo ese tramo se anima). */
    var acceptFrom by mutableIntStateOf(0)
        private set
 /** la salida se desvanece antes de limpiarse. */
    var clearFading by mutableStateOf(false)
        private set
    private fun noteCompletion(before: String, after: String) {
        acceptFrom = io.github.cyberdi3go.penguinshell.core.AcceptFx.fromIndex(before, after)
        acceptTick++
    }
    private fun buzz(kind: io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind) {
        if (_settings.value.haptic) hapticEvents.tryEmit(kind)
    }
 /** Historial: el tope se avisa una sola vez hasta que el cursor se mueva (vibración y rebote). */
    private fun historyFeedback(kind: io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind, up: Boolean) {
        if (!edgeGate.pass(kind)) return
        if (kind == io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.HistoryEdge) {
            edgeBounceUp = up
            edgeBounce++
        }
        buzz(kind)
    }
 /** mantener pulsado ~2,8 s limpia la pantalla (nunca en pantalla completa). */
    fun holdClear() {
        if (vtScreen != null) return
        clearScreen()
        buzz(io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.Execute)
    }
    private var acceptedApp: io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.Mark? = null
        private set
 /** Sube cada vez que el usuario lanza una orden: la lista baja al final. */
    var followTick by mutableIntStateOf(0)
        private set
 /** Tamaño de fuente durante el pellizco (null = el de ajustes). */
    var zoomFontSp by mutableStateOf<Float?>(null)
        private set

    val lines = mutableStateListOf<TermLine>()

 /** Petición de permiso a la espera de que la UI lance el diálogo (como mucho una). */
    var pendingPermission by mutableStateOf<PermissionRequest?>(null)
        private set
    private var currentIsRetry = false

 /** Ctrl+R activo (null = no). */
    var search by mutableStateOf<SearchState?>(null)
        private set
    private var searchDraft = ""

 /** Ajuste de líneas: true = se parten; false = scroll horizontal (arte ASCII). */
    private val uiPrefs = UiPrefs(app)
    var wrapLines by mutableStateOf(uiPrefs.wrapLines)
        private set

 /** velocidad de los gestos de historial (Ajustes); por defecto, normal. */
    var swipeSpeed by mutableStateOf(io.github.cyberdi3go.penguinshell.ui.components.SwipeSpeed.fromId(uiPrefs.swipeSpeed))
        private set

    fun cycleSwipeSpeed() {
        val next = swipeSpeed.next()
        swipeSpeed = next
        uiPrefs.swipeSpeed = next.id
    }

 /**
 * asistente de primer arranque. No null = se enseña, con el usuario de Linux
 * (ajuste del launcher saneado). La contraseña no pasa nunca por el ViewModel como String.
 */
    var linuxSetupUser by mutableStateOf<String?>(null)
        private set
    var linuxSetupMessage by mutableStateOf<String?>(null)
        private set
    var linuxSetupBusy by mutableStateOf(false)
        private set
 /** Tras un primer arranque correcto, no se vuelve a abrir el asistente en esta ejecución. */
    private var linuxSetupCompleted = false
 /** orden de Linux que esperaba al alta; se ejecuta sola al terminar. Nunca la contraseña. */
    private var pendingLinuxCommand: String? = null

 /** Abre el asistente si LÓGICA marca [LinuxProvider.needsFirstBootPassword]. */
    fun openLinuxSetup() {
        linuxSetupUser = io.github.cyberdi3go.penguinshell.ui.linux.LinuxUserName.sanitize(_settings.value.user)
        linuxSetupMessage = null
    }

 /** true si el asistente está (o acaba de quedar) a la vista: no se abre la sesión todavía. */
    private fun maybeOpenLinuxSetup(): Boolean {
        if (linuxSetupUser != null || linuxSetupBusy) return true
 // LÓGICA decide; si el alta falló hay que volver a pedir la contraseña.
        val needed = runCatching { AppDependencies.linuxProvider.needsFirstBootPassword }.getOrDefault(false)
        if (!needed) return false
        linuxSetupCompleted = false
        openLinuxSetup()
        return true
    }

    fun cancelLinuxSetup() {
        if (linuxSetupBusy) return
        pendingLinuxCommand = null
        linuxSetupUser = null
        linuxSetupMessage = null
    }

 /**
 * Valida y entrega el nombre de usuario y la contraseña. [password] y [confirm] se leen de
 * los `EditText` a CharArray, se ponen a cero y los campos se vacían pase lo que pase.
 * TODO(LÓGICA): usar [username] en el alta (LinuxUser / setFirstBootPassword). La UI ya lo
 * validó con UsernameRule; de momento solo se guarda en [linuxSetupUser]. La contraseña
 * sigue solo en memoria.
 */
    fun submitLinuxSetup(
        username: String,
        password: io.github.cyberdi3go.penguinshell.ui.linux.SecretSource,
        confirm: io.github.cyberdi3go.penguinshell.ui.linux.SecretSource,
    ) {
        if (linuxSetupBusy || linuxSetupUser == null) return
        if (!io.github.cyberdi3go.penguinshell.ui.linux.UsernameRule.isValid(username)) {
            linuxSetupMessage = io.github.cyberdi3go.penguinshell.ui.linux.UsernameRule.message(username)
                ?: "Invalid username."
            return
        }
        linuxSetupUser = username
 // sin recorte silencioso (read() corta en MAX_CHARS); demasiado larga = aviso.
        if (io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.tooLong(password) ||
            io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.tooLong(confirm)
        ) {
            password.clear()
            confirm.clear()
            linuxSetupMessage = io.github.cyberdi3go.penguinshell.ui.linux.PasswordSetupRules.message(
                io.github.cyberdi3go.penguinshell.ui.linux.PasswordSetupRules.Result.TOO_LONG,
            )
            return
        }
        val pw = io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.read(password)
        val again = io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.read(confirm)
        password.clear()
        confirm.clear()
        val result = io.github.cyberdi3go.penguinshell.ui.linux.PasswordSetupRules.validate(
            java.nio.CharBuffer.wrap(pw), java.nio.CharBuffer.wrap(again),
        )
        io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.wipe(again)
        if (result != io.github.cyberdi3go.penguinshell.ui.linux.PasswordSetupRules.Result.OK) {
            io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.wipe(pw)
            linuxSetupMessage = io.github.cyberdi3go.penguinshell.ui.linux.PasswordSetupRules.message(result)
            return
        }
        linuxSetupBusy = true
        linuxSetupMessage = "Creating user…"
 // nada de lo que pase tras el alta tumba el proceso; el error va al terminal.
        viewModelScope.launch(io.github.cyberdi3go.penguinshell.core.LinuxErrors.handler { appendError(it) }) {
            val ok = try {
                withContext(Dispatchers.Default) { runCatching { deliverFirstBootPassword(pw) }.getOrDefault(false) }
            } finally {
                io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.wipe(pw)
            }
            linuxSetupBusy = false
            if (ok) {
                linuxSetupCompleted = true
                linuxSetupUser = null
                linuxSetupMessage = null
                pendingLinuxCommand?.let { cmd ->
                    pendingLinuxCommand = null
                    io.github.cyberdi3go.penguinshell.core.LinuxErrors.guard({ appendError(it) }) { runInLinuxShell(cmd) }
                }
            } else {
                linuxSetupMessage = "Could not set the password. Try again."
            }
        }
    }

 /** Entrega la contraseña a LÓGICA y pone [pw] a cero siempre, al volver. */
    private fun deliverFirstBootPassword(pw: CharArray): Boolean {
        return try {
 // el alta usa el nombre elegido en el asistente (linuxSetupUser).
            val provider = AppDependencies.linuxProvider
            val name = linuxSetupUser
            val result = runCatching {
                if (name != null) provider.setFirstBootPassword(name, pw) else provider.setFirstBootPassword(pw)
            }
            val ok = result.getOrDefault(false)
            if (!ok) {
 // Visible en el terminal: clase + mensaje, nunca la contraseña.
                val why = result.exceptionOrNull()?.let { io.github.cyberdi3go.penguinshell.core.LinuxErrors.describe(it) }
                    ?: runCatching { provider.lastSetupError }.getOrNull()
                if (why != null) viewModelScope.launch(Dispatchers.Main) { appendError("linux: user setup failed: $why") }
            }
            ok
        } finally {
            io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.wipe(pw)
        }
    }

 /** Intro en el campo de contraseña de la sesión (modo oculto). */
    fun submitSecret(src: io.github.cyberdi3go.penguinshell.ui.linux.SecretSource) {
        val session = linux
        if (session == null) {
            src.clear()
            return
        }
        if (io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.tooLong(src)) {
            appendError("Password is too long (max ${io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.MAX_CHARS}). Nothing was sent.")
        } else if (io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.hasControl(src)) {
            appendError("Password has a line break or control character. Nothing was sent.")
        }
        io.github.cyberdi3go.penguinshell.ui.linux.SecretInput.submit(src) { chars -> session.sendSecret(chars) }
        setInput("")
        prediction = null
        refreshLinuxPassword()
        followTick++
    }
 /** Confirmación pendiente del motor (p. ej. importar configuración): Intro en la línea vacía confirma. */
    var pendingConfirm by mutableStateOf<String?>(null)
        private set
 /** Aviso breve y tenue en la salida (p. ej. «línea copiada»). */
    var toast by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null
 /** Línea desde la que se abrió la paleta (para «Copiar esta línea»). */
    var paletteLine by mutableStateOf<TermLine?>(null)
        private set
 /** Ancho visible máximo (en caracteres) de las líneas en pantalla, para el scroll horizontal. */
    var maxLineChars by mutableIntStateOf(0)
        private set

 /** Mensaje del último export/import (null = nada que mostrar). */
    var backupMessage by mutableStateOf<String?>(null)
        private set
    var backupBusy by mutableStateOf(false)
        private set

    private val statusHolder = MutableStateFlow<StatusProvider?>(null)
 /** Estado de la cabecera; solo la cabecera lo recoge (no recompone la terminal). */
    val headerStatus: StateFlow<HeaderStatus> = statusHolder
        .flatMapLatest { p ->
            if (p == null) flowOf(HeaderStatus())
            else flow {
                try {
                    emitAll(p.status)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    emit(HeaderStatus())
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HeaderStatus())
    private var backupService: BackupService? = null

    private var nextId = 0L
    private val historyCursor = io.github.cyberdi3go.penguinshell.ui.terminal.HistoryCursor()
 /** un solo historial compartido entre el launcher y la sesión Linux (sin contraseñas). */
    private val sharedHistory = io.github.cyberdi3go.penguinshell.ui.linux.DefaultSessionPredictor()
    private val launcherRegistry by lazy { io.github.cyberdi3go.penguinshell.core.CommandsBootstrap.buildRegistry() }
    private var lastLinuxCwd: String? = null

 // ---- sesión guardada (scrollback acotado + cwd) por si Android mata la app.
 // Solo en noBackupFilesDir, sin órdenes con espacio inicial (ni su salida), atómica y sin seguir enlaces.
 // `history clear` la borra (HistoryClear). La UI llama a [onBackground] al pasar a segundo plano.
    private val snapshotStore by lazy {
        io.github.cyberdi3go.penguinshell.core.SessionSnapshotStore(
            java.io.File(getApplication<Application>().noBackupFilesDir, io.github.cyberdi3go.penguinshell.core.SessionSnapshotStore.FILE_NAME),
        )
    }
 /** Las líneas con id <= este valor ya no se guardan (tras `history clear` la pantalla sigue, pero no se persiste). */
    @Volatile private var snapshotFloorId = -1L
    private var snapshotRestored = false

    private fun snapshotLines(): List<io.github.cyberdi3go.penguinshell.core.SessionSnapshot.Line> =
        lines.toList().filter { it.id > snapshotFloorId }.map {
            io.github.cyberdi3go.penguinshell.core.SessionSnapshot.Line(it.kind.name, it.prefix, it.text)
        }

 /** Guarda (o borra, si no hay nada que guardar) la sesión. Hilo principal para leer, E/S fuera. */
    fun saveSessionSnapshot() {
        val snapshot = snapshotLines()
        val cwd = linux?.cwd ?: lastLinuxCwd
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                if (snapshot.isEmpty() && cwd == null) snapshotStore.clear()
                else snapshotStore.save(io.github.cyberdi3go.penguinshell.core.SessionSnapshot.Data(cwd, snapshot))
            }
        }
    }

 /** Contrato con UI: llamar desde el observador de ciclo de vida (ON_STOP/ON_PAUSE). */
    fun onBackground() = saveSessionSnapshot()

 /** Restaura el scrollback y el cwd si la pantalla está vacía (arranque tras morir el proceso). */
    private suspend fun restoreSessionSnapshotIfEmpty() {
        if (snapshotRestored || lines.isNotEmpty()) return
        snapshotRestored = true
        val data = withContext(Dispatchers.IO) { runCatching { snapshotStore.load() }.getOrNull() } ?: return
        if (lines.isNotEmpty()) return
        data.cwd?.let { if (lastLinuxCwd == null) lastLinuxCwd = it }
        if (data.lines.isEmpty()) return
        data.lines.forEach { l ->
            val kind = runCatching { LineKind.valueOf(l.kind) }.getOrNull() ?: return@forEach
            append(TermLine(nextId++, l.text, kind, l.prefix))
        }
        snapshotFloorId = -1L
    }

 /** Destino de la línea actual según [LineRouter] (para teñirla antes de pulsar Intro). */
    var routeTarget by mutableStateOf(io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER)
        private set

    private fun isLauncherCommand(name: String): Boolean = launcherRegistry.find(name) != null
    private fun hasGuestCommand(name: String): Boolean =
        runCatching { AppDependencies.linuxProvider.hasGuestCommand(name) }.getOrDefault(false)

 /** lo escrito es el nombre exacto de una sola app (sin distinguir mayúsculas). */
    private fun isExactApp(name: String): Boolean =
        runCatching { engine?.appFor(name) }.getOrNull()?.let { io.github.cyberdi3go.penguinshell.core.AppMatcher.isExactLabel(name, it) } == true

 /** la palabra solo es orden por estar en el PATH de la distro (no del launcher ni típica de Linux). */
    private fun isGuestOnlyCommand(word: String): Boolean =
        !isLauncherCommand(word) && word !in io.github.cyberdi3go.penguinshell.core.LineRouter.LINUX_COMMON &&
            word !in io.github.cyberdi3go.penguinshell.core.AppGhost.BASH_BUILTINS &&
            (hasGuestCommand(word) || hasGuestCommand(word.lowercase()))

 /** la palabra es una orden real fuera del motor: del launcher (UI), del PATH de Linux o típica de Linux. */
    private fun isExternalCommand(word: String): Boolean =
        isLauncherCommand(word) || io.github.cyberdi3go.penguinshell.core.LineRouter.isLinuxName(word, ::hasGuestCommand)

 /**
 * app predicha en gris en la línea. Solo con la línea en manos del launcher (sin Linux,
 * o bash libre/arrancando, nunca con contraseña, pantalla completa ni confirmación pendiente).
 */
    private fun appGhost(text: String): io.github.cyberdi3go.penguinshell.core.AppGhost.Ghost? {
        if (text.isBlank() || pendingConfirm != null || search != null) return null
        if (linux != null && !localLine()) return null
        if (linuxShellState().root) return null
        val eng = engine ?: return null
        return runCatching { eng.predictApp(text, ::isExternalCommand, ::isGuestOnlyCommand) }.getOrNull()
    }

    private fun computeRouteTarget(text: String): io.github.cyberdi3go.penguinshell.core.LineRouter.Target {
        if (linux != null) {
            return if (io.github.cyberdi3go.penguinshell.ui.terminal.InputRoute.isLauncherControlInSession(text)) {
                io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER
            } else {
                io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LINUX
            }
        }
        if (text.isBlank()) return io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LAUNCHER
        return io.github.cyberdi3go.penguinshell.ui.terminal.InputRoute.route(text, ::isLauncherCommand, ::hasGuestCommand).target
    }
    private var consecutiveFailures = 0
    private val execMutex = Mutex()
    private var currentJob: Job? = null
    private var engineJobs = mutableListOf<Job>()

    init {
 // `history clear` borra también el predictor, la sesión guardada y el cwd guardado.
        io.github.cyberdi3go.penguinshell.core.HistoryClear.set("predictor") { sharedHistory.clear() }
        io.github.cyberdi3go.penguinshell.core.HistoryClear.set("session") {
            snapshotFloorId = nextId - 1
            lastLinuxCwd = null
            snapshotStore.clear()
            if (!snapshotStore.lastWriteOk) error("session snapshot not deleted")
        }
        io.github.cyberdi3go.penguinshell.core.HistoryClear.set("cwd") {
            AppDependencies.linuxProvider.clearSavedCwd()
        }
 // Guardado con debounce cuando la pantalla deja de cambiar (por si el proceso muere sin pasar por onBackground).
        viewModelScope.launch {
            snapshotFlow { lines.lastOrNull()?.id }
                .distinctUntilChanged()
                .debounce(4_000)
                .collect { if (snapshotRestored || lines.isNotEmpty()) saveSessionSnapshot() }
        }
 // el flavor full engancha Linux al arrancar (idempotente), sin esperar a `linux`.
        viewModelScope.launch(Dispatchers.Default) {
            io.github.cyberdi3go.penguinshell.core.CommandExtensions.attach(getApplication())
 // avisos de arranque y parada de Linux bajo demanda.
            val events = runCatching { AppDependencies.linuxProvider.events }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main) {
                events.collect { ev -> onLinuxEvent(ev) }
            }
        }
 // TAB (bash libre: consulta oculta; parado: Kotlin, sin arrancar nada).
        AppDependencies.completionSource = io.github.cyberdi3go.penguinshell.ui.terminal.BashTabSource(
            base = io.github.cyberdi3go.penguinshell.core.LauncherCompletionSource(
                engine = { engine },
                isLauncherCommand = ::isLauncherCommand,
                launcherNames = { launcherRegistry.names() },
                provider = { AppDependencies.linuxProvider },
                startLinux = { if (linux == null) runInLinuxShell("") },
            ),
            provider = { AppDependencies.linuxProvider },
            isLauncherCommand = ::isLauncherCommand,
            firstWordExtras = { launcherRegistry.names().toList() + (runCatching { engine?.appLabels() }.getOrNull() ?: emptyList()) },
        )
        viewModelScope.launch {
            statusHolder.value = withContext(Dispatchers.Default) {
                runCatching { AppDependencies.createStatusProvider(getApplication()) }.getOrNull()
                    ?: runCatching { FakeStatusProvider(getApplication()) }.getOrNull()
            }
        }
        viewModelScope.launch {
            snapshotFlow { input.text }
                .distinctUntilChanged()
                .debounce(60)
                .mapLatest { text ->
 // en la sesión Linux, predicción de la sesión (LÓGICA + historial), sin la del launcher.
                    val session = linux
 // la app predicha en gris va primero (es la que abre Intro).
                    val ghost = withContext(Dispatchers.Default) { appGhost(text) }
                    val ghostLine = ghost?.takeIf { it.suffix.isNotEmpty() }?.let { text + it.suffix }
                    val appTarget = io.github.cyberdi3go.penguinshell.core.LineRouter.Target.APP
                    if (session != null) {
                        withContext(Dispatchers.Default) {
                            val target = if (ghost != null) appTarget else computeRouteTarget(text)
                            val pred = ghostLine ?: runCatching { session.predict(text) }.getOrNull()?.let { text + it }
                            listOf(text, emptyList<String>(), pred, target, ghost)
                        }
                    } else withContext(Dispatchers.Default) {
                        listOf(text, safeSuggest(text), ghostLine ?: safePredict(text), if (ghost != null) appTarget else computeRouteTarget(text), ghost)
                    }
                }
                .collect { res ->
                    val text = res[0] as String
                    @Suppress("UNCHECKED_CAST")
                    suggestions = Suggestions(res[1] as List<String>)
                    prediction = res[2] as String?
                    predictionFor = text
                    routeTarget = res[3] as io.github.cyberdi3go.penguinshell.core.LineRouter.Target
                    @Suppress("UNCHECKED_CAST")
 // holds va contra el input.text actual, no contra el snapshot del debounce (puede llegar tarde).
                    if (io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.holds(acceptedApp, input.text)) {
 // El recálculo puede devolver null (LINUX_COMMON, builtin, caracteres vetados): se conserva la marca.
                        predictedGhost = acceptedApp!!.ghost
                        predictedGhostFor = input.text
                    } else {
                        acceptedApp = null
                        if (text == input.text) {
                            predictedGhost = res[4] as io.github.cyberdi3go.penguinshell.core.AppGhost.Ghost?
                            predictedGhostFor = text
                        }
                    }
                }
        }
        if (guard.previousStartCrashed()) {
            engineStatus = EngineStatus.Failed("Previous terminal startup did not complete cleanly.")
 // Aun en modo seguro cargamos los ajustes (son ligeros) para tema y prompt.
            viewModelScope.launch { loadSettingsOnly() }
        } else {
            startEngine()
        }
    }

 // ---------------------------------------------------------------- arranque

    private suspend fun loadSettingsOnly() {
        val store = withContext(Dispatchers.Default) {
            runCatching { AppDependencies.createSettingsStore(getApplication()) }.getOrNull()
        } ?: return
        attachSettings(store)
    }

    private fun attachSettings(store: SettingsStore) {
        settingsHolder.value = store
        engineJobs += viewModelScope.launch {
            try {
                store.settings.collect {
                    _settings.value = it
                    if (wrapLines != it.wrap) setWrap(it.wrap)
 // 1.2.9: límite de scrollback configurable (`set scrollback N`).
                    if (maxLines != it.scrollback) { maxLines = it.scrollback; mutateLines { trim() } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
 // Un store roto no debe tumbar la UI: seguimos con los últimos ajustes.
            }
        }
    }

 /** Arranca (o reinicia) el motor fuera del hilo principal. */
    fun startEngine() {
        engineJobs.forEach { it.cancel() }
        engineJobs.clear()
        currentJob?.cancel()
        engine = null
        consecutiveFailures = 0
        engineStatus = EngineStatus.Starting
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    guard.markStarting()
                    val app = getApplication<Application>()
                    val store = AppDependencies.createSettingsStore(app)
                    val eng = AppDependencies.createEngine(app, store, emergencyExit)
                    guard.markStarted()
                    store to eng
                }
            }
            result.onSuccess { (store, eng) ->
                attachSettings(store)
                engine = eng
                engineJobs += viewModelScope.launch {
                    try {
                        eng.prompt.collect { prompt = it }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
 // Si el prompt falla, mantenemos el último conocido.
                    }
                }
 // 1.2.0: el motor recibe el ancho real (columnas) al medir y al girar.
                engineJobs += viewModelScope.launch {
                    io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.columns.collect { cols ->
                        runCatching { eng.setColumns(cols) }
                    }
                }
 // la rejilla real también para el PRÓXIMO proot (nace con ella, no 80×24).
                engineJobs += viewModelScope.launch {
                    kotlinx.coroutines.flow.combine(
                        io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.columns,
                        io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.rows,
                    ) { c, r -> c to r }
 // ~100 ms de debounce para no mandar un TIOCSWINSZ por frame al girar o al abrir el teclado.
                        .let { @OptIn(kotlinx.coroutines.FlowPreview::class) it.debounce(io.github.cyberdi3go.penguinshell.ui.terminal.TerminalGrid.RESIZE_DEBOUNCE_MS) }
                        .collect { (c, r) ->
                        if (c > 0 && r > 0) runCatching { AppDependencies.linuxProvider.setTerminalSize(c, r) }
                    }
                }
                engineStatus = EngineStatus.Ready
                withContext(Dispatchers.Default) {
                    launcherRegistry
                    runCatching { AppDependencies.linuxProvider.hasGuestCommand("sh") }
                    safeHistoryFromEngine().forEach { sharedHistory.record(it) }
                }
                maybeOpenLinuxSetup()
                refreshNet()
 // tras morir el proceso, vuelve el scrollback guardado (acotado y sin secretos).
                restoreSessionSnapshotIfEmpty()
 // Arranque mínimo: pantalla vacía. El motor da, una sola vez, la leyenda del
 // primer arranque y el aviso de configuración rota (startupMessages).
                val startup = runCatching { eng.startupMessages() }.getOrDefault(emptyList())
                startup.forEach { ev ->
                    if (ev is EngineEvent.Output) appendText(ev.text, if (ev.isError) LineKind.Error else LineKind.System)
                    else handle(ev)
                }
            }.onFailure { t ->
                guard.markStarted()
                engineStatus = EngineStatus.Failed("Could not start engine (${t.javaClass.simpleName}).")
            }
        }
    }

 // ---------------------------------------------------------------- ajustes

    fun updateSettings(transform: (TerminalSettings) -> TerminalSettings) {
        try {
            settingsHolder.value.update(transform)
        } catch (_: Throwable) {
            _settings.value = transform(_settings.value)
        }
    }

    fun setPromptColor(color: String) {
        updateSettings { it.copy(promptColor = color) }
    }

    fun setHideNavBar(hide: Boolean) {
        updateSettings { it.copy(hideNavBar = hide) }
    }

 /** indicador «ctrl» del Ctrl fijo (`set ctrl-hint on|off`; antes `extra-keys`). */
    fun setExtraKeys(on: Boolean) {
        if (!on) ctrlArmed = false
        updateSettings { it.copy(extraKeys = on) }
    }

    fun setIdentity(user: String, host: String) {
        val u = user.trim()
        val h = host.trim()
        if (!io.github.cyberdi3go.penguinshell.core.NameRules.isValid(u) ||
            !io.github.cyberdi3go.penguinshell.core.NameRules.isValid(h)
        ) return
        updateSettings { it.copy(user = u, host = h) }
    }

 /** Al volver a primer plano: recargar la lista de apps (sin permisos ni receivers nuevos). */
    fun onResume() {
        runCatching { engine?.invalidateApps() }
    }

 /** primer/segundo plano para el reposo de pestañas (ON_START / ON_STOP). */
    fun onForeground(on: Boolean) {
        tabs.onForeground(on)
    }

    fun onZoom(sizeSp: Float) {
        zoomFontSp = sizeSp.coerceIn(MIN_FONT_SP, MAX_FONT_SP)
    }

    fun onZoomEnd() {
        val size = zoomFontSp ?: return
        updateSettings { it.copy(fontSizeSp = size) }
        zoomFontSp = null
    }

 // ---------------------------------------------------------------- entrada

    fun onInputChange(value: TextFieldValue) {
 // 1.3.0: Ctrl fijo de la fila extra + la siguiente letra del teclado = Ctrl+letra.
        val session = linux
        val raw = session != null && !localLine()
        if (ctrlArmed) {
            val old = currentEditLine()
            val c = ExtraKeys.typedChar(old, value.text)
                ?: value.text.singleOrNull()?.takeIf { raw }
            if (c != null) {
                ctrlArmed = false
                ctrlKey(c)
                if (raw) input = TextFieldValue("")
                return
            }
        }
 // con un programa en primer plano (nano, vim, less…) cada carácter va crudo al pty,
 // también si aún no ha llegado el 1049 (vtScreen null).
        if (raw) {
            if (value.text.isNotEmpty()) session!!.send(value.text)
            input = TextFieldValue("")
            return
        }
        if (linux != null && value.text != input.text) runCatching { AppDependencies.linuxProvider.noteTyping() }
        if (!io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.holds(acceptedApp, value.text)) {
            acceptedApp = null
        }
        input = value
    }

 /**
 * bytes crudos del teclado durante la pantalla completa (nano, vim…): letras, Retroceso (DEL),
 * Intro (`\r`), Ctrl+letra y flechas llegan tal cual al pty; el launcher no toca la línea.
 * Con Ctrl fijo armado, una letra pasa a su carácter de control (^X = 0x18, ^O = 0x0F, ^C = 0x03).
 */
    fun onRawInput(s: String) {
        val session = linux ?: return
        if (s.isEmpty()) return
        val out = io.github.cyberdi3go.penguinshell.ui.linux.RawKeys.resolve(s, ctrlArmed)
        ctrlArmed = false
        if (input.text.isNotEmpty()) setInput("")
        if (out == "\u0003") interruptSession(session) else session.send(out)
    }

 // ---------------------------------------------------------------- 1.3.0: teclas extra

 /** Ctrl fijo (pulsación larga en la línea): la siguiente letra se combina con Ctrl. */
    var ctrlArmed by mutableStateOf(false)
        private set

 // ---------------------------------------------------------------- pestañas

 /** Pestañas extra (terminales Debian propias). La 1 es esta terminal y no cambia. */
    val tabs = io.github.cyberdi3go.penguinshell.ui.tabs.TabsController(viewModelScope, { AppDependencies.linuxProvider }, ::buzz)

 /** Solo la versión full (con Linux) enseña «+» en la fila de teclas. */
    fun tabsEnabled(): Boolean = AppDependencies.linuxProvider !== io.github.cyberdi3go.penguinshell.api.NoLinuxProvider

 /** «+» de la fila: abre otra pestaña; si no se puede, lo explica en la pestaña 1. */
    fun newTabFromBar() {
        val reason = tabs.newTab() ?: return
        if (tabs.index != 0) tabs.select(0)
        appendError(reason)
        followTick++
    }

    private fun tabCommand(line: String): Boolean {
        val words = line.trim().split(Regex("\\s+"))
        if (words.firstOrNull() != "tab" || !tabsEnabled()) return false
        recordSubmitted(line)
        val (msg, err) = tabs.command(words.drop(1))
        if (msg != null) appendText(msg, if (err) LineKind.Error else LineKind.Output)
        return true
    }

    private fun currentEditLine(): EditLine {
        val t = input.text
        return EditLine(t, input.selection.end.coerceIn(0, t.length))
    }

 /** pulsación larga en la línea (o acción de TalkBack): arma o desarma Ctrl fijo. */
    fun toggleCtrl() {
        if (search != null) return
        ctrlArmed = !ctrlArmed
    }

 /**
 * arrastre horizontal sobre la línea. Mueve el cursor local [delta] caracteres;
 * en la sesión Linux con la línea local vacía manda flechas ← / → al pty.
 */
    fun moveCursor(delta: Int) {
        if (delta == 0 || search != null) return
        if (linux != null && !localLine() && input.text.isEmpty()) {
            val seq = if (delta < 0) SessionKeys.LEFT else SessionKeys.RIGHT
            repeat(kotlin.math.abs(delta).coerceAtMost(MAX_CURSOR_BURST)) { sendToSession(seq) }
            return
        }
        val line = currentEditLine()
        input = TextFieldValue(line.text, TextRange((line.cursor + delta).coerceIn(0, line.text.length)))
    }

 /** Ctrl+letra (Ctrl fijo o teclado físico). Devuelve false si la letra no hace nada. */
    fun ctrlKey(c: Char): Boolean {
        val session = linux
        if (session != null && io.github.cyberdi3go.penguinshell.ui.linux.LocalLine.ctrlGoesToPty(c, localLine(), input.text.isEmpty())) {
            val seq = SessionKeys.ctrl(c) ?: return false
            if (seq == "\u0003") interruptSession(session) else sendToSession(seq)
            return true
        }
        val action = ExtraKeys.ctrlCombo(c, currentEditLine()) ?: return false
        applyKeyAction(action)
        return true
    }

 /**
 * Tecla de la fila extra. Devuelve false solo para ESC sin nada que cancelar
 * (la UI entonces cierra el teclado).
 */
    fun onExtraKey(key: ExtraKey): Boolean {
        if (linux != null && !localLine()) return onSessionKey(key)
        if (search != null) {
            when (key) {
                ExtraKey.ESC -> cancelSearch()
                ExtraKey.CTRL -> searchOlder()
                else -> acceptSearchMatch()
            }
            return true
        }
        if (ctrlArmed && key != ExtraKey.CTRL) {
            ctrlArmed = false
            if (key == ExtraKey.ESC) return true
        }
        val action = ExtraKeys.press(key, currentEditLine())
        if (action == KeyAction.Escape) return false
        applyKeyAction(action)
        return true
    }

    private fun applyKeyAction(a: KeyAction) {
        when (a) {
            is KeyAction.Edit -> {
                if (!io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.holds(acceptedApp, a.line.text)) {
                    acceptedApp = null
                }
                input = TextFieldValue(a.line.text, TextRange(a.line.cursor))
            }
            KeyAction.HistoryPrev -> historyPrev()
            KeyAction.HistoryNext -> historyNext()
            KeyAction.Complete -> acceptSuggestion()
            KeyAction.Interrupt -> interrupt()
            KeyAction.ClearScreen -> clearScreen()
            KeyAction.Search -> startSearch()
            KeyAction.ToggleCtrl -> ctrlArmed = !ctrlArmed
            KeyAction.Escape, KeyAction.None -> Unit
        }
    }

 /** Ctrl+C como en bash: corta lo que corre y deja la línea vacía (se ve `^C`). */
    fun interrupt() {
 // Arrancando con órdenes en cola, Ctrl+C va al controlador (vacía la cola; a bash no llega nada).
        if (!localLine() || linuxShellState().queued > 0) linux?.let { interruptSession(it); return }
        if (running) {
            cancelRunning()
        } else if (input.text.isNotEmpty()) {
            append(TermLine(nextId++, input.text + "^C", LineKind.Command, promptString()))
            followTick++
        }
        setInput("")
        historyCursor.reset()
    }

    private fun setInput(text: String) {
 // cualquier reescritura que no sea el relleno Tab/deslizar tira la marca,
 // también si el texto coincide (el historial o un setInput externo que dejen «nano»).
        acceptedApp = io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.retain(acceptedApp, text, fromAcceptFill = false)
        input = TextFieldValue(text, TextRange(text.length))
    }

    fun historyPrev() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.UP); return }
        val h = safeHistory()
        historyFeedback(io.github.cyberdi3go.penguinshell.core.HapticPolicy.historyKind(true, historyCursor.index, h.size), up = true)
        historyCursor.prev(h, input.text)?.let { setInput(it) }
    }

    fun historyNext() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.DOWN); return }
        if (historyCursor.index == -1) { historyFeedback(io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.HistoryEdge, up = false); return }
        historyFeedback(io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.HistoryStep, up = false)
        historyCursor.next(safeHistory())?.let { setInput(it) }
    }

    fun repeatLast() {
        if (linux != null && !localLine()) return
        safeHistory().lastOrNull()?.let { submit(it) }
    }

 /** TAB: aplica la única sugerencia, el prefijo común más largo o la primera. */
    fun applyTab() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.TAB); return }
        val list = suggestions.items.ifEmpty { safeComplete(input.text) }
        if (list.isEmpty()) return
        if (list.size == 1) {
            applySuggestion(list[0])
            return
        }
        val common = list.reduce { a, b -> a.commonPrefixWith(b) }
        val trimmed = input.text.trimStart()
        val token = currentToken(input.text)
        val wholeLine = trimmed.contains(' ') && list.all { it.startsWith(trimmed) }
        val reference = if (wholeLine) trimmed else token
        if (common.startsWith(reference) && common.length > reference.length) {
            applySuggestion(common, addSpace = false)
        } else {
            applySuggestion(list[0])
        }
    }

 /**
 * Aplica una sugerencia. Si lo escrito tiene varias palabras y la sugerencia empieza
 * por todo ello, se toma como línea completa; si no, sustituye a la última palabra.
 */
    fun applySuggestion(s: String, addSpace: Boolean = true) {
        val text = input.text
        val trimmed = text.trimStart()
 // 1.2.14: línea completa también si solo cambia mayúsculas («open goo» → «open Google Maps»).
        val base = if (trimmed.contains(' ') && s.startsWith(trimmed, ignoreCase = true)) {
            s
        } else {
            text.substring(0, text.length - currentToken(text).length) + s
        }
        val completed = if (addSpace && !base.endsWith(' ')) "$base " else base
        setInput(completed)
        noteCompletion(text, completed)
    }

    private fun currentToken(text: String): String {
        val i = text.lastIndexOf(' ')
        return if (i < 0) text else text.substring(i + 1)
    }

    fun cancelRunning() {
        currentJob?.cancel()
    }

 /** punto único del clear (Mutex + 300 ms). Nunca manda nada a bash. */
    private val clearGate = io.github.cyberdi3go.penguinshell.core.ClearGate()

    private val clearFader = io.github.cyberdi3go.penguinshell.core.ClearFader(
        doClear = { lines.clear(); maxLineChars = 0 },
        onFading = { clearFading = it },
    )
    private var clearJob: kotlinx.coroutines.Job? = null

    fun clearScreen() {
        clearGate.request {
            val animate = io.github.cyberdi3go.penguinshell.core.ClearFx.shouldAnimate(
                anim = _settings.value.anim,
                systemAnim = runCatching { Motion.systemAnimationsEnabled(getApplication()) }.getOrDefault(false),
                altScreen = vtScreen != null,
                hasLines = lines.isNotEmpty(),
            )
            if (clearFader.request(animate)) {
                clearJob?.cancel()
                clearJob = viewModelScope.launch {
                    kotlinx.coroutines.delay(io.github.cyberdi3go.penguinshell.core.ClearFx.MS.toLong())
                    clearFader.complete()
                }
            }
        }
    }

 /** una línea o salida nueva completa al instante un clear en curso (nada se retrasa ni se pierde). */
    private fun flushPendingClear() {
        if (!clearFader.pending) return
        clearJob?.cancel()
        clearFader.flush()
    }

 /**
 * toda mutación de [lines] que no sea el propio clear ([clearFader]) adelanta el fade
 * primero, para que un aviso, la salida de Linux o un `clear` de bash no se pierdan al terminar la animación.
 */
    private inline fun mutateLines(block: () -> Unit) {
        flushPendingClear()
        block()
    }

 /** lista del doble TAB en el scrollback (texto ya saneado por la UI). */
    fun appendCompletionList(rows: List<String>) {
        if (rows.isEmpty()) return
        rows.forEach { append(TermLine(nextId++, it, LineKind.Output)) }
        followTick++
    }

 /** `\t` real al PTY (orden de Linux en marcha o shell sin marca válida). */
    fun sendTabToPty() {
        val c = linux ?: return
        if (c.passwordMode) return
        val pending = input.text
        if (pending.isNotEmpty()) setInput("")
        c.send(pending + "\t")
    }

    private fun linuxShellState(): io.github.cyberdi3go.penguinshell.api.LinuxShellState =
        runCatching { AppDependencies.linuxProvider.shellState.value }.getOrDefault(io.github.cyberdi3go.penguinshell.api.LinuxShellState())

    private fun linuxFree(): Boolean = linuxShellState().phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE

 /** bash libre o arrancando: la línea es solo local, nada suelto llega a readline. */
    private fun localLine(): Boolean = io.github.cyberdi3go.penguinshell.ui.linux.LocalLine.owns(
        linux != null, linuxShellState().phase, vtScreen != null, linux?.passwordMode == true,
    )

 /** la línea espera una orden (prompt libre), para el toque derecho. */
    fun awaitingCommandPrompt(): Boolean =
        pendingConfirm == null && search == null && (linux == null || localLine())

 // ---------------------------------------------------------------- ejecución

    fun promptString(p: PromptInfo = prompt): String {
        if (_settings.value.promptStyle == "corto") return "${p.cwd} › "
 // `usuario@equipo $ ` apagado; `usuario@equipo:~ $ ` / `root@equipo:~# ` encendido.
        val st = linuxShellState()
        val on = linuxActive && st.phase in setOf(io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE,
            io.github.cyberdi3go.penguinshell.api.LinuxPhase.BUSY, io.github.cyberdi3go.penguinshell.api.LinuxPhase.STOPPING)
 // el mismo `usuario@equipo:cwd $ ` parado (cwd guardado) y arrancado.
        return io.github.cyberdi3go.penguinshell.core.PromptFormat.render(st.user ?: p.user, p.host, st.cwd ?: "~", on && st.root)
    }

 /** Intro en la línea de órdenes (teclado, IME o fila extra): a la sesión Linux si hay una abierta. */
    fun onEnter() {
        val session = linux
        if (session != null && vtScreen != null) {
 // pantalla completa: Intro crudo (CR), sin historial ni predicción.
            val pending = input.text
            if (pending.isNotEmpty()) setInput("")
            session.send(pending + "\r")
            return
        }
        if (session != null) {
            val pending = input.text
 // con bash libre (marca válida) la línea pasa por el reparto.
 // arrancando, también por el reparto: las de Linux van a la cola del controlador.
            if (!session.passwordMode && (linuxFree() || linuxShellState().phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.STARTING)) {
                submit(pending)
                return
            }
            if (!session.passwordMode && io.github.cyberdi3go.penguinshell.ui.terminal.InputRoute.isLauncherControlInSession(pending)) {
                submit(pending)
                return
            }
            if (!session.passwordMode) {
                val reason = io.github.cyberdi3go.penguinshell.ui.linux.CommandGuard.reason(pending, hiddenOrRaw = false, history = safeHistory())
                if (reason != null) {
                    requestDangerConfirmation(pending, reason) { enterLinuxLine(pending) }
                    return
                }
            }
            enterLinuxLine(pending)
            return
        }
        submit()
    }

 /** Intro hacia el pty (sesión Linux, no pantalla completa). */
    private fun enterLinuxLine(pending: String) {
        val session = linux ?: return
        if (pending.isNotEmpty()) setInput("")
        prediction = null
        session.enter(pending)
        refreshLinuxPassword()
        followTick++
    }

 /**
 * historial de `submit`. Con bash LIBRE (marca válida: eco efectivo
 * encendido aunque readline apague termios) sí se guarda. Tras `sudo`/`passwordMode` o eco
 * apagado, no. Sin sesión Linux, o arrancando, las órdenes del usuario sí (no son secretos).
 */
    private fun recordSubmitted(line: String) {
        val session = linux
        if (session != null && session.passwordMode) return
        val phase = linuxShellState().phase
        if (session != null && phase != io.github.cyberdi3go.penguinshell.api.LinuxPhase.STARTING &&
            phase != io.github.cyberdi3go.penguinshell.api.LinuxPhase.STOPPED) {
            val echo = runCatching { AppDependencies.linuxProvider.echoEnabled() }.getOrNull()
            if (phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE) {
                sharedHistory.record(line)
                return
            }
            if (!io.github.cyberdi3go.penguinshell.core.HistoryRules.echoAllowsRecording(echo)) return
        }
        sharedHistory.record(line)
    }

    private fun openPredictedApp(ghost: io.github.cyberdi3go.penguinshell.core.AppGhost.Ghost, line: String) {
        buzz(io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.Execute)
        append(TermLine(nextId++, line, LineKind.Command, promptString()))
        setInput("")
        historyCursor.reset()
        prediction = null
        predictedGhost = null
        predictedGhostFor = ""
        acceptedApp = null
        followTick++
        recordSubmitted(line)
        val err = runCatching { engine?.launchApp(ghost.app.packageName) }.getOrElse { "Could not open app." }
        if (err != null) appendError(err)
    }

    fun submit(raw: String = input.text, skipDanger: Boolean = false, skipGhost: Boolean = false) {
        val line = raw.trimEnd()
        if (!skipDanger && pendingConfirm == null && line.isNotBlank()) {
            val reason = io.github.cyberdi3go.penguinshell.ui.linux.CommandGuard.reason(line, hiddenOrRaw = false, history = safeHistory())
            if (reason != null) {
                requestDangerConfirmation(line, reason) { submit(line, skipDanger = true) }
                return
            }
        }
 // lo escrito no es una orden real y hay app predicha (la gris): Intro la abre.
 // no recalcular el ghost ni pedir apps en el hilo principal.
        if (!skipGhost && pendingConfirm == null && raw == input.text) {
            when (val action = EnterAppGhost.decide(raw, predictedGhostFor, predictedGhost, EnterAppGhost.mayBeApp(raw, ::isExternalCommand), accepted = acceptedApp.takeIf { io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.holds(it, input.text) })) {
                is EnterAppGhost.Action.UseCached -> {
                    openPredictedApp(action.ghost, line)
                    return
                }
                EnterAppGhost.Action.ResolveOffMain -> {
                    viewModelScope.launch(Dispatchers.Default) {
                        val ghost = appGhost(raw)
                        withContext(Dispatchers.Main) {
                            if (input.text != raw) return@withContext
                            if (ghost != null) openPredictedApp(ghost, line)
                            else submit(raw, skipDanger, skipGhost = true)
                        }
                    }
                    return
                }
                EnterAppGhost.Action.Skip -> Unit
            }
        }
 // con Linux arrancando, la línea de una orden de Linux se pinta al salir de la cola.
        val echoAt = lines.size
        val echoId = nextId
        append(TermLine(nextId++, line, LineKind.Command, promptString()))
        setInput("")
        historyCursor.reset()
        followTick++
        edgeGate.reset()
        if (line.isNotBlank()) buzz(io.github.cyberdi3go.penguinshell.core.HapticPolicy.Kind.Execute)
        if (line.isBlank() && pendingConfirm == null) return
        if (pendingConfirm == null && tabCommand(line)) return
        if (pendingConfirm == null) {
 // reparto determinista (core.LineRouter.decide).
            if (AppDependencies.linuxProvider === io.github.cyberdi3go.penguinshell.api.NoLinuxProvider) {
                io.github.cyberdi3go.penguinshell.core.CommandExtensions.attach(getApplication())
            }
            val provider = AppDependencies.linuxProvider
            val st = linuxShellState()
            val route = io.github.cyberdi3go.penguinshell.core.LineRouter.decide(line, io.github.cyberdi3go.penguinshell.core.LineRouter.Context(
                ::isLauncherCommand, ::hasGuestCommand, { name -> runCatching { engine?.appFor(name) }.getOrNull() != null },
                io.github.cyberdi3go.penguinshell.core.LinuxLauncherHooks.linuxState(provider),
                rootShell = st.root && st.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE,
                userShell = !st.root && st.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE && linux != null,
                isExactApp = ::isExactApp,
                linuxRunning = linux != null || st.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.STARTING ||
                    st.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.FREE || st.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.BUSY,
            ))
            when (route.target) {
                io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LINUX -> {
                    recordSubmitted(line)
                    runInLinuxShell(route.command, route.rootSwitch)
 // Encolada (Linux arrancando): su línea la pinta LinuxEvent.QueuedRun al salir hacia bash.
                    val now = linuxShellState()
                    if (now.phase == io.github.cyberdi3go.penguinshell.api.LinuxPhase.STARTING && now.queued > 0)
                        mutateLines { if (lines.getOrNull(echoAt)?.id == echoId) lines.removeAt(echoAt) }
                    return
                }
                io.github.cyberdi3go.penguinshell.core.LineRouter.Target.NO_LINUX -> {
                    recordSubmitted(line)
                    appendError(route.message ?: io.github.cyberdi3go.penguinshell.core.LineRouter.NOT_AVAILABLE)
                    return
                }
                io.github.cyberdi3go.penguinshell.core.LineRouter.Target.APP -> {
                    recordSubmitted(line)
                    runLine(route.command, isPermissionRetry = false)
                    return
                }
                else -> Unit
            }
        }
 // `history clear` / `-c` lo atiende CommandEngine (HistoryClear); aquí no se guarda.
        if (io.github.cyberdi3go.penguinshell.core.HistoryRules.isClearCommand(line)) sharedHistory.clear() else recordSubmitted(line)
        runLine(line, isPermissionRetry = false)
    }

 /** lanza [command] en el bash persistente sin bloquear el hilo principal. */
    private fun runInLinuxShell(command: String, rootSwitch: Boolean = false) {
 // red de seguridad si el arranque aún no enganchó Linux (o se recreó la Activity).
        val attachError = if (AppDependencies.linuxProvider === io.github.cyberdi3go.penguinshell.api.NoLinuxProvider) {
            io.github.cyberdi3go.penguinshell.core.CommandExtensions.attach(getApplication())
        } else null
        if (maybeOpenLinuxSetup()) { pendingLinuxCommand = command; return }
        val result = runCatching { AppDependencies.linuxProvider.runInShell(command, rootSwitch) }
        val session = result.getOrNull()
        if (session == null) {
 // aviso claro; nunca «Did you mean …». la excepción real si la hubo.
            val avail = runCatching { AppDependencies.linuxProvider.available() }.getOrDefault(false)
            val installed = avail && runCatching { AppDependencies.linuxProvider.status() }.getOrNull() != null
            appendError(io.github.cyberdi3go.penguinshell.core.LinuxErrors.noSession(
                result.exceptionOrNull() ?: attachError.takeIf { !avail }, avail, installed,
            ))
            return
        }
        if (linux == null) openLinux(session)
    }

 /** Ejecuta una línea en el motor. [isPermissionRetry] = reintento tras conceder un permiso. */
    private fun runLine(line: String, isPermissionRetry: Boolean) {
        val eng = engine
        if (eng == null) {
            appendError("Engine unavailable. To exit: 3-finger hold or top-right corner.")
            return
        }
        currentJob = viewModelScope.launch {
            execMutex.withLock {
                running = true
                currentIsRetry = isPermissionRetry
                try {
                    eng.execute(line).collect { handle(it) }
                    promptExit = runCatching { eng.lastExitCode() }.getOrNull()
                    onNetCommandCompleted(line)
                    consecutiveFailures = 0
                    pendingConfirm = runCatching { eng.pendingConfirmation() }.getOrNull()
                } catch (e: CancellationException) {
                    appendSystem("^C")
                    throw e
                } catch (t: Throwable) {
                    onEngineFailure(t)
                } finally {
                    running = false
                    currentIsRetry = false
                }
            }
        }
    }

    private fun handle(ev: EngineEvent) {
        when (ev) {
            is EngineEvent.Output -> appendText(ev.text, if (ev.isError) LineKind.Error else LineKind.Output)
            EngineEvent.Clear -> clearScreen()
            is EngineEvent.SetTheme -> {
                if (TerminalThemes.contains(ev.themeId)) {
                    updateSettings { it.copy(themeId = TerminalThemes.canonical(ev.themeId) ?: TerminalThemes.DEFAULT_ID) }
                } else {
                    appendError("theme: unknown theme '${ev.themeId}'. Themes: ${TerminalThemes.ids.joinToString(", ")}")
                }
            }
            EngineEvent.OpenSettings -> screen = Screen.Settings
            is EngineEvent.OpenManual -> screen = Screen.Manual(ev.topic)
            is EngineEvent.RequestPermission -> onPermissionRequested(ev)
 // Nacen en core/: la UI no abre selector. SAF solo para el backup.
            EngineEvent.CaptureTerminal,
            EngineEvent.PickConfigFile,
            is EngineEvent.ExportConfigFile -> appendSystem(SAF_NOT_AVAILABLE)
 // 1.1.0 (LÓGICA): la paleta ya existe.
            EngineEvent.OpenPalette -> openPalette()
 // 1.2.2: overlays a pantalla completa en la terminal.
            EngineEvent.OpenBtop -> screen = Screen.Btop
            EngineEvent.OpenHtop -> screen = Screen.Htop
            EngineEvent.OpenCmatrix -> screen = Screen.Cmatrix
 // 1.2.9: APK-UI conecta aquí el overlay del sl animado; de momento queda el tren estático.
            EngineEvent.OpenSl -> screen = Screen.Sl
            is EngineEvent.OpenPipes -> screen = Screen.Pipes(ev.pipes, ev.style)
            is EngineEvent.OpenBonsai -> screen = Screen.Bonsai(ev.live, ev.infinite, ev.blossom)
            is EngineEvent.OpenTtyClock -> screen = Screen.TtyClock(ev.color)
            EngineEvent.OpenLinux -> openLinuxFromProvider()
        }
    }

 // ---------------------------------------------------------------- permisos en el momento de uso

    private fun str(id: Int, vararg args: Any): String = getApplication<Application>().getString(id, *args)

    private fun onPermissionRequested(ev: EngineEvent.RequestPermission) {
        val perm = ev.permission
        when {
            perm !in ALLOWED_PERMISSIONS -> appendError(str(R.string.perm_not_allowed, perm))
 // Un reintento que vuelve a pedir permiso no puede abrir otro diálogo (sin bucles).
            currentIsRetry -> appendError(str(R.string.perm_unavailable, permLabel(perm)))
 // No se apilan peticiones.
            pendingPermission != null -> Unit
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ->
                onPermissionResult(PermissionRequest(perm, ev.retryLine), granted = true, permanentlyDenied = false)
            else -> pendingPermission = PermissionRequest(perm, ev.retryLine)
        }
    }

 /** La UI lo llama al recibir el resultado (o sin diálogo si ya estaba concedido / no declarado). */
    fun onPermissionResult(req: PermissionRequest, granted: Boolean, permanentlyDenied: Boolean, notDeclared: Boolean = false) {
        if (pendingPermission == req) pendingPermission = null
        val label = permLabel(req.permission)
        when {
            notDeclared -> appendError(str(R.string.perm_not_declared, label))
            granted -> {
                appendSystem(str(R.string.perm_granted, label))
                req.retryLine?.let { line ->
                    append(TermLine(nextId++, line, LineKind.Command, promptString()))
                    followTick++
                    runLine(line, isPermissionRetry = true)
                }
            }
            else -> {
                appendError(str(R.string.perm_denied, label))
                if (permanentlyDenied) appendSystem(str(R.string.perm_settings_hint))
            }
        }
    }

    private fun permLabel(perm: String): String = when (perm) {
        android.Manifest.permission.POST_NOTIFICATIONS -> str(R.string.perm_label_notifications)
        else -> perm.substringAfterLast('.')
    }

    private fun onEngineFailure(t: Throwable) {
        consecutiveFailures++
        appendError("internal engine error (${t.javaClass.simpleName}). Terminal is still running.")
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
            engineStatus = EngineStatus.Failed("Engine failed $consecutiveFailures times in a row.")
        }
    }

    private fun safeComplete(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val eng = engine ?: return emptyList()
        return try {
 // distinct(): claves duplicadas en la LazyRow de sugerencias harían caer la app.
            eng.complete(text).asSequence().filter { it.isNotEmpty() }.distinct().take(MAX_SUGGESTIONS).toList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun safePredict(text: String): String? {
        if (text.isBlank()) return null
        val route = io.github.cyberdi3go.penguinshell.ui.terminal.InputRoute.route(
            text, ::isLauncherCommand, ::hasGuestCommand,
        )
        if (route.target == io.github.cyberdi3go.penguinshell.core.LineRouter.Target.LINUX && route.command.isNotBlank()) {
            val linuxSuffix = runCatching {
                AppDependencies.linuxProvider.predictor?.predict(route.command, lastLinuxCwd)
            }.getOrNull()?.takeIf { io.github.cyberdi3go.penguinshell.ui.linux.CompositeSessionPredictor.isValidSuffix(it) }
            if (linuxSuffix != null) return text + linuxSuffix
            return sharedHistory.predict(text, lastLinuxCwd)?.let { text + it }
        }
        val eng = engine
        val fromEngine = if (eng == null) null else try {
            eng.predict(text)?.takeIf { it.length > text.length && it.startsWith(text) }
        } catch (_: Throwable) {
            null
        }
        return fromEngine ?: sharedHistory.predict(text, lastLinuxCwd)?.let { text + it }
    }

    private fun safeSuggest(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val eng = engine ?: return emptyList()
        return try {
            eng.suggest(text).asSequence().filter { it.isNotEmpty() }.distinct().take(MAX_SUGGESTIONS).toList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun safeHistoryFromEngine(): List<String> = try {
        engine?.history().orEmpty()
    } catch (_: Throwable) {
        emptyList()
    }

    private fun safeHistory(): List<String> =
        sharedHistory.entries.ifEmpty { safeHistoryFromEngine() }

 // ---------------------------------------------------------------- buffer

    private fun appendSystem(text: String) = appendText(text, LineKind.System)
    private fun appendError(text: String) = appendText(text, LineKind.Error)

    private var outputBlockId = 0L

 /** 1.2.9: líneas máximas en pantalla; sigue a `settings.scrollback`. */
    private var maxLines = MAX_LINES

    private fun lastCommandIsFetch(): Boolean {
        val last = lines.lastOrNull { it.kind == LineKind.Command } ?: return false
        val cmd = last.text.trim().substringBefore(' ').lowercase()
        return cmd == "fastfetch" || cmd == "neofetch"
    }

    private fun appendText(text: String, kind: LineKind) {
        val parts = text.split('\n')
        val start = if (parts.size > maxLines) parts.size - maxLines else 0
        val newLines = ArrayList<TermLine>(parts.size - start)
        var widest = maxLineChars
        val block = ++outputBlockId
        val tight = kind == LineKind.Output && lastCommandIsFetch()
        for (i in start until parts.size) {
            newLines += TermLine(nextId++, parts[i], kind, tight = tight, blockId = block)
            if (!wrapLines) widest = maxOf(widest, visibleWidth(parts[i]))
        }
        if (widest != maxLineChars) maxLineChars = widest.coerceAtMost(MAX_LINE_CHARS)
        mutateLines {
            lines.addAll(newLines)
            trim()
        }
    }

    private fun append(line: TermLine) {
        if (!wrapLines) {
            val w = line.prefix.length + visibleWidth(line.text)
            if (w > maxLineChars) maxLineChars = w.coerceAtMost(MAX_LINE_CHARS)
        }
        mutateLines {
            lines.add(line)
            trim()
        }
    }

    private fun trim() {
        val excess = lines.size - maxLines
        if (excess > 0) lines.removeRange(0, excess)
    }

    private fun visibleWidth(s: String): Int =
        if (s.indexOf('\u001B') < 0 && s.indexOf('\t') < 0) s.length else AnsiParser.strip(s).length

    fun setWrap(wrap: Boolean) {
        wrapLines = wrap
        uiPrefs.wrapLines = wrap
        if (!wrap) {
            var widest = 0
            for (l in lines) widest = maxOf(widest, l.prefix.length + visibleWidth(l.text))
            maxLineChars = widest.coerceAtMost(MAX_LINE_CHARS)
        }
    }

 // ---------------------------------------------------------------- 2.0.0-alpha1: sesión Linux

    private var linux: LinuxSessionController? = null

 /** true mientras hay una sesión Linux en la terminal (indicador en pantalla, entrada al pty). */
    var linuxActive by mutableStateOf(false)
        private set

 /** la sesión pide contraseña: línea enmascarada, sin predicción ni historial. */
    var linuxPassword by mutableStateOf(false)
        private set

    private fun refreshLinuxPassword() {
        val pw = linux?.passwordMode == true
        if (pw != linuxPassword) linuxPassword = pw
        if (pw) prediction = null
    }

 /** Línea en curso de la sesión (sin `\n`, p. ej. el prompt de bash): se pinta como prompt. */
    var linuxPrompt by mutableStateOf("")
        private set

 /** rejilla de pantalla completa (nano, less, htop) o null; [screenVersion] sube con cada cambio. */
    var vtScreen by mutableStateOf<io.github.cyberdi3go.penguinshell.ui.linux.VtScreen?>(null, androidx.compose.runtime.neverEqualPolicy())
        private set
    var screenVersion by mutableIntStateOf(0)
        private set

 /** Tamaño medido por la vista de pantalla completa: va a la rejilla y al pty. */
    fun onScreenSize(cols: Int, rows: Int) {
        linux?.resizeScreen(cols, rows)
    }

 /** red del guest según `LinuxProvider.status()`; null = sin dato (no se enseña). */
    var netOn by mutableStateOf<Boolean?>(null)
        private set

 /** Diálogo «Restart the session now?» tras `linux red off` con una sesión abierta. */
    var confirmRestart by mutableStateOf(false)
        private set

 /** estado completo de Linux según `LinuxProvider.status()`. */
    var linuxStatus by mutableStateOf<io.github.cyberdi3go.penguinshell.api.LinuxStatus?>(null)
        private set

    fun refreshNet() {
        viewModelScope.launch {
            val (st, list) = withContext(Dispatchers.IO) {
                val status = runCatching { AppDependencies.linuxProvider.status() }.getOrNull()
                val distros = runCatching { AppDependencies.linuxProvider.distros() }.getOrDefault(emptyList())
                status to distros
            }
            linuxStatus = st
            netOn = st?.networkOn
            distros = io.github.cyberdi3go.penguinshell.ui.linux.DistroUiModel.from(list)
        }
    }

    var distros by mutableStateOf<List<io.github.cyberdi3go.penguinshell.ui.linux.DistroItem>>(emptyList())
        private set
    var pendingDistroAction by mutableStateOf<io.github.cyberdi3go.penguinshell.ui.linux.DistroAction?>(null)
        private set


 /** estado de copias de seguridad (export/import único) y diálogos. */
    var distroMessage by mutableStateOf<String?>(null)
        private set
    var pendingBackupExport by mutableStateOf<String?>(null)
        private set
    var pickBackupImport by mutableStateOf(false)
        private set
    private var pendingBackupImportUri: Uri? = null
    var pendingBackupImportName by mutableStateOf<String?>(null)
        private set
    var fullBackupBusy by mutableStateOf(false)
        private set
    var fullBackupMessage by mutableStateOf<String?>(null)
        private set
    var pendingDanger by mutableStateOf<io.github.cyberdi3go.penguinshell.ui.linux.DangerPrompt?>(null)
        private set
    private var pendingDangerAction: (() -> Unit)? = null

    fun openLinuxStatus() {
        distroMessage = null
        refreshNet()
        screen = Screen.LinuxStatus
    }

    fun openDistros() {
        distroMessage = null
        refreshNet()
        screen = Screen.Distros
    }

    fun onDistroSelected(item: io.github.cyberdi3go.penguinshell.ui.linux.DistroItem) {
        when {
            item.active -> distroMessage = "${item.name} is already active."
            item.installed -> pendingDistroAction = io.github.cyberdi3go.penguinshell.ui.linux.DistroAction(item, install = false)
            else -> pendingDistroAction = io.github.cyberdi3go.penguinshell.ui.linux.DistroAction(item, install = true)
        }
    }

    fun dismissDistroAction() {
        pendingDistroAction = null
    }

    fun confirmDistroAction() {
        val action = pendingDistroAction ?: return
        pendingDistroAction = null
        if (action.install) startDistroInstall(action.item) else switchToDistro(action.item)
    }

    private fun startDistroInstall(item: io.github.cyberdi3go.penguinshell.ui.linux.DistroItem) {
        if (maybeOpenLinuxSetup()) return
        viewModelScope.launch {
            linux?.finish()
            val session = withContext(Dispatchers.IO) {
                runCatching { AppDependencies.linuxProvider.installDistro(item.id) }.getOrNull()
            }
            if (session == null) {
                distroMessage = "Could not start install for ${item.name}."
                return@launch
            }
            closePanels()
            openLinux(session)
        }
    }

    private fun switchToDistro(item: io.github.cyberdi3go.penguinshell.ui.linux.DistroItem) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { AppDependencies.linuxProvider.switchDistro(item.id) }.getOrDefault(false)
            }
            if (!ok) {
                distroMessage = "Could not switch to ${item.name}."
                return@launch
            }
            distroMessage = "Switched to ${item.name}."
            refreshNet()
        }
    }

    fun requestDangerConfirmation(command: String, reason: String, onConfirm: () -> Unit) {
        pendingDangerAction = onConfirm
        pendingDanger = io.github.cyberdi3go.penguinshell.ui.linux.DangerPrompt(command, reason)
    }

    fun dismissDanger() {
        pendingDanger = null
        pendingDangerAction = null
    }

    fun confirmDanger() {
        val action = pendingDangerAction
        pendingDanger = null
        pendingDangerAction = null
        action?.invoke()
    }

    fun requestBackupExport() {
        if (fullBackupBusy) return
        fullBackupMessage = null
        pendingBackupExport = "penguinshell-backup.tar.gz"
    }

    fun onBackupExportDestination(uri: Uri?) {
        pendingBackupExport = null
        if (uri == null) {
            fullBackupMessage = "Backup export cancelled."
            return
        }
        fullBackupBusy = true
        fullBackupMessage = null
        viewModelScope.launch {
            val err = withContext(Dispatchers.IO) { runCatching { deliverFullBackupExport(uri) }.getOrElse { it.message ?: "Export failed." } }
            fullBackupBusy = false
            fullBackupMessage = err ?: "Backup exported."
        }
    }

    fun requestBackupImport() {
        if (fullBackupBusy) return
        fullBackupMessage = null
        pickBackupImport = true
    }

    fun onBackupImportPicked(uri: Uri?) {
        pickBackupImport = false
        if (uri == null) {
            fullBackupMessage = "Backup import cancelled."
            return
        }
        pendingBackupImportUri = uri
        pendingBackupImportName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "selected archive" } ?: "selected archive"
    }

    fun dismissBackupImport() {
        pendingBackupImportUri = null
        pendingBackupImportName = null
        fullBackupMessage = "Backup import cancelled."
    }

    fun confirmBackupImport() {
        val uri = pendingBackupImportUri ?: return
        pendingBackupImportUri = null
        pendingBackupImportName = null
        fullBackupBusy = true
        fullBackupMessage = null
        viewModelScope.launch {
            val err = withContext(Dispatchers.IO) { runCatching { deliverFullBackupImport(uri) }.getOrElse { it.message ?: "Import failed." } }
            fullBackupBusy = false
            fullBackupMessage = err ?: "Backup imported."
            if (err == null) {
                refreshNet()
 // El archivo restaurado deja needsFirstBootPassword = true: reabrir el asistente.
                linuxSetupCompleted = false
                maybeOpenLinuxSetup()
            }
        }
    }

    private fun launcherSettingsBytes(): ByteArray =
        io.github.cyberdi3go.penguinshell.data.ConfigParser.render(_settings.value).toByteArray(Charsets.UTF_8)

    private fun applyLauncherSettings(bytes: ByteArray): String? {
        return when (val parsed = io.github.cyberdi3go.penguinshell.data.ConfigParser.parse(bytes)) {
            is io.github.cyberdi3go.penguinshell.data.ConfigParser.Result.Ok -> {
                settingsHolder.value.update { parsed.parsed.applyTo(it) }
                null
            }
            is io.github.cyberdi3go.penguinshell.data.ConfigParser.Result.Fail ->
                "Linux files restored, but launcher settings could not be applied: ${parsed.errors.firstOrNull() ?: "invalid file"}."
        }
    }

    private fun deliverFullBackupExport(uri: Uri): String? {
        val app = getApplication<android.app.Application>()
        val bytes = launcherSettingsBytes()
        val out = app.contentResolver.openOutputStream(uri) ?: return "Could not open the selected file."
        return out.use { stream ->
            AppDependencies.linuxProvider.exportBackup(stream, bytes).fold(
                onSuccess = { null },
                onFailure = { it.message ?: "Export failed." },
            )
        }
    }

    private fun deliverFullBackupImport(uri: Uri): String? {
        val app = getApplication<android.app.Application>()
        val input = app.contentResolver.openInputStream(uri) ?: return "Could not open the selected file."
        val result = input.use { stream -> AppDependencies.linuxProvider.importBackup(stream) }
        val bytes = result.getOrElse { return it.message ?: "Import failed." }
        return applyLauncherSettings(bytes)
    }


 /** Tras ejecutarse `linux red|net …`: refresca el indicador y, con `off` y sesión abierta, pregunta. */
    private fun onNetCommandCompleted(line: String) {
        val m = NET_COMMAND.matchEntire(line.trim()) ?: return
        refreshNet()
        if (m.groupValues[2].equals("off", ignoreCase = true) && linux != null) confirmRestart = true
    }

    fun dismissRestart() {
        confirmRestart = false
    }

 /** Sí en el diálogo: reinicia la sesión (bloqueante, en IO) y engancha la nueva. */
    fun restartLinuxSession() {
        confirmRestart = false
        viewModelScope.launch {
            val fresh = withContext(Dispatchers.IO) {
                runCatching { AppDependencies.linuxProvider.restartSession() }.getOrNull()
            }
            linux?.finish()
            if (fresh == null) appendError("Could not restart the Linux session") else openLinux(fresh)
        }
    }

 /** `linux` (EngineEvent.OpenLinux): pide la sesión al proveedor fuera del hilo principal. */
    fun openLinuxFromProvider() {
        if (linux != null) {
            appendError("A Linux session is already running.")
            return
        }
        if (maybeOpenLinuxSetup()) return
        viewModelScope.launch {
            val session = withContext(Dispatchers.Default) {
                runCatching {
                    val p = AppDependencies.linuxProvider
                    if (p.available()) p.open() else null
                }.getOrNull()
            }
            if (session == null) appendError(LINUX_UNAVAILABLE) else openLinux(session)
        }
    }

 /**
 * Pone la terminal en modo sesión: la entrada, Tab, flechas, Esc y Ctrl van a [session] y su
 * salida (sin ANSI) se añade a la pantalla. Al pasar `isRunning` a false se vuelve al launcher.
 */
    fun openLinux(session: ShellSession) {
        if (linux != null) {
            appendError("A Linux session is already running.")
            return
        }
        screen = Screen.Terminal
        search = null
        ctrlArmed = false
        setInput("")
        historyCursor.reset()
        suggestions = Suggestions()
        prediction = null
        linuxPrompt = ""
        val size = kotlinx.coroutines.flow.combine(
            io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.columns,
            io.github.cyberdi3go.penguinshell.ui.fastfetch.TerminalMetrics.rows,
        ) { c, r -> c to r }
        val sessionPredictor = runCatching { AppDependencies.linuxProvider.predictor }.getOrNull()
        val controller = LinuxSessionController(session, viewModelScope, size, object : LinuxSessionController.Sink {
            override fun onOutput(chunk: LineChunk) = onLinuxOutput(chunk)
            override fun onEnded(lastLine: String?) = onMain { onLinuxEnded(lastLine) }
            override fun onScreen(screen: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen?) = onLinuxScreen(screen)
        }, sessionPredictor, { runCatching { AppDependencies.linuxProvider.echoEnabled() }.getOrNull() }, sharedHistory, Dispatchers.Default)
        linux = controller
        linuxActive = true
        followTick++
        controller.start()
        refreshNet()
    }

 /**
 * avisos de Linux. Linux se para y arranca en silencio. Ni «Linux stopped
 * (idle)» ni «Starting Linux…» van al historial (el arranque lento ya se ve en la línea de estado tenue,
 * que no se queda). La parada por inactividad nunca ocurre con procesos del usuario vivos (IdlePolicy).
 */
    private fun onLinuxEvent(ev: io.github.cyberdi3go.penguinshell.api.LinuxEvent) {
        when (ev) {
            io.github.cyberdi3go.penguinshell.api.LinuxEvent.StartingSlow -> Unit
 // la orden encolada sale ahora: su línea con el prompt actual, y luego su salida.
            is io.github.cyberdi3go.penguinshell.api.LinuxEvent.QueuedRun -> { append(TermLine(nextId++, ev.command, LineKind.Command, promptString())); followTick++ }
            is io.github.cyberdi3go.penguinshell.api.LinuxEvent.Notice -> appendSystem(ev.text)
            is io.github.cyberdi3go.penguinshell.api.LinuxEvent.Stopped ->
                io.github.cyberdi3go.penguinshell.ui.linux.LinuxNotices.stopNotice(ev.reason == io.github.cyberdi3go.penguinshell.api.LinuxStopReason.CRASHED)
                    ?.let { appendSystem(it) }
            else -> Unit
        }
    }

 /** código de salida de la última orden del launcher (el prompt lo muestra si no es 0). */
    var promptExit by mutableStateOf<Int?>(null)
        private set

 /** aviso discreto de la salida de emergencia (Atrás en pantalla completa). */
    var emergencyNotice by mutableStateOf<String?>(null)
        private set
    private var noticeJob: kotlinx.coroutines.Job? = null

    fun onAltBack() {
        val c = linux ?: return
        emergencyNotice = c.emergencyBack()
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch { delay(3_000); emergencyNotice = null }
    }

 /** Cierra la sesión desde la UI (si la hay). */
    fun closeLinux() {
        linux?.finish()
    }

    private val outputBurstLock = Any()
    private var pendingOutput: LineChunk? = null
    private var lastOutputFlushAt = 0L
    private var outputFlushJob: Job? = null

    private val screenBurstLock = Any()
    private var pendingScreen: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen? = null
    private var pendingScreenExit = false
    private var screenFirstPendingAt = 0L
    private var screenLastChunkAt = 0L
    private var screenFlushJob: Job? = null
    private var lastPaintedScreenWasNull = true

    private fun onMain(block: () -> Unit) {
        viewModelScope.launch(Dispatchers.Main.immediate) { block() }
    }

    private fun onLinuxOutput(chunk: LineChunk) {
        val now = System.currentTimeMillis()
        var paint: LineChunk? = null
        synchronized(outputBurstLock) {
            pendingOutput = OutputBurst.merge(pendingOutput, chunk, maxLines)
            if (OutputBurst.shouldFlush(now, lastOutputFlushAt)) {
                paint = pendingOutput
                pendingOutput = null
                lastOutputFlushAt = now
            } else if (outputFlushJob == null) {
                outputFlushJob = viewModelScope.launch(Dispatchers.Main) {
                    delay(OutputBurst.THROTTLE_MS)
                    val c = synchronized(outputBurstLock) {
                        outputFlushJob = null
                        lastOutputFlushAt = System.currentTimeMillis()
                        pendingOutput.also { pendingOutput = null }
                    }
                    if (c != null) paintLinuxOutput(c)
                }
            }
        }
        if (paint != null) onMain { paintLinuxOutput(paint!!) }
    }

    private fun onLinuxScreen(screen: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen?) {
        val now = System.currentTimeMillis()
        var paint: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen? = null
        var flush = false
        synchronized(screenBurstLock) {
            if (screen == null) {
                pendingScreen = null
                pendingScreenExit = true
                flush = true
            } else {
                pendingScreen = screen
                pendingScreenExit = false
                val entering = lastPaintedScreenWasNull
                if (io.github.cyberdi3go.penguinshell.ui.linux.ScreenBurst.flushImmediately(entering)) {
                    flush = true
                } else {
                    screenLastChunkAt = now
                    if (screenFlushJob == null) {
                        screenFirstPendingAt = now
                        screenFlushJob = viewModelScope.launch(Dispatchers.Main) {
                            while (true) {
                                val d = synchronized(screenBurstLock) {
                                    io.github.cyberdi3go.penguinshell.ui.linux.ScreenBurst.delayFor(
                                        System.currentTimeMillis(), screenFirstPendingAt, screenLastChunkAt,
                                    )
                                }
                                if (d <= 0L) break
                                delay(d)
                            }
                            val s = synchronized(screenBurstLock) {
                                screenFlushJob = null
                                val exit = pendingScreenExit
                                val p = pendingScreen
                                pendingScreen = null
                                pendingScreenExit = false
                                lastPaintedScreenWasNull = exit || p == null
                                if (exit) null else p
                            }
                            paintScreen(s)
                        }
                    }
                }
            }
            if (flush) {
                screenFlushJob?.cancel()
                screenFlushJob = null
                paint = screen
                pendingScreen = null
                pendingScreenExit = false
                lastPaintedScreenWasNull = screen == null
            }
        }
        if (flush) onMain { paintScreen(paint) }
    }

    private fun paintScreen(screen: io.github.cyberdi3go.penguinshell.ui.linux.VtScreen?) {
        vtScreen = screen
        screenVersion++
        if (screen != null) prediction = null
    }

    private fun flushPendingOutput() {
        val c = synchronized(outputBurstLock) {
            outputFlushJob?.cancel()
            outputFlushJob = null
            lastOutputFlushAt = System.currentTimeMillis()
            pendingOutput.also { pendingOutput = null }
        }
        if (c != null) paintLinuxOutput(c)
    }

    private fun paintLinuxOutput(chunk: LineChunk) {
 // adelantar el fade antes de vaciar por el clear de bash y de añadir las líneas nuevas (un `clear` de bash o un
 // `ping`/`tail` en marcha no pueden perderse cuando termine la animación).
        if (chunk.cleared || chunk.completed.isNotEmpty()) {
            mutateLines {
                if (chunk.cleared) {
                    lines.clear()
                    maxLineChars = 0
                }
                if (chunk.completed.isNotEmpty()) {
                    val start = (chunk.completed.size - maxLines).coerceAtLeast(0)
                    val add = ArrayList<TermLine>(chunk.completed.size - start)
                    var widest = maxLineChars
                    for (i in start until chunk.completed.size) {
                        val t = chunk.completed[i]
 // blockId 0: sin fundido (la salida del shell puede ser muy rápida).
                        add += TermLine(nextId++, t, LineKind.Output)
                        if (!wrapLines) widest = maxOf(widest, t.length)
                    }
                    if (widest != maxLineChars) maxLineChars = widest.coerceAtMost(MAX_LINE_CHARS)
                    lines.addAll(add)
                    trim()
                }
            }
        }
        linuxPrompt = chunk.current
 // aviso breve, una vez por sesión, si Android bloquea netlink (ip/ss).
        if (io.github.cyberdi3go.penguinshell.core.NetlinkHint.shouldShow(
                if (chunk.current.contains(io.github.cyberdi3go.penguinshell.core.NetlinkHint.MARKER)) chunk.completed + chunk.current else chunk.completed)) {
            appendSystem(io.github.cyberdi3go.penguinshell.core.NetlinkHint.TEXT)
        }
        refreshLinuxPassword()
    }

    private fun onLinuxEnded(lastLine: String?) {
        flushPendingOutput()
        lastLinuxCwd = linux?.cwd ?: lastLinuxCwd
        synchronized(screenBurstLock) {
            screenFlushJob?.cancel()
            screenFlushJob = null
            pendingScreen = null
            pendingScreenExit = false
            lastPaintedScreenWasNull = true
        }
        vtScreen = null
        refreshNet()
        linux = null
        linuxActive = false
        linuxPassword = false
        linuxPrompt = ""
        ctrlArmed = false
        if (lastLine != null) append(TermLine(nextId++, lastLine, LineKind.Output))
 // con la shell gestionada, el aviso lo da LinuxEvent.Stopped.
        if (runCatching { AppDependencies.linuxProvider.shellState }.getOrNull() === io.github.cyberdi3go.penguinshell.api.NO_LINUX_STATE) appendSystem(LINUX_ENDED)
        setInput("")
        followTick++
    }

 /** Ctrl-C en la sesión: vacía la línea local (no se manda) y manda solo 0x03. */
    private fun interruptSession(session: LinuxSessionController) {
        setInput("")
        prediction = null
        session.interrupt()
        refreshLinuxPassword()
    }

 /** Lo escrito en la línea local va delante de la tecla (como si se hubiera tecleado en el pty). */
    private fun sendToSession(seq: String) {
        val c = linux ?: return
        val pending = input.text
        if (pending.isNotEmpty()) setInput("")
        c.send(pending + SessionKeys.arrow(seq, vtScreen?.appCursorKeys == true))
    }

    private fun onSessionKey(key: ExtraKey): Boolean {
        if (key == ExtraKey.CTRL) {
            ctrlArmed = !ctrlArmed
            return true
        }
        if (ctrlArmed) {
            ctrlArmed = false
            if (key == ExtraKey.ESC) return true
        }
 // Tab de la fila = como el gesto (acepta la predicción o manda `\t`).
        if (key == ExtraKey.TAB && vtScreen == null) {
 // orden en marcha o shell sin marca válida → `\t` real al PTY.
            if (!linuxFree()) sendTabToPty() else acceptSuggestion()
            return true
        }
        val seq = SessionKeys.forKey(key)
        if (seq != null) {
            sendToSession(seq)
        } else {
            val action = ExtraKeys.press(key, currentEditLine())
            if (action is KeyAction.Edit) applyKeyAction(action)
        }
        return true
    }

 // ---------------------------------------------------------------- Ctrl+R

    fun startSearch() {
        if (linux != null && !localLine()) { sendToSession("\u0012"); return }
        if (search != null) {
            searchOlder()
            return
        }
        searchDraft = input.text
        search = SearchState()
    }

    fun onSearchQuery(q: String) {
        val h = safeHistory()
        val idx = findMatch(h, q, h.size - 1)
        search = SearchState(q, idx, h.getOrNull(idx))
    }

 /** Ctrl+R repetido: coincidencia anterior (más antigua). */
    fun searchOlder() {
        val s = search ?: return
        val h = safeHistory()
        val from = if (s.matchIndex < 0) h.size - 1 else s.matchIndex - 1
        val idx = findMatch(h, s.query, from, skip = s.match)
        if (idx >= 0) search = s.copy(matchIndex = idx, match = h[idx])
    }

    private fun findMatch(h: List<String>, q: String, from: Int, skip: String? = null): Int {
        if (q.isEmpty()) return -1
        var i = from.coerceAtMost(h.size - 1)
        while (i >= 0) {
            val e = h[i]
            if (e.contains(q, ignoreCase = true) && e != skip) return i
            i--
        }
        return -1
    }

 /** Intro: ejecuta la coincidencia. */
    fun runSearchMatch() {
        val m = search?.match
        search = null
        if (m != null) submit(m) else setInput(searchDraft)
    }

 /** Flechas/TAB: deja la coincidencia en la línea para editarla. */
    fun acceptSearchMatch() {
        val m = search?.match
        search = null
        setInput(m ?: searchDraft)
    }

 /** Esc / atrás: cancela y recupera lo que había escrito. */
    fun cancelSearch() {
        search = null
        setInput(searchDraft)
    }

 // ---------------------------------------------------------------- paleta y favoritos

    fun openPalette(line: TermLine? = null) {
        paletteLine = line
        screen = Screen.Palette
    }

    fun closePanels() {
        paletteLine = null
        screen = Screen.Terminal
    }

 /** Toque en una entrada de la paleta. Solo abrir apps y acciones de la UI actúan sin Intro. */
    fun onPalettePick(e: io.github.cyberdi3go.penguinshell.ui.palette.PaletteEntry) {
        val line = paletteLine
        paletteLine = null
        screen = Screen.Terminal
        when (e.kind) {
            io.github.cyberdi3go.penguinshell.ui.palette.PaletteKind.CopyLine -> line?.let { copyLine(it) }
            io.github.cyberdi3go.penguinshell.ui.palette.PaletteKind.Favorite -> submit(e.command)
            io.github.cyberdi3go.penguinshell.ui.palette.PaletteKind.UiAction ->
                if (e.command == "settings") screen = Screen.Settings else startSearch()
            io.github.cyberdi3go.penguinshell.ui.palette.PaletteKind.Command -> setInput(e.command)
            io.github.cyberdi3go.penguinshell.ui.palette.PaletteKind.CommandWithArgs -> setInput(e.command + " ")
        }
    }

 /** doble toque en la salida: al final y a seguirlo. No aplica en pantalla completa. */
    fun jumpToEnd() {
        if (vtScreen != null) return
        followTick++
    }

 /** pegar el portapapeles en la línea de órdenes (inserta; nunca ejecuta). */
    fun pasteIntoLine() {
        if (vtScreen != null || search != null) return
        val raw = runCatching {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(getApplication())
        }.getOrNull()
        val text = io.github.cyberdi3go.penguinshell.core.PasteRules.sanitize(raw) ?: run { showToast(str(R.string.paste_empty)); return }
        val cur = input
        val (t, pos) = io.github.cyberdi3go.penguinshell.core.PasteRules.insert(cur.text, cur.selection.start, cur.selection.end, text)
        acceptedApp = io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.retain(acceptedApp, t, fromAcceptFill = false)
        input = TextFieldValue(t, TextRange(pos))
    }

    fun copyLine(line: TermLine) {
        val plain = AnsiParser.strip(line.prefix + line.text)
        runCatching {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("terminal", plain))
        }
        showToast(str(R.string.line_copied))
    }

    private fun showToast(text: String) {
        toast = text
        toastJob?.cancel()
        toastJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1500)
            toast = null
        }
    }

 /** Desde ajustes: escribe la orden en la línea (se aplica con Intro). */
    fun writeFromSettings(text: String) {
        screen = Screen.Terminal
        setInput(text)
    }

 /**
 * Deslizar → o TAB: escribe la predicción que se ve en gris tras el cursor (estilo fish).
 * Si esa predicción es una app, SOLO rellena el nombre exacto (nunca `open`); la app se abre con Intro.
 * Si no hay predicción, completa como un TAB normal. Nunca ejecuta la orden: eso es Intro.
 */
    fun acceptSuggestion() {
        val session = linux
        if (session != null && !localLine()) {
 // con predicción en gris se escribe en la línea local (sin `\t`); si no, Tab al pty.
            val text = input.text
            val shown = prediction?.takeIf { predictionFor == text }?.let { SuggestionView.ghost(text, it) }
            val full = session.acceptOrTab(text, shown)
            if (full != null) setInput(full) else if (text.isNotEmpty()) setInput("")
            return
        }
        val p = prediction
 // aceptar la app sugerida en gris rellena SOLO el nombre; Intro es quien la abre.
        val g = predictedGhost
        if (g != null && predictedGhostFor == input.text && input.text.isNotBlank() && pendingConfirm == null && search == null) {
            val mark = io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.mark(g)
            predictedGhost = mark.ghost
            predictedGhostFor = mark.line
            val before = input.text
            setInput(mark.line) // tira cualquier marca previa; la nueva se fija después, contra input.text
            noteCompletion(before, mark.line)
            acceptedApp = io.github.cyberdi3go.penguinshell.core.AcceptSuggestion.retain(mark, input.text, fromAcceptFill = true)
            return
        }
        if (p != null && predictionFor == input.text && p.length > input.text.length && p.startsWith(input.text)) {
            val before = input.text
            setInput(p)
            noteCompletion(before, p)
        } else if (linux != null && localLine() && tabHook != null && AppDependencies.completionSource != null) {
 // con bash libre, el gesto sin predicción completa como el TAB (compgen oculto, nada a readline).
            tabHook?.invoke()
        } else {
            applyTab()
        }
    }

 /** TAB de bash libre (lo engancha TerminalApp al TabKeyDispatcher). Solo lo usa [acceptSuggestion]. */
    var tabHook: (() -> Unit)? = null

 /**
 * Retroceso con la línea local vacía en una sesión Linux: manda DEL (0x7f) al pty.
 * Devuelve false (sin hacer nada) fuera de la sesión o si hay texto local que borrar.
 */
    fun sessionBackspace(): Boolean {
        if (!SessionKeys.backspaceGoesToSession(linux != null && !localLine(), input.text)) return false
        sendToSession(SessionKeys.BACKSPACE)
        return true
    }

 /** Ctrl+W (teclado / TalkBack): borra la última palabra; con la línea vacía no hace nada. */
    fun deleteWord() {
        if (linux != null && !localLine() && input.text.isEmpty()) { sendToSession("\u0017"); return }
        val t = input.text.trimEnd()
        if (t.isEmpty()) {
            setInput("")
            return
        }
        val i = t.lastIndexOf(' ')
        setInput(if (i < 0) "" else t.substring(0, i + 1))
    }

 /**
 * deslizar ← borra TODA la línea de órdenes («borrar lo escrito»).
 * Nunca ejecuta. Con la línea local vacía en una sesión Linux, manda Ctrl+U al pty.
 */
    fun clearInputLine() {
        if (linux != null && !localLine() && input.text.isEmpty()) { sendToSession("\u0015"); return }
        setInput("")
    }

 /** Tocar una sugerencia: una app se abre ya; una orden solo se escribe (Intro la ejecuta). */
    fun pickSuggestion(item: io.github.cyberdi3go.penguinshell.ui.terminal.SuggestionItem) {
        when (val tap = io.github.cyberdi3go.penguinshell.core.GestureMap.onSuggestionTap(item.line)) {
            is io.github.cyberdi3go.penguinshell.core.GestureMap.Tap.Run -> submit(tap.line)
            is io.github.cyberdi3go.penguinshell.core.GestureMap.Tap.Fill -> applySuggestion(tap.line)
        }
    }



 /** Inserta texto en la línea de órdenes (desde la paleta). */
    fun insertCommand(text: String) {
        screen = Screen.Terminal
        setInput(text)
    }

    fun runFromPalette(line: String) {
        screen = Screen.Terminal
        submit(line)
    }

    fun runFavorite(fav: String) {
        submit("open $fav")
    }

 // ---------------------------------------------------------------- copia de seguridad

    private suspend fun backup(): BackupService {
        backupService?.let { return it }
        val store = settingsHolder.value
        val svc = withContext(Dispatchers.Default) {
            runCatching { AppDependencies.createBackupService(getApplication(), store) }.getOrNull()
        } ?: FakeBackupService
        backupService = svc
        return svc
    }

    fun exportBackup() {
        if (backupBusy) return
        backupBusy = true
        backupMessage = null
        viewModelScope.launch {
            val r = try {
                backup().export()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            backupMessage = r.fold(
                onSuccess = { "Backup saved: $it" },
                onFailure = { "Could not export: ${it.message ?: it.javaClass.simpleName}" },
            )
            backupBusy = false
        }
    }

    fun importBackup(uri: Uri) {
        if (backupBusy) return
        backupBusy = true
        backupMessage = null
        viewModelScope.launch {
            val r = try {
                backup().import(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            backupMessage = r.fold(
                onSuccess = { "Configuration imported." },
                onFailure = { "Could not import: ${it.message ?: it.javaClass.simpleName}" },
            )
            backupBusy = false
        }
    }

    override fun onCleared() {
        tabs.closeAll()
        io.github.cyberdi3go.penguinshell.core.HistoryClear.remove("predictor")
        io.github.cyberdi3go.penguinshell.core.HistoryClear.remove("session")
        io.github.cyberdi3go.penguinshell.core.HistoryClear.remove("cwd")
        linux?.finish()
        super.onCleared()
    }

    fun clearBackupMessage() {
        backupMessage = null
    }

 /** Pulsar Home estando ya en el launcher: volver a la terminal. */
    fun onHomePressed() {
        search = null
        paletteLine = null
        screen = Screen.Terminal
        followTick++
    }

    companion object {
 /** `linux red|net [on|off]` en el launcher. */
        private val NET_COMMAND = Regex("linux\\s+(red|net)(?:\\s+(on|off))?", RegexOption.IGNORE_CASE)
        const val MIN_FONT_SP = 10f
        const val MAX_FONT_SP = 28f
 /** Máximo de flechas que manda al pty un solo paso de arrastre del cursor. */
        const val MAX_CURSOR_BURST = 16
        const val MAX_LINES = 5000
        const val MAX_LINE_CHARS = 400

 /** Lista cerrada de permisos que el motor puede pedir a través de la UI. */
        @SuppressLint("InlinedApi") // Constante de texto; en Android < 13 no se pide (ver onPermissionRequested).
        val ALLOWED_PERMISSIONS: Set<String> = setOf(android.Manifest.permission.POST_NOTIFICATIONS)
        const val MAX_SUGGESTIONS = 30
        const val MAX_CONSECUTIVE_FAILURES = 3
        const val LINUX_UNAVAILABLE = "Linux is not available in this build."
        const val LINUX_ENDED = "[Linux session ended]"
        const val SAF_NOT_AVAILABLE = "Not available. Use backup export/import."
    }
}
