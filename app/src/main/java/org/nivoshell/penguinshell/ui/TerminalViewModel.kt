/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.ui

import androidx.core.content.edit
import org.nivoshell.penguinshell.ui.desktop.LaunchPolicy
import org.nivoshell.penguinshell.ui.settings.StartMode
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
import org.nivoshell.penguinshell.ui.terminal.EditLine
import org.nivoshell.penguinshell.ui.terminal.ExtraKey
import org.nivoshell.penguinshell.ui.terminal.ExtraKeys
import org.nivoshell.penguinshell.ui.terminal.KeyAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.api.EngineEvent
import org.nivoshell.penguinshell.api.LinuxPhase
import org.nivoshell.penguinshell.api.LinuxShellState
import org.nivoshell.penguinshell.api.PackageInstall
import org.nivoshell.penguinshell.api.PasswdFlow
import org.nivoshell.penguinshell.api.ShellSession
import org.nivoshell.penguinshell.core.EnterAppGhost
import org.nivoshell.penguinshell.ui.desktop.DesktopCommand
import org.nivoshell.penguinshell.core.AcceptSuggestion
import org.nivoshell.penguinshell.core.LineRouter
import org.nivoshell.penguinshell.core.AppGhost
import org.nivoshell.penguinshell.ui.linux.LineChunk
import org.nivoshell.penguinshell.ui.linux.OutputBurst
import org.nivoshell.penguinshell.ui.linux.LinuxSessionController
import org.nivoshell.penguinshell.ui.linux.SessionKeys
import org.nivoshell.penguinshell.ui.terminal.SuggestionView
import org.nivoshell.penguinshell.ui.terminal.UnifiedPrompt
import org.nivoshell.penguinshell.api.PromptInfo
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.api.TerminalEngine
import org.nivoshell.penguinshell.api.TerminalSettings
import org.nivoshell.penguinshell.ui.fake.FakeSettingsStore
import org.nivoshell.penguinshell.ui.safemode.SafeModeGuard
import org.nivoshell.penguinshell.ui.theme.TerminalThemes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import android.net.Uri
import android.os.Build
import org.nivoshell.penguinshell.R
import org.nivoshell.penguinshell.ui.settings.WorkPage
import org.nivoshell.penguinshell.ui.settings.WorkLinux
import org.nivoshell.penguinshell.ui.ansi.AnsiParser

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
    /** Servidores, órdenes favoritas y herramientas de red. */
    data class Admin(val tab: org.nivoshell.penguinshell.ui.sysadmin.AdminTab) : Screen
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

/** The regular Debian prompt is shared with the launcher only after a trusted
 * shell marker. Never inspect terminal output to guess whether a program is idle. */
internal object MobilePromptPolicy {
    fun permits(
        state: LinuxShellState, connected: Boolean, passwd: PasswdFlow,
        secret: Boolean, fullScreen: Boolean, confirming: Boolean
    ): Boolean {
        if (secret || fullScreen || confirming || state.root || state.queued != 0 ||
            state.packageInstall == PackageInstall.Running) return false
        when (passwd) {
            PasswdFlow.Idle, PasswdFlow.Done, is PasswdFlow.Failed -> Unit
            else -> return false
        }
        return when (state.phase) {
            LinuxPhase.FREE -> connected
            LinuxPhase.NOT_INSTALLED, LinuxPhase.STOPPED, LinuxPhase.UNAVAILABLE -> !connected
            else -> false
        }
    }
}

/**
 * Estado de la terminal. Sobrevive a recreaciones de la actividad.
 * Toda llamada al motor está protegida: una excepción del motor nunca tumba la UI.
 */
@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TerminalViewModel(app: Application) : AndroidViewModel(app) {

    val emergencyExit: EmergencyExit = runCatching { AppDependencies.emergencyExit }
        .getOrDefault(org.nivoshell.penguinshell.ui.fake.FakeEmergencyExit)

    private val guard = SafeModeGuard(app)
    // Device-specific, excluded from terminal imports. Unknown values boot to a terminal.
    private val launchPrefs = app.getSharedPreferences("launcher_start", android.content.Context.MODE_PRIVATE)
    private val fullLauncher = org.nivoshell.penguinshell.BuildConfig.FLAVOR == "full"
    private var selectedStart by mutableStateOf(StartMode.decode(
        fullLauncher, runCatching { launchPrefs.getString("mode", null) }.getOrNull()
    ))
    internal val startupMode: StartMode get() = selectedStart
    val startInDesktop: Boolean get() = startupMode == StartMode.XFCE
    private val launchPolicy = LaunchPolicy(startupMode != StartMode.TERMINAL,
        runCatching { launchPrefs.getBoolean("opening", false) }.getOrDefault(true))
    private var launchReady = false
    private var foreground = false
    private var autoOpening = false

    // Manual switches and transient sheets don't change the Home preference.
    // The terminal and Xfce sessions are owned here, independent of visibility.
    // Hide the previous terminal scrollback while deciding a mobile cold start.
    internal var pendingMobileStart by mutableStateOf(startupMode == StartMode.MOBILE)
        private set
    private var mobileHome by mutableStateOf(false)
    internal val mobileVisible: Boolean get() = mobileHome && !desktopVisible &&
        engineStatus == EngineStatus.Ready && !installingDesktop &&
        !linuxPassword && pendingConfirm == null && vtScreen == null && tabs.index == 0
    internal var mobileHomeTick by mutableIntStateOf(0)
        private set

    internal fun setStartupMode(mode: StartMode) {
        if (!fullLauncher) return
        launchPolicy.cancel()
        autoOpening = false
        pendingMobileStart = false
        selectedStart = mode
        launchPrefs.edit { putString("mode", mode.token).remove("opening") }
    }

    // DesktopHost uses this to recover from an interrupted Xfce launch.
    fun setStartInDesktop(enabled: Boolean) =
        setStartupMode(if (enabled) StartMode.XFCE else StartMode.TERMINAL)

    private fun mobilePrompt(): Boolean {
        if (!fullLauncher || tabs.index != 0 || search != null) return false
        val session = linux
        // The Compose mirror invalidates an open Settings screen when Bash
        // becomes free. Recheck the live provider on every actual activation.
        if (session != null) {
            val prompt = AppDependencies.linuxPromptState ?: return false
            if (prompt.bashIdle != true || prompt.root != false) return false
        }
        val provider = AppDependencies.linuxProvider
        return runCatching {
            MobilePromptPolicy.permits(
                state = provider.shellState.value, connected = session != null,
                passwd = provider.passwdFlow.value, secret = linuxPassword || session?.passwordMode == true,
                fullScreen = vtScreen != null, confirming = pendingConfirm != null || pendingDanger != null
            )
        }.getOrDefault(false)
    }

    // canOpenWork() excludes a visible desktop. A hidden one can finish
    // connecting in the background without blocking the mobile launcher.
    internal fun canOpenMobile(): Boolean = engineStatus == EngineStatus.Ready &&
        canOpenWork() && workPage == null && mobilePrompt() &&
        !linuxSetupBusy && pendingLinuxCommand == null &&
        !confirmStop && !running && pendingPermission == null &&
        !filesExportBusy && !transferPending() &&
        (screen == Screen.Terminal || screen == Screen.Settings || screen == Screen.Palette)

    internal fun openMobile() {
        if (!canOpenMobile()) return
        launchPolicy.cancel()
        closePanels()
        ctrlArmed = false
        pendingMobileStart = false
        mobileHome = true
    }

    internal fun openTerminal() {
        launchPolicy.cancel()
        if (mobileHome) finishAutoLaunch()
        pendingMobileStart = false
        mobileHome = false
        dismissWork()
        closePanels()
    }

    internal fun onMobileReady() {
        if (mobileVisible && startupMode == StartMode.MOBILE) finishAutoLaunch()
    }

    private fun finishAutoLaunch() {
        if (!autoOpening) return
        autoOpening = false
        launchPrefs.edit { remove("opening") }
    }

    private fun tryPreferredStart() {
        val idle = screen == Screen.Terminal && !running && input.text.isEmpty() && search == null &&
            workPage == null && !desktopVisible && !desktopOpening && !installingDesktop && linux == null && !linuxSetupBusy &&
            !fullBackupBusy && pendingConfirm == null && pendingDanger == null &&
            pendingDistroAction == null && pendingBackupImportName == null && pendingPermission == null
        val action = launchPolicy.next(launchReady && engineStatus == EngineStatus.Ready, foreground, idle)
        if (action != LaunchPolicy.Action.WAIT) pendingMobileStart = false
        when (action) {
            LaunchPolicy.Action.OPEN -> {
                if (startupMode == StartMode.MOBILE && !canOpenMobile()) return
                autoOpening = true
                launchPrefs.edit { putBoolean("opening",true) }
                if (startupMode == StartMode.MOBILE) {
                    openMobile()
                    return
                }
                openPreferredDesktop()
            }
            LaunchPolicy.Action.RECOVER -> {
                launchPrefs.edit { remove("opening") }
                appendSystem(if (startupMode == StartMode.MOBILE)
                    "El inicio anterior de Móvil se interrumpió. Escribe movil para volver a intentarlo."
                else "El inicio anterior de Xfce se interrumpió. Escribe xfce para volver a intentarlo.")
            }
            else -> Unit
        }
    }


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
    private var predictedGhost: AppGhost.Ghost? = null
    private var predictedGhostFor: String = ""
 /** app aceptada con Tab/deslizar; Intro la abre mientras el texto no se edite. */
 /** avisos hápticos para la UI (la vista los ejecuta con performHapticFeedback). Nunca bloquea. */
    val hapticEvents = kotlinx.coroutines.flow.MutableSharedFlow<org.nivoshell.penguinshell.core.HapticPolicy.Kind>(
        extraBufferCapacity = 8, onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    private val edgeGate = org.nivoshell.penguinshell.core.HapticPolicy.EdgeGate()
    private fun buzz(kind: org.nivoshell.penguinshell.core.HapticPolicy.Kind) {
        if (_settings.value.haptic) hapticEvents.tryEmit(kind)
    }
 /** Historial: el tope se avisa una sola vez hasta que el cursor se mueva (vibración). */
    private fun historyFeedback(kind: org.nivoshell.penguinshell.core.HapticPolicy.Kind) {
        if (!edgeGate.pass(kind)) return
        buzz(kind)
    }
 /** mantener pulsado ~2,8 s limpia la pantalla (nunca en pantalla completa). */
    fun holdClear() {
        if (vtScreen != null) return
        clearScreen()
        buzz(org.nivoshell.penguinshell.core.HapticPolicy.Kind.Execute)
    }
    private var acceptedApp: AcceptSuggestion.Mark? = null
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
    var swipeSpeed by mutableStateOf(org.nivoshell.penguinshell.ui.components.SwipeSpeed.fromId(uiPrefs.swipeSpeed))
        private set

    fun chooseSwipeSpeed(next: org.nivoshell.penguinshell.ui.components.SwipeSpeed) {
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
 /** orden de Linux que esperaba al alta; se ejecuta sola al terminar. Nunca la contraseña. */
    private var pendingLinuxCommand: String? = null
    private var afterSetup = false
    var installingDesktop by mutableStateOf(false)
        private set
    // Installation uses the terminal temporarily. Home may change the destination
    // while Debian is being prepared, without cancelling the installation.
    private var showDesktopAfterInstall = false
    private var beforeInstallDraft: TextFieldValue? = null
    var desktopVisible by mutableStateOf(false)
        private set
    var confirmStop by mutableStateOf(false)
    var desktopSession by mutableStateOf<ShellSession?>(null)
        private set
    var desktopError by mutableStateOf<String?>(null)
        private set

    // Keep an allowlisted action through extraction and the account wizard. Take it
    // exactly once on the first frame, even when the viewer gets recreated.
    private var desktopTarget: String? = null
    private var desktopOpening by mutableStateOf(false)

    fun onDesktopConnected(session: ShellSession) {
        if (!desktopVisible || confirmStop || session !== desktopSession || !session.isRunning.value) return
        finishAutoLaunch()
        val target = desktopTarget ?: return
        desktopTarget = null
        session.write(target + "\n")
    }

    fun stopDesktop(session: ShellSession) {
        if (session !== desktopSession || !session.isRunning.value) return
        desktopTarget = null
        session.write("quit\n")
        // A confirmed shutdown must still finish after returning to the launcher.
        viewModelScope.launch {
            kotlinx.coroutines.delay(7000)
            if (desktopSession === session && session.isRunning.value) session.close()
        }
    }

    fun hideDesktop() {
        finishAutoLaunch()
        desktopTarget = null
        desktopVisible = false
        confirmStop = false
    }

    internal var workPage by mutableStateOf<WorkPage?>(null)
        private set

    internal fun canOpenWork(): Boolean = !desktopVisible && !linuxPassword &&
        linux?.passwordMode != true && pendingConfirm == null && pendingDanger == null &&
        pendingBackupImportName == null && linuxSetupUser == null && pendingDistroAction == null &&
        !confirmRestart && vtScreen == null && !installingDesktop

    internal fun openWork(page: WorkPage = WorkPage.Apps) {
        if (!canOpenWork()) return
        launchPolicy.cancel()
        workPage = page
    }

    internal fun dismissWork() { workPage = null }

    internal fun openWorkProgram(item: WorkLinux, fromDesktop: Boolean): String? {
        if (fromDesktop) {
            val session = desktopSession
            if (!desktopVisible || confirmStop || session == null || !session.isRunning.value)
                return "La sesión de Xfce ha terminado."
            session.write(item.target + "\n")
        } else {
            if (!canOpenWork() || !canRouteDesktop() || desktopOpening || running || fullBackupBusy)
                return "Termina la operación en curso antes de abrir Xfce."
            closePanels()
            launchPolicy.cancel()
            launchDesktop(false, item.target)
        }
        return null
    }

    var requestApps by mutableStateOf(false)
    fun openApps() {
        launchPolicy.cancel()
        requestApps = true
        screen = Screen.Settings
    }

    fun openHomeFolder() {
        if (linux != null || pendingConfirm != null || linuxSetupUser != null || running || fullBackupBusy) return
        launchPolicy.cancel()
        launchDesktop(false, "files")
    }

    fun openDesktop(stop: Boolean = false) {
        launchPolicy.cancel()
        launchDesktop(stop, null)
    }

    private fun openPreferredDesktop() {
        runCatching { openDesktop() }.onFailure {
            hideDesktop()
            desktopRequestError("No se pudo abrir Xfce. Puedes volver a intentarlo desde la terminal.")
        }
    }

    private fun desktopRequestError(message: String) {
        // The terminal's status output is not visible from the mobile surface.
        if (mobileVisible) {
            android.widget.Toast.makeText(getApplication<Application>(), message, android.widget.Toast.LENGTH_LONG).show()
        } else appendError(message)
    }

    private fun launchDesktop(stop: Boolean, target: String?) {
        if (desktopVisible || installingDesktop || desktopOpening) return
        if (fullBackupBusy) {
            finishAutoLaunch()
            desktopRequestError("Espera a que termine la copia de Debian antes de abrir Xfce.")
            return
        }
        val provider = AppDependencies.linuxProvider
        if (stop && provider.currentDesktop() == null) {
            appendSystem("El escritorio está apagado.")
            return
        }
        desktopTarget = if (stop) null else target
        if (!provider.desktopInstalled()) {
            if (linux != null) { finishAutoLaunch(); desktopTarget = null; desktopRequestError("Hay otra operación de Linux en curso."); return }
            val session = runCatching { provider.installDistro("debian") }.getOrNull()
            if (session == null || linux != null) {
                finishAutoLaunch()
                desktopTarget = null
                desktopRequestError("No se pudo iniciar la preparación de Debian. Comprueba el espacio libre.")
                return
            }
            beforeInstallDraft = input.takeIf { it.text.isNotEmpty() }
            showDesktopAfterInstall = true
            installingDesktop = true
            openLinux(session)
            return
        }
        if (maybeOpenLinuxSetup()) { afterSetup = true; return }
        desktopError = null
        confirmStop = stop
        desktopVisible = true
        desktopOpening = true
        viewModelScope.launch {
            val session = try {
                withContext(Dispatchers.IO) { runCatching {
                    if (stop) provider.currentDesktop() else provider.openDesktop()
                }.getOrNull() }
            } finally { desktopOpening = false }
            if (session == null) {
                desktopTarget = null
                finishAutoLaunch()
                if (stop) { hideDesktop(); return@launch }
                desktopError = "No se pudo iniciar Xfce. Comprueba que Debian esté disponible y libre de otras tareas."
                return@launch
            }
            if (desktopSession === session) return@launch
            desktopSession = session
            session.isRunning.first { !it }
            if (desktopSession === session) {
                    finishAutoLaunch()
                    desktopSession = null
                    desktopTarget = null
                    val reason = withContext(Dispatchers.IO) {
                        val dir = java.io.File(getApplication<Application>().filesDir, "desk")
                        fun present(n: String) = java.nio.file.Files.isRegularFile(java.io.File(dir, n).toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        when {
                            present("complete") -> null
                            present("stage-shell") -> "Xfce no pudo abrir el gestor de ventanas."
                            present("stage-display") -> "No se pudo crear la pantalla local."
                            present("stage-bus") -> "Debian no pudo abrir su sesión D-Bus."
                            else -> "Se ha interrumpido la sesión de Xfce."
                        }
                    }
                    if (desktopSession == null) {
                        confirmStop = false
                        if (reason == null) hideDesktop() else {
                            desktopError = reason
                            if (!desktopVisible) appendError(reason)
                        }
                    }
            }
        }
    }

 /** Abre el asistente si LÓGICA marca [LinuxProvider.needsFirstBootPassword]. */
    fun openLinuxSetup() {
        linuxSetupUser = org.nivoshell.penguinshell.ui.linux.LinuxUserName.sanitize(_settings.value.user)
        linuxSetupMessage = null
    }

 /** true si el asistente está (o acaba de quedar) a la vista: no se abre la sesión todavía. */
    private fun maybeOpenLinuxSetup(): Boolean {
        if (linuxSetupUser != null || linuxSetupBusy) return true
 // LÓGICA decide; si el alta falló hay que volver a pedir la contraseña.
        val needed = runCatching { AppDependencies.linuxProvider.needsFirstBootPassword }.getOrDefault(false)
        if (!needed) return false
        openLinuxSetup()
        return true
    }

    fun cancelLinuxSetup() {
        if (linuxSetupBusy) return
        finishAutoLaunch()
        launchPolicy.cancel()
        pendingLinuxCommand = null
        afterSetup = false
        desktopTarget = null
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
        password: org.nivoshell.penguinshell.ui.linux.SecretSource,
        confirm: org.nivoshell.penguinshell.ui.linux.SecretSource,
    ) {
        if (linuxSetupBusy || linuxSetupUser == null) return
        if (!org.nivoshell.penguinshell.ui.linux.UsernameRule.isValid(username)) {
            linuxSetupMessage = org.nivoshell.penguinshell.ui.linux.UsernameRule.message(username)
                ?: "Nombre de usuario no válido."
            return
        }
        linuxSetupUser = username
 // sin recorte silencioso (read() corta en MAX_CHARS); demasiado larga = aviso.
        if (org.nivoshell.penguinshell.ui.linux.SecretInput.tooLong(password) ||
            org.nivoshell.penguinshell.ui.linux.SecretInput.tooLong(confirm)
        ) {
            password.clear()
            confirm.clear()
            linuxSetupMessage = org.nivoshell.penguinshell.ui.linux.PasswordSetupRules.message(
                org.nivoshell.penguinshell.ui.linux.PasswordSetupRules.Result.TOO_LONG,
            )
            return
        }
        val pw = org.nivoshell.penguinshell.ui.linux.SecretInput.read(password)
        val again = org.nivoshell.penguinshell.ui.linux.SecretInput.read(confirm)
        password.clear()
        confirm.clear()
        val result = org.nivoshell.penguinshell.ui.linux.PasswordSetupRules.validate(
            java.nio.CharBuffer.wrap(pw), java.nio.CharBuffer.wrap(again),
        )
        org.nivoshell.penguinshell.ui.linux.SecretInput.wipe(again)
        if (result != org.nivoshell.penguinshell.ui.linux.PasswordSetupRules.Result.OK) {
            org.nivoshell.penguinshell.ui.linux.SecretInput.wipe(pw)
            linuxSetupMessage = org.nivoshell.penguinshell.ui.linux.PasswordSetupRules.message(result)
            return
        }
        linuxSetupBusy = true
        linuxSetupMessage = "Creando cuenta…"
 // nada de lo que pase tras el alta tumba el proceso; el error va al terminal.
        viewModelScope.launch(org.nivoshell.penguinshell.core.LinuxErrors.handler { appendError(it) }) {
            val ok = try {
                withContext(Dispatchers.Default) { runCatching { deliverFirstBootPassword(pw) }.getOrDefault(false) }
            } finally {
                org.nivoshell.penguinshell.ui.linux.SecretInput.wipe(pw)
            }
            linuxSetupBusy = false
            if (ok) {
                linuxSetupUser = null
                linuxSetupMessage = null
                if (afterSetup) { afterSetup = false; launchDesktop(false, desktopTarget) }
                pendingLinuxCommand?.let { cmd ->
                    pendingLinuxCommand = null
                    org.nivoshell.penguinshell.core.LinuxErrors.guard({ appendError(it) }) { runInLinuxShell(cmd) }
                }
            } else {
                linuxSetupMessage = "No se pudo crear la cuenta. Inténtalo de nuevo."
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
                val why = result.exceptionOrNull()?.let { org.nivoshell.penguinshell.core.LinuxErrors.describe(it) }
                    ?: runCatching { provider.lastSetupError }.getOrNull()
                if (why != null) viewModelScope.launch(Dispatchers.Main) { appendError("linux: falló la creación del usuario: $why") }
            }
            ok
        } finally {
            org.nivoshell.penguinshell.ui.linux.SecretInput.wipe(pw)
        }
    }

 /** Intro en el campo de contraseña de la sesión (modo oculto). */
    fun submitSecret(src: org.nivoshell.penguinshell.ui.linux.SecretSource) {
        val session = linux
        if (session == null) {
            src.clear()
            return
        }
        if (org.nivoshell.penguinshell.ui.linux.SecretInput.tooLong(src)) {
            appendError("La contraseña es demasiado larga (máximo ${org.nivoshell.penguinshell.ui.linux.SecretInput.MAX_CHARS}). No se ha enviado nada.")
        } else if (org.nivoshell.penguinshell.ui.linux.SecretInput.hasControl(src)) {
            appendError("La contraseña tiene un salto de línea o un carácter de control. No se ha enviado nada.")
        }
        org.nivoshell.penguinshell.ui.linux.SecretInput.submit(src) { chars -> session.sendSecret(chars) }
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

    private var nextId = 0L
    private val historyCursor = org.nivoshell.penguinshell.ui.terminal.HistoryCursor()
 /** un solo historial compartido entre el launcher y la sesión Linux (sin contraseñas). */
    private val sharedHistory = org.nivoshell.penguinshell.ui.linux.DefaultSessionPredictor()
    private val launcherRegistry by lazy { org.nivoshell.penguinshell.core.CommandsBootstrap.appRegistry() }
    private var lastLinuxCwd: String? = null

 // ---- sesión guardada (scrollback acotado + cwd) por si Android mata la app.
 // Solo en noBackupFilesDir, sin órdenes con espacio inicial (ni su salida), atómica y sin seguir enlaces.
 // `history clear` la borra (HistoryClear). La UI llama a [onBackground] al pasar a segundo plano.
    private val snapshotStore by lazy {
        org.nivoshell.penguinshell.core.SessionSnapshotStore(
            java.io.File(getApplication<Application>().noBackupFilesDir, org.nivoshell.penguinshell.core.SessionSnapshotStore.FILE_NAME),
        )
    }
 /** Las líneas con id <= este valor ya no se guardan (tras `history clear` la pantalla sigue, pero no se persiste). */
    @Volatile private var snapshotFloorId = -1L
    private var snapshotRestored = false

    private fun snapshotLines(): List<org.nivoshell.penguinshell.core.SessionSnapshot.Line> =
        lines.toList().filter { it.id > snapshotFloorId }.map {
            org.nivoshell.penguinshell.core.SessionSnapshot.Line(it.kind.name, it.prefix, it.text)
        }

 /** Guarda (o borra, si no hay nada que guardar) la sesión. Hilo principal para leer, E/S fuera. */
    fun saveSessionSnapshot() {
        val snapshot = snapshotLines()
        val cwd = linux?.cwd ?: lastLinuxCwd
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                if (snapshot.isEmpty() && cwd == null) snapshotStore.clear()
                else snapshotStore.save(org.nivoshell.penguinshell.core.SessionSnapshot.Data(cwd, snapshot))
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
    var routeTarget by mutableStateOf(LineRouter.Target.LAUNCHER)
        private set

    private fun isLauncherCommand(name: String): Boolean = name in listOf("debian-ui", "debian-xfce", "xfce") || launcherRegistry.find(name) != null
    private fun hasGuestCommand(name: String): Boolean =
        runCatching { AppDependencies.linuxProvider.hasGuestCommand(name) }.getOrDefault(false)

 /** lo escrito es el nombre exacto de una sola app (sin distinguir mayúsculas). */
    private fun isExactApp(name: String): Boolean =
        runCatching { engine?.appFor(name) }.getOrNull()?.let { org.nivoshell.penguinshell.core.AppMatcher.isExactLabel(name, it) } == true

 /** la palabra solo es orden por estar en el PATH de la distro (no del launcher ni típica de Linux). */
    private fun isGuestOnlyCommand(word: String): Boolean =
        !isLauncherCommand(word) && !LineRouter.isCommonName(word) &&
            word !in AppGhost.BASH_BUILTINS &&
            (hasGuestCommand(word) || hasGuestCommand(word.lowercase()))

 /** la palabra es una orden real fuera del motor: del launcher (UI), del PATH de Linux o típica de Linux. */
    private fun isExternalCommand(word: String): Boolean =
        isLauncherCommand(word) || LineRouter.isLinuxName(word, ::hasGuestCommand)

 /**
 * app predicha en gris en la línea. Solo con la línea en manos del launcher (sin Linux,
 * o bash libre/arrancando, nunca con contraseña, pantalla completa ni confirmación pendiente).
 */
    private fun appGhost(text: String): AppGhost.Ghost? {
        if (text.isBlank() || pendingConfirm != null || search != null) return null
        if (linux != null && !localLine()) return null
        if (linuxShellState().root) return null
        val eng = engine ?: return null
        return runCatching { eng.predictApp(text, ::isExternalCommand, ::isGuestOnlyCommand) }.getOrNull()
    }

    private fun computeRouteTarget(text: String): LineRouter.Target {
        if (StartMode.isMobileCommand(text) && mobilePrompt()) {
            return LineRouter.Target.LAUNCHER
        }
        if (linux != null) {
            return if (org.nivoshell.penguinshell.ui.terminal.InputRoute.isLauncherControlInSession(text)) {
                LineRouter.Target.LAUNCHER
            } else {
                LineRouter.Target.LINUX
            }
        }
        if (text.isBlank()) return LineRouter.Target.LAUNCHER
        return org.nivoshell.penguinshell.ui.terminal.InputRoute.route(text, ::isLauncherCommand, ::hasGuestCommand, org.nivoshell.penguinshell.core.RealLinux.ACTIVE).target
    }
    private var consecutiveFailures = 0
    private val execMutex = Mutex()
    private var currentJob: Job? = null
    private var engineJobs = mutableListOf<Job>()

    init {
 // `history clear` borra también el predictor, la sesión guardada y el cwd guardado.
        org.nivoshell.penguinshell.core.HistoryClear.set("predictor") { sharedHistory.clear() }
        org.nivoshell.penguinshell.core.HistoryClear.set("session") {
            snapshotFloorId = nextId - 1
            lastLinuxCwd = null
            snapshotStore.clear()
            if (!snapshotStore.lastWriteOk) error("no se borró la sesión guardada")
        }
        org.nivoshell.penguinshell.core.HistoryClear.set("cwd") {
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
            org.nivoshell.penguinshell.core.CommandExtensions.attach(getApplication())
            if (tabsEnabled()) launch { runCatching { keepSshConfig() } }
            if (org.nivoshell.penguinshell.core.RealLinux.ACTIVE) launch(Dispatchers.Main) { runCatching { watchLongCommands() } }
 // avisos de arranque y parada de Linux bajo demanda.
            val events = runCatching { AppDependencies.linuxProvider.events }.getOrNull() ?: return@launch
            withContext(Dispatchers.Main) {
                events.collect { ev -> onLinuxEvent(ev) }
            }
        }
 // TAB (bash libre: consulta oculta; parado: Kotlin, sin arrancar nada).
        AppDependencies.completionSource = org.nivoshell.penguinshell.ui.terminal.BashTabSource(
            base = org.nivoshell.penguinshell.core.LauncherCompletionSource(
                engine = { engine },
                isLauncherCommand = ::isLauncherCommand,
                launcherNames = { launcherRegistry.names() },
                provider = { AppDependencies.linuxProvider },
                startLinux = { if (linux == null) runInLinuxShell("") },
            ),
            provider = { AppDependencies.linuxProvider },
            isLauncherCommand = ::isLauncherCommand,
            desktopEnabled = ::canRouteDesktop,
            firstWordExtras = { launcherRegistry.names().toList() + (runCatching { engine?.appLabels() }.getOrNull() ?: emptyList()) },
        )
        observeInput()
        if (guard.previousStartCrashed()) {
            launchPolicy.cancel()
            pendingMobileStart = false
            engineStatus = EngineStatus.Failed("La terminal no terminó bien su último arranque.")
 // Aun en modo seguro cargamos los ajustes (son ligeros) para tema y prompt.
            viewModelScope.launch { loadSettingsOnly() }
        } else {
            startEngine()
        }
    }

    /** Una respuesta completa para una sola edición. Evita mezclar datos de dos consultas. */
    private class InputPreview(
        val text: String,
        val target: LineRouter.Target,
        val suggestions: List<String> = emptyList(),
        val prediction: String? = null,
        val ghost: AppGhost.Ghost? = null,
    )

    private fun observeInput() {
        viewModelScope.launch {
            snapshotFlow { input.text }
                .combine(settings.map { it.showHint }.distinctUntilChanged()) { text, enabled -> text to enabled }
                .debounce(60)
                .mapLatest { (text, enabled) -> previewInput(text, enabled) }
                .collect { preview ->
                    // La aceptación explícita con Tab sigue teniendo prioridad tras recalcular.
                    val current = input.text
                    if (preview.text != current) return@collect
                    suggestions = Suggestions(preview.suggestions)
                    prediction = preview.prediction
                    predictionFor = current
                    routeTarget = preview.target
                    val accepted = acceptedApp
                    if (accepted != null && AcceptSuggestion.holds(accepted, current)) {
                        predictedGhost = accepted.ghost
                    } else {
                        acceptedApp = null
                        predictedGhost = preview.ghost
                    }
                    predictedGhostFor = current
                }
        }
    }

    private suspend fun previewInput(text: String, enabled: Boolean): InputPreview {
        // Desactivar las pistas conserva el destino de Intro y el completado explícito.
        if (!enabled) return withContext(Dispatchers.Default) {
            InputPreview(text, computeRouteTarget(text))
        }
        val session = linux
        if (StartMode.isMobileCommand(text) && mobilePrompt()) {
            return InputPreview(text, LineRouter.Target.LAUNCHER)
        }
        val hint = DesktopCommand.predict(text)
        if (hint != null && canRouteDesktop()) {
            return InputPreview(text, LineRouter.Target.LAUNCHER, listOf(hint), hint)
        }
        // Una sola ida al trabajador por edición. Ninguna búsqueda de paquetes o de
        // historial debe bloquear el hilo que está atendiendo la pulsación siguiente.
        return withContext(Dispatchers.Default) {
            val ghost = appGhost(text)
            val ghostLine = ghost?.takeIf { it.suffix.isNotEmpty() }?.let { text + it.suffix }
            val target = if (ghost != null) LineRouter.Target.APP else computeRouteTarget(text)
            if (session != null) {
                val line = ghostLine ?: runCatching { session.predict(text) }.getOrNull()?.let { text + it }
                InputPreview(text, target, prediction = line, ghost = ghost)
            } else {
                InputPreview(text, target, safeSuggest(text), ghostLine ?: safePredict(text), ghost)
            }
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
                    if (maxLines != it.scrollback) { maxLines = it.scrollback; trim() }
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
        mobileHome = false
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
                    org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.columns.collect { cols ->
                        runCatching { eng.setColumns(cols) }
                    }
                }
 // la rejilla real también para el PRÓXIMO proot (nace con ella, no 80×24).
                engineJobs += viewModelScope.launch {
                    kotlinx.coroutines.flow.combine(
                        org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.columns,
                        org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.rows,
                    ) { c, r -> c to r }
 // ~100 ms de debounce para no mandar un TIOCSWINSZ por frame al girar o al abrir el teclado.
                        .let { @OptIn(kotlinx.coroutines.FlowPreview::class) it.debounce(org.nivoshell.penguinshell.ui.terminal.TerminalGrid.RESIZE_DEBOUNCE_MS) }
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
                // Defer a pending Debian account until Linux is requested. The
                // desktop path below already checks it, including on cold start.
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
                launchReady = true
                tryPreferredStart()
            }.onFailure { t ->
                launchPolicy.cancel()
                pendingMobileStart = false
                guard.markStarted()
                engineStatus = EngineStatus.Failed("No se pudo arrancar el motor (${t.javaClass.simpleName}).")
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
        if (!org.nivoshell.penguinshell.core.NameRules.isValid(u) ||
            !org.nivoshell.penguinshell.core.NameRules.isValid(h)
        ) return
        updateSettings { it.copy(user = u, host = h) }
    }

 /** Al volver a primer plano: recargar la lista de apps (sin permisos ni receivers nuevos). */
    fun onResume() {
        runCatching { engine?.invalidateApps() }
    }

 /** primer/segundo plano para el reposo de pestañas (ON_START / ON_STOP). */
    fun onForeground(on: Boolean) {
        foreground = on
        tabs.onForeground(on)
        if (on && launchReady) tryPreferredStart()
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

    // Only the editor can deliver a final composing update after a switch.
    // Programmatic changes (e.g. the Tab completion host) use onInputChange.
    internal fun onEditorChange(value: TextFieldValue) {
        val mobile = mobileVisible
        val desktop = desktopVisible
        if (!HomeNavigation.acceptsEditorChange(input.text, value.text, mobile, desktop)) return
        if (mobile || desktop) {
            // Bash may already be busy. Never forward a blur callback to a PTY.
            if (input.composition != null && value.composition == null) input = input.copy(composition = null)
        } else {
            onInputChange(value)
        }
    }

    fun onInputChange(value: TextFieldValue) {
        if (value.text.isNotEmpty()) launchPolicy.cancel()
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
        if (!AcceptSuggestion.holds(acceptedApp, value.text)) {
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
        lastSessionInput = android.os.SystemClock.elapsedRealtime()
        val session = linux ?: return
        if (s.isEmpty()) return
        val out = org.nivoshell.penguinshell.ui.linux.RawKeys.resolve(s, ctrlArmed)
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
    val tabs = org.nivoshell.penguinshell.ui.tabs.TabsController(viewModelScope, { AppDependencies.linuxProvider }, ::buzz)

 /** Solo la versión full (con Linux) enseña «+» en la fila de teclas. */
    fun tabsEnabled(): Boolean = AppDependencies.linuxProvider !== org.nivoshell.penguinshell.api.NoLinuxProvider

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
        if (session != null && org.nivoshell.penguinshell.ui.linux.LocalLine.ctrlGoesToPty(c, localLine(), input.text.isEmpty())) {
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
                if (!AcceptSuggestion.holds(acceptedApp, a.line.text)) {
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
        acceptedApp = AcceptSuggestion.retain(acceptedApp, text, fromAcceptFill = false)
        input = TextFieldValue(text, TextRange(text.length))
    }

    fun historyPrev() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.UP); return }
        val h = safeHistory()
        historyFeedback(org.nivoshell.penguinshell.core.HapticPolicy.historyKind(true, historyCursor.index, h.size))
        historyCursor.prev(h, input.text)?.let { setInput(it) }
    }

    fun historyNext() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.DOWN); return }
        if (historyCursor.index == -1) { historyFeedback(org.nivoshell.penguinshell.core.HapticPolicy.Kind.HistoryEdge); return }
        historyFeedback(org.nivoshell.penguinshell.core.HapticPolicy.Kind.HistoryStep)
        historyCursor.next(safeHistory())?.let { setInput(it) }
    }

    fun repeatLast() {
        if (linux != null && !localLine()) return
        safeHistory().lastOrNull()?.let { submit(it) }
    }

 /** TAB: aplica la única sugerencia, el prefijo común más largo o la primera. */
    fun applyTab() {
        if (linux != null && !localLine()) { sendToSession(SessionKeys.TAB); return }
        val list = if (settings.value.showHint && predictionFor == input.text && suggestions.items.isNotEmpty())
            suggestions.items else safeComplete(input.text)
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
    }

    private fun currentToken(text: String): String {
        val i = text.lastIndexOf(' ')
        return if (i < 0) text else text.substring(i + 1)
    }

    fun cancelRunning() {
        currentJob?.cancel()
    }

 /** punto único del clear (Mutex + 300 ms). Nunca manda nada a bash. */
    private val clearGate = org.nivoshell.penguinshell.core.ClearGate()

    fun clearScreen() {
        clearGate.request { lines.clear(); maxLineChars = 0 }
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

    private fun linuxShellState(): org.nivoshell.penguinshell.api.LinuxShellState =
        runCatching { AppDependencies.linuxProvider.shellState.value }.getOrDefault(org.nivoshell.penguinshell.api.LinuxShellState())

    private fun linuxFree(): Boolean = linuxShellState().phase == org.nivoshell.penguinshell.api.LinuxPhase.FREE

 /** bash libre o arrancando: la línea es solo local, nada suelto llega a readline. */
    private fun localLine(): Boolean = org.nivoshell.penguinshell.ui.linux.LocalLine.owns(
        linux != null, linuxShellState().phase, vtScreen != null, linux?.passwordMode == true,
    )

 /** la línea espera una orden (prompt libre), para el toque derecho. */
    fun awaitingCommandPrompt(): Boolean =
        pendingConfirm == null && search == null && (linux == null || localLine())

 // ---------------------------------------------------------------- ejecución

    fun promptString(p: PromptInfo = prompt): String {
        val st = linuxShellState()
        val active = linuxActive && when (st.phase) {
            LinuxPhase.FREE, LinuxPhase.BUSY, LinuxPhase.STOPPING -> true
            else -> false
        }
        val inputs = UnifiedPrompt.Inputs(
            st.user ?: p.user, p.host, linuxOn = active,
            cwd = st.cwd ?: p.cwd, root = active && st.root,
            compact = _settings.value.promptStyle == "corto",
        )
        return UnifiedPrompt.format(inputs)
    }

 /** Intro en la línea de órdenes (teclado, IME o fila extra): a la sesión Linux si hay una abierta. */
    fun onEnter() {
        val session = linux
        if (session != null && vtScreen != null) {
 // pantalla completa: Intro crudo (CR), sin historial ni predicción.
            val pending = input.text
            if (pending.isNotEmpty()) setInput("")
            lastSessionInput = android.os.SystemClock.elapsedRealtime()
            session.send(pending + "\r")
            return
        }
        if (session != null) {
            val pending = input.text
 // con bash libre (marca válida) la línea pasa por el reparto.
 // arrancando, también por el reparto: las de Linux van a la cola del controlador.
            if (!session.passwordMode && (linuxFree() || linuxShellState().phase == org.nivoshell.penguinshell.api.LinuxPhase.STARTING)) {
                submit(pending)
                return
            }
            if (!session.passwordMode && org.nivoshell.penguinshell.ui.terminal.InputRoute.isLauncherControlInSession(pending)) {
                submit(pending)
                return
            }
            if (!session.passwordMode) {
                val reason = org.nivoshell.penguinshell.ui.linux.CommandGuard.reason(pending, hiddenOrRaw = false, history = safeHistory())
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
        lastSessionInput = android.os.SystemClock.elapsedRealtime()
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
        if (session != null && phase != org.nivoshell.penguinshell.api.LinuxPhase.STARTING &&
            phase != org.nivoshell.penguinshell.api.LinuxPhase.STOPPED) {
            val echo = runCatching { AppDependencies.linuxProvider.echoEnabled() }.getOrNull()
            if (phase == org.nivoshell.penguinshell.api.LinuxPhase.FREE) {
                sharedHistory.record(line)
                return
            }
            if (!org.nivoshell.penguinshell.core.HistoryRules.echoAllowsRecording(echo)) return
        }
        sharedHistory.record(line)
    }

    private fun openPredictedApp(ghost: AppGhost.Ghost, line: String) {
        buzz(org.nivoshell.penguinshell.core.HapticPolicy.Kind.Execute)
        append(TermLine(nextId++, line, LineKind.Command, promptString()))
        setInput("")
        historyCursor.reset()
        prediction = null
        predictedGhost = null
        predictedGhostFor = ""
        acceptedApp = null
        followTick++
        recordSubmitted(line)
        val err = runCatching { engine?.launchApp(ghost.app.packageName) }.getOrElse { "No se pudo abrir la app." }
        if (err != null) appendError(err)
    }

    private fun canRouteDesktop() = org.nivoshell.penguinshell.BuildConfig.FLAVOR == "full" &&
            pendingConfirm == null && (linux == null || (linuxFree() && linux?.passwordMode == false)) &&
            !linuxShellState().root && vtScreen == null

    fun submit(raw: String = input.text, skipDanger: Boolean = false, skipGhost: Boolean = false) {
        val line = raw.trimEnd()
        // Handle only literal launcher input. Shell programs, password prompts
        // and confirmation responses own their input, including a matching word.
        if (StartMode.isMobileCommand(raw) && mobilePrompt()) {
            if (canOpenMobile()) {
                setInput("")
                historyCursor.reset()
                openMobile()
            } else {
                showToast("Termina la operación en curso antes de abrir Móvil.")
            }
            return
        }
        if (linux == null && tabs.index == 0 && !running && search == null && canOpenWork()) {
            WorkPage.parse(line)?.let { page ->
                setInput("")
                historyCursor.reset()
                openWork(page)
                return
            }
        }
        if (canRouteDesktop()) {
            val action = DesktopCommand.parse(line)
            if (action != null) {
                setInput("")
                historyCursor.reset()
                recordSubmitted(line)
                append(TermLine(nextId++, line, LineKind.Command, promptString()))
                followTick++
                when (action) {
                    "start" -> openDesktop()
                    "stop" -> openDesktop(stop = true)
                    "status" -> appendSystem(if (AppDependencies.linuxProvider.currentDesktop() == null)
                        "Xfce apagado." else "Xfce en ejecución. Escribe xfce para volver.")
                    "help" -> appendSystem(DesktopCommand.help)
                    else -> launchDesktop(false, DesktopCommand.target(action))
                }
                return
            }
        }
        if (pendingConfirm == null && (linux == null || localLine()) && org.nivoshell.penguinshell.core.HistoryExpansion.isRecent(line)) {
            when (val e = org.nivoshell.penguinshell.core.HistoryExpansion.expand(line.trim(), sharedHistory.entries.ifEmpty { safeHistoryFromEngine() })) {
                is org.nivoshell.penguinshell.core.HistoryExpansion.Result.Expanded ->
                    // Se vuelve a pasar por todas las comprobaciones con la orden ya escrita entera.
                    if (!org.nivoshell.penguinshell.core.HistoryExpansion.isRecent(e.line)) { submit(e.line, skipDanger, skipGhost); return }
                is org.nivoshell.penguinshell.core.HistoryExpansion.Result.Fail -> { setInput(""); appendError(e.message); followTick++; return }
                else -> Unit
            }
        }
        if (!skipDanger && pendingConfirm == null && line.isNotBlank()) {
            val reason = org.nivoshell.penguinshell.ui.linux.CommandGuard.reason(line, hiddenOrRaw = false, history = safeHistory())
            if (reason != null) {
                requestDangerConfirmation(line, reason) { submit(line, skipDanger = true) }
                return
            }
        }
 // lo escrito no es una orden real y hay app predicha (la gris): Intro la abre.
 // no recalcular el ghost ni pedir apps en el hilo principal.
        if (settings.value.showHint && !skipGhost && pendingConfirm == null && raw == input.text) {
            when (val action = EnterAppGhost.decide(raw, predictedGhostFor, predictedGhost, EnterAppGhost.mayBeApp(raw, ::isExternalCommand), accepted = acceptedApp.takeIf { AcceptSuggestion.holds(it, input.text) })) {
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
        if (line.isNotBlank()) buzz(org.nivoshell.penguinshell.core.HapticPolicy.Kind.Execute)
        if (line.isBlank() && pendingConfirm == null) return
        if (pendingConfirm == null && tabCommand(line)) return
        if (pendingConfirm == null) {
 // reparto determinista (core.LineRouter.decide).
            if (AppDependencies.linuxProvider === org.nivoshell.penguinshell.api.NoLinuxProvider) {
                org.nivoshell.penguinshell.core.CommandExtensions.attach(getApplication())
            }
            val provider = AppDependencies.linuxProvider
            val st = linuxShellState()
            val route = LineRouter.decide(line, LineRouter.Context(
                ::isLauncherCommand, ::hasGuestCommand, { name -> runCatching { engine?.appFor(name) }.getOrNull() != null },
                org.nivoshell.penguinshell.core.LinuxLauncherHooks.linuxState(provider),
                rootShell = st.root && st.phase == org.nivoshell.penguinshell.api.LinuxPhase.FREE,
                userShell = !st.root && st.phase == org.nivoshell.penguinshell.api.LinuxPhase.FREE && linux != null,
                isExactApp = ::isExactApp,
                realLinux = org.nivoshell.penguinshell.core.RealLinux.ACTIVE,
                launcherAlias = { name -> runCatching { engine?.alias(name) }.getOrNull() },
                looksLikeLauncher = { word -> org.nivoshell.penguinshell.core.RealLinux.looksLike(word, launcherRegistry.names()) },
                linuxRunning = linux != null || st.phase == org.nivoshell.penguinshell.api.LinuxPhase.STARTING ||
                    st.phase == org.nivoshell.penguinshell.api.LinuxPhase.FREE || st.phase == org.nivoshell.penguinshell.api.LinuxPhase.BUSY,
            ))
            when (route.target) {
                LineRouter.Target.LINUX -> {
                    recordSubmitted(line)
                    runInLinuxShell(route.command, route.rootSwitch)
 // Encolada (Linux arrancando): su línea la pinta LinuxEvent.QueuedRun al salir hacia bash.
                    val now = linuxShellState()
                    if (now.phase == org.nivoshell.penguinshell.api.LinuxPhase.STARTING && now.queued > 0)
                        if (lines.getOrNull(echoAt)?.id == echoId) lines.removeAt(echoAt)
                    return
                }
                LineRouter.Target.NO_LINUX -> {
                    recordSubmitted(line)
                    appendError(route.message ?: LineRouter.NOT_AVAILABLE)
                    return
                }
                LineRouter.Target.APP -> {
                    recordSubmitted(line)
                    runLine(route.command, isPermissionRetry = false)
                    return
                }
                else -> Unit
            }
        }
 // `history clear` / `-c` lo atiende CommandEngine (HistoryClear); aquí no se guarda.
        if (org.nivoshell.penguinshell.core.HistoryRules.isClearCommand(line)) sharedHistory.clear() else recordSubmitted(line)
        runLine(line, isPermissionRetry = false)
    }

 /** lanza [command] en el bash persistente sin bloquear el hilo principal. */
    private fun runInLinuxShell(command: String, rootSwitch: Boolean = false) {
 // red de seguridad si el arranque aún no enganchó Linux (o se recreó la Activity).
        val attachError = if (AppDependencies.linuxProvider === org.nivoshell.penguinshell.api.NoLinuxProvider) {
            org.nivoshell.penguinshell.core.CommandExtensions.attach(getApplication())
        } else null
        if (maybeOpenLinuxSetup()) { pendingLinuxCommand = command; return }
        val result = runCatching { AppDependencies.linuxProvider.runInShell(command, rootSwitch) }
        val session = result.getOrNull()
        if (session == null) {
 // aviso claro; nunca «Did you mean …». la excepción real si la hubo.
            val avail = runCatching { AppDependencies.linuxProvider.available() }.getOrDefault(false)
            val installed = avail && runCatching { AppDependencies.linuxProvider.status() }.getOrNull() != null
            appendError(org.nivoshell.penguinshell.core.LinuxErrors.noSession(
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
            appendError("El motor no está disponible. Para salir: 3 dedos quietos o la esquina superior derecha.")
            return
        }
        runEngine(isPermissionRetry, after = {
            promptExit = runCatching { eng.lastExitCode() }.getOrNull()
            onNetCommandCompleted(line)
        }) { eng.execute(line) }
    }

    private fun runEngine(retry: Boolean = false, after: () -> Unit = {}, events: () -> kotlinx.coroutines.flow.Flow<EngineEvent>) {
        currentJob = viewModelScope.launch {
            execMutex.withLock {
                running = true
                currentIsRetry = retry
                try {
                    events().collect { handle(it) }
                    after()
                    consecutiveFailures = 0
                    pendingConfirm = runCatching { engine?.pendingConfirmation() }.getOrNull()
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
                    appendError("theme: tema desconocido '${ev.themeId}'. Temas: ${TerminalThemes.ids.joinToString(", ")}")
                }
            }
            EngineEvent.OpenSettings -> screen = Screen.Settings
            is EngineEvent.OpenManual -> screen = Screen.Manual(ev.topic)
            is EngineEvent.RequestPermission -> onPermissionRequested(ev)
            EngineEvent.CaptureTerminal -> captureTick++
            EngineEvent.PickConfigFile -> pickConfigImport = true
            is EngineEvent.ExportConfigFile -> pendingConfigExport = ev.name to ev.text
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
            is EngineEvent.FindOutput -> findInOutput(ev.query)
            is EngineEvent.CopyOutput -> copyOutput(ev.which)
            is EngineEvent.OpenAdmin -> onAdmin(ev.target)
            EngineEvent.OpenLinux -> openLinuxFromProvider()
        }
    }

 // ---------------------------------------------------------------- administración de sistemas

 /** Última comprobación de cada servidor: al volver al panel se ve enseguida, sin esperar. */
    internal val serverHealth = androidx.compose.runtime.mutableStateMapOf<String, org.nivoshell.penguinshell.sysadmin.NetProbe.Health>()

    private fun onAdmin(target: String) {
        val parts = target.split('\t', limit = 4)
        if (parts[0] != "ir") {
            screen = Screen.Admin(org.nivoshell.penguinshell.ui.sysadmin.AdminTab.of(parts[0]))
            return
        }
        val action = org.nivoshell.penguinshell.sysadmin.ServerAction.of(parts.getOrElse(2) { "" }) ?: return
        viewModelScope.launch {
            val server = withContext(Dispatchers.IO) {
                org.nivoshell.penguinshell.sysadmin.AdminStore.get(getApplication()).state.value.servers.find(parts[1])
            } ?: return@launch
            runOnServer(server, action, parts.getOrElse(3) { "" })
        }
    }

 /** Abre una pestaña de Debian con la acción sobre [server]. Si no se puede, lo explica en la pestaña 1. */
    internal fun runOnServer(
        server: org.nivoshell.penguinshell.sysadmin.Server,
        action: org.nivoshell.penguinshell.sysadmin.ServerAction,
        command: String = "",
    ) {
        viewModelScope.launch {
            val why = withContext(Dispatchers.IO) {
                runCatching {
                    val book = org.nivoshell.penguinshell.sysadmin.AdminStore.get(getApplication()).state.value.servers
                    AppDependencies.linuxProvider.writeSshConfig(org.nivoshell.penguinshell.sysadmin.SshConfig.render(book))
                }.getOrElse { "No se pudo preparar la conexión en Debian." }
            }
            openTerminal()
            val scripts = org.nivoshell.penguinshell.sysadmin.ServerScripts
            val reason = why ?: tabs.newTab(scripts.tab(server, action, command), scripts.title(server, action))
            if (reason != null) {
                if (tabs.index != 0) tabs.select(0)
                appendError(reason)
                followTick++
            }
        }
    }

    /** Abre una pestaña de Debian con `red` y [args]. */
    internal fun runNetTool(args: List<String>) {
        openTerminal()
        val reason = tabs.newTab(org.nivoshell.penguinshell.sysadmin.ServerScripts.net(args), ("red " + args.joinToString(" ")).take(40)) ?: return
        if (tabs.index != 0) tabs.select(0)
        appendError(reason)
        followTick++
    }

 /** Copia privada: Android no enseña el contenido en la vista previa del portapapeles. */
    internal fun copyPrivately(text: String) {
        val done = runCatching {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val clip = android.content.ClipData.newPlainText("Penguin Shell", text)
            clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
            cm.setPrimaryClip(clip)
        }.isSuccess
        android.widget.Toast.makeText(getApplication(), if (done) "Copiado" else "No se pudo copiar", android.widget.Toast.LENGTH_SHORT).show()
    }

 /** Los servidores guardados también valen al escribir `ssh nombre` en Debian: se mantienen al día. */
    private suspend fun keepSshConfig() = withContext(Dispatchers.IO) {
        var first = true
        org.nivoshell.penguinshell.sysadmin.AdminStore.get(getApplication()).state.map { it.servers }.distinctUntilChanged().collect { book ->
            if (!first || book.servers.isNotEmpty()) {
                runCatching { AppDependencies.linuxProvider.writeSshConfig(org.nivoshell.penguinshell.sysadmin.SshConfig.render(book)) }
            }
            first = false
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
        appendError("error interno del motor (${t.javaClass.simpleName}). La terminal sigue en marcha.")
        if (consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
            engineStatus = EngineStatus.Failed("El motor ha fallado $consecutiveFailures veces seguidas.")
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
        val route = org.nivoshell.penguinshell.ui.terminal.InputRoute.route(
            text, ::isLauncherCommand, ::hasGuestCommand, org.nivoshell.penguinshell.core.RealLinux.ACTIVE,
        )
        if (route.target == LineRouter.Target.LINUX && route.command.isNotBlank()) {
            val linuxSuffix = runCatching {
                AppDependencies.linuxProvider.predictor?.predict(route.command, lastLinuxCwd)
            }.getOrNull()?.takeIf { org.nivoshell.penguinshell.ui.linux.CompositeSessionPredictor.isValidSuffix(it) }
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
        val tight = kind == LineKind.Output && lastCommandIsFetch()
        for (i in start until parts.size) {
            newLines += TermLine(nextId++, parts[i], kind, tight = tight)
            if (!wrapLines) widest = maxOf(widest, visibleWidth(parts[i]))
        }
        if (widest != maxLineChars) maxLineChars = widest.coerceAtMost(MAX_LINE_CHARS)
        lines.addAll(newLines)
        trim()
    }

    private fun append(line: TermLine) {
        if (!wrapLines) {
            val w = line.prefix.length + visibleWidth(line.text)
            if (w > maxLineChars) maxLineChars = w.coerceAtMost(MAX_LINE_CHARS)
        }
        lines.add(line)
        trim()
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
    var vtScreen by mutableStateOf<org.nivoshell.penguinshell.ui.linux.VtScreen?>(null, androidx.compose.runtime.neverEqualPolicy())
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
    var linuxStatus by mutableStateOf<org.nivoshell.penguinshell.api.LinuxStatus?>(null)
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
            distros = org.nivoshell.penguinshell.ui.linux.DistroUiModel.from(list)
        }
    }

    var distros by mutableStateOf<List<org.nivoshell.penguinshell.ui.linux.DistroItem>>(emptyList())
        private set
    var pendingDistroAction by mutableStateOf<org.nivoshell.penguinshell.ui.linux.DistroAction?>(null)
        private set


 /** estado de copias de seguridad (export/import único) y diálogos. */
    var distroMessage by mutableStateOf<String?>(null)
        private set
    var pendingFilesExport by mutableStateOf<String?>(null)
        private set
    var filesExportBusy by mutableStateOf(false)
        private set
    var filesExportMessage by mutableStateOf<String?>(null)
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
    var pendingDanger by mutableStateOf<org.nivoshell.penguinshell.ui.linux.DangerPrompt?>(null)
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

    fun onDistroSelected(item: org.nivoshell.penguinshell.ui.linux.DistroItem) {
        when {
            item.active -> distroMessage = "${item.name} ya está en uso."
            item.installed -> pendingDistroAction = org.nivoshell.penguinshell.ui.linux.DistroAction(item, install = false)
            else -> pendingDistroAction = org.nivoshell.penguinshell.ui.linux.DistroAction(item, install = true)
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

    private fun startDistroInstall(item: org.nivoshell.penguinshell.ui.linux.DistroItem) {
        if (maybeOpenLinuxSetup()) return
        viewModelScope.launch {
            linux?.finish()
            val session = withContext(Dispatchers.IO) {
                runCatching { AppDependencies.linuxProvider.installDistro(item.id) }.getOrNull()
            }
            if (session == null) {
                distroMessage = "No se pudo empezar a instalar ${item.name}."
                return@launch
            }
            closePanels()
            openLinux(session)
        }
    }

    private fun switchToDistro(item: org.nivoshell.penguinshell.ui.linux.DistroItem) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { AppDependencies.linuxProvider.switchDistro(item.id) }.getOrDefault(false)
            }
            if (!ok) {
                distroMessage = "No se pudo cambiar a ${item.name}."
                return@launch
            }
            distroMessage = "Ahora usas ${item.name}."
            refreshNet()
        }
    }

    fun requestDangerConfirmation(command: String, reason: String, onConfirm: () -> Unit) {
        pendingDangerAction = onConfirm
        pendingDanger = org.nivoshell.penguinshell.ui.linux.DangerPrompt(command, reason)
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

    var transferLabel by mutableStateOf<String?>(null)
        private set
    var canCancelExport by mutableStateOf(false)
        private set
    private var exportJob: Job? = null
    private var activeExport: ArchiveProgress? = null

    private fun transferPending() = fullBackupBusy || pendingFilesExport != null ||
        pendingBackupExport != null || pickBackupImport || pendingBackupImportUri != null

    fun cancelExport() {
        if (activeExport?.cancel() != true) return
        canCancelExport = false
        transferLabel = "Cancelando exportación…"
        exportJob?.cancel()
    }

    fun requestFilesExport() {
        if (transferPending()) return
        if (linuxStatus?.user == null) {
            filesExportMessage = "Abre Debian y configura tu cuenta antes de exportar archivos."
            return
        }
        filesExportMessage = null
        pendingFilesExport = "PenguinShell-archivos.zip"
    }

    fun onFilesExportDestination(uri: Uri?) {
        if (pendingFilesExport == null) return
        pendingFilesExport = null
        startExport(uri, documents = true)
    }

    fun requestBackupExport() {
        if (transferPending()) return
        fullBackupMessage = null
        pendingBackupExport = "penguinshell-backup.tar.gz"
    }

    fun onBackupExportDestination(uri: Uri?) {
        if (pendingBackupExport == null) return
        pendingBackupExport = null
        startExport(uri, documents = false)
    }

    private fun startExport(uri: Uri?, documents: Boolean) {
        fun message(text: String) {
            if (documents) filesExportMessage = text else fullBackupMessage = text
        }
        if (transferPending()) return
        if (uri == null) return message("Exportación cancelada.")
        if (uri.scheme != "content") return message("Vuelve a elegir el destino en Archivos.")

        val progress = ArchiveProgress()
        activeExport = progress
        fullBackupBusy = true
        filesExportBusy = documents
        canCancelExport = true
        val title = if (documents) "Exportando ZIP" else "Exportando copia"
        transferLabel = "$title…"
        exportJob = viewModelScope.launch {
            var step = ExportStep.PREPARING
            val ticker = launch {
                while (true) {
                    delay(350)
                    if (progress.cancelled) break
                    val size = org.nivoshell.penguinshell.ui.linux.LinuxStatusSummary.formatBytes(progress.bytes)
                    transferLabel = "$title · $size"
                }
            }
            try {
                // Both archive writers check the interrupt flag during directory walks
                // as well as file reads, even when compression buffers all the output.
                val count = kotlinx.coroutines.runInterruptible(Dispatchers.IO) {
                    progress.checkActive()
                    val settings = if (documents) null else launcherSettingsBytes()
                    val resolver = getApplication<android.app.Application>().contentResolver
                    step = ExportStep.DESTINATION
                    val result = resolver.openOutputStream(uri, "wt")?.use { out ->
                        step = ExportStep.ARCHIVE
                        val sink = progress.counting(out)
                        val provider = AppDependencies.linuxProvider
                        val count = if (settings == null) provider.exportUserFiles(sink).getOrThrow()
                        else {
                            provider.exportBackup(sink, settings).getOrThrow()
                            -1
                        }
                        step = ExportStep.DESTINATION
                        count
                    } ?: throw java.io.IOException()
                    if (!progress.finish()) throw java.io.InterruptedIOException()
                    result
                }
                message(when (count) {
                    -1 -> "Copia exportada."
                    0 -> "ZIP creado sin archivos. No hay archivos visibles en tu carpeta personal."
                    1 -> "Se ha exportado un archivo al ZIP."
                    else -> "Se han exportado $count archivos al ZIP."
                })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message(step.failure(e))
            } finally {
                ticker.cancel()
                if (progress.cancelled) message("Exportación cancelada. Descarta el archivo incompleto del destino.")
                canCancelExport = false
                activeExport = null
                transferLabel = null
                filesExportBusy = false
                fullBackupBusy = false
                exportJob = null
            }
        }
    }

    fun requestBackupImport() {
        if (transferPending()) return
        fullBackupMessage = null
        pickBackupImport = true
    }

    fun onBackupImportPicked(uri: Uri?) {
        if (!pickBackupImport) return
        pickBackupImport = false
        if (uri == null || uri.scheme != "content") {
            fullBackupMessage = if (uri == null) "Importación cancelada." else "Elige la copia en Archivos."
            return
        }
        pendingBackupImportUri = uri
        pendingBackupImportName = "archivo seleccionado"
        // A URI may contain provider IDs or account names. Ask only for a display name.
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                val key = android.provider.OpenableColumns.DISPLAY_NAME
                try {
                    getApplication<android.app.Application>().contentResolver
                        .query(uri, arrayOf(key), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndexOrThrow(key)) else null
                        }
                } catch (_: Exception) { null }
            }
            if (uri == pendingBackupImportUri && !name.isNullOrBlank()) {
                pendingBackupImportName = name.substringAfterLast('/').take(100)
                    .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.ifBlank { "archivo seleccionado" }
            }
        }
    }

    fun dismissBackupImport() {
        pendingBackupImportUri = null
        pendingBackupImportName = null
        fullBackupMessage = "Importación cancelada."
    }

    fun confirmBackupImport() {
        if (fullBackupBusy) return
        val uri = pendingBackupImportUri ?: return
        pendingBackupImportUri = null
        pendingBackupImportName = null
        fullBackupBusy = true
        fullBackupMessage = null
        transferLabel = "Comprobando y restaurando la copia…"
        viewModelScope.launch {
            try {
                val bytes = withContext(Dispatchers.IO) {
                    val resolver = getApplication<android.app.Application>().contentResolver
                    resolver.openInputStream(uri)?.use { AppDependencies.linuxProvider.importBackup(it).getOrThrow() }
                        ?: throw java.io.IOException()
                }
                val restored = try {
                    withContext(Dispatchers.Default) { applyLauncherSettings(bytes) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
                fullBackupMessage = if (restored) "Copia importada." else
                    "Debian se ha restaurado, pero no se han aplicado los ajustes del launcher."
                refreshNet()
                maybeOpenLinuxSetup()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fullBackupMessage = "No se pudo completar la importación. Cierra las sesiones de Linux y comprueba la copia y el espacio disponible."
            } finally {
                transferLabel = null
                fullBackupBusy = false
            }
        }
    }

    private fun launcherSettingsBytes(): ByteArray =
        org.nivoshell.penguinshell.data.ConfigParser.render(_settings.value).toByteArray(Charsets.UTF_8)

    private fun applyLauncherSettings(bytes: ByteArray): Boolean {
        // The copy may come from another version. What this one knows is still worth restoring.
        val stored = org.nivoshell.penguinshell.data.ConfigParser.parseStored(bytes) ?: return false
        settingsHolder.value.update { stored.parsed.applyTo(it) }
        return true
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
            if (fresh == null) appendError("No se pudo reiniciar la sesión de Linux") else openLinux(fresh)
        }
    }

 /** `linux` (EngineEvent.OpenLinux): pide la sesión al proveedor fuera del hilo principal. */
    fun openLinuxFromProvider() {
        if (linux != null) {
            appendError("Ya hay una sesión de Linux en marcha.")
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
            appendError("Ya hay una sesión de Linux en marcha.")
            return
        }
        if (!installingDesktop) mobileHome = false
        screen = Screen.Terminal
        search = null
        ctrlArmed = false
        setInput("")
        historyCursor.reset()
        suggestions = Suggestions()
        prediction = null
        linuxPrompt = ""
        val size = kotlinx.coroutines.flow.combine(
            org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.columns,
            org.nivoshell.penguinshell.ui.fastfetch.TerminalMetrics.rows,
        ) { c, r -> c to r }
        val sessionPredictor = runCatching { AppDependencies.linuxProvider.predictor }.getOrNull()
        val controller = LinuxSessionController(session, viewModelScope, size, object : LinuxSessionController.Sink {
            override fun onOutput(chunk: LineChunk) = onLinuxOutput(chunk)
            override fun onEnded(lastLine: String?) = onMain { onLinuxEnded(lastLine) }
            override fun onScreen(screen: org.nivoshell.penguinshell.ui.linux.VtScreen?) = onLinuxScreen(screen)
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
    private fun onLinuxEvent(ev: org.nivoshell.penguinshell.api.LinuxEvent) {
        when (ev) {
            org.nivoshell.penguinshell.api.LinuxEvent.StartingSlow -> Unit
 // la orden encolada sale ahora: su línea con el prompt actual, y luego su salida.
            is org.nivoshell.penguinshell.api.LinuxEvent.QueuedRun -> { append(TermLine(nextId++, ev.command, LineKind.Command, promptString())); followTick++ }
            is org.nivoshell.penguinshell.api.LinuxEvent.Notice -> appendSystem(ev.text)
            is org.nivoshell.penguinshell.api.LinuxEvent.Stopped ->
                org.nivoshell.penguinshell.ui.linux.LinuxNotices.stopNotice(ev.reason == org.nivoshell.penguinshell.api.LinuxStopReason.CRASHED)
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
    private var pendingScreen: org.nivoshell.penguinshell.ui.linux.VtScreen? = null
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

    private fun onLinuxScreen(screen: org.nivoshell.penguinshell.ui.linux.VtScreen?) {
        val now = System.currentTimeMillis()
        var paint: org.nivoshell.penguinshell.ui.linux.VtScreen? = null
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
                if (org.nivoshell.penguinshell.ui.linux.ScreenBurst.flushImmediately(entering)) {
                    flush = true
                } else {
                    screenLastChunkAt = now
                    if (screenFlushJob == null) {
                        screenFirstPendingAt = now
                        screenFlushJob = viewModelScope.launch(Dispatchers.Main) {
                            while (true) {
                                val d = synchronized(screenBurstLock) {
                                    org.nivoshell.penguinshell.ui.linux.ScreenBurst.delayFor(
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

    private fun paintScreen(screen: org.nivoshell.penguinshell.ui.linux.VtScreen?) {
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
                    add += TermLine(nextId++, t, LineKind.Output)
                    if (!wrapLines) widest = maxOf(widest, t.length)
                }
                if (widest != maxLineChars) maxLineChars = widest.coerceAtMost(MAX_LINE_CHARS)
                lines.addAll(add)
                trim()
            }
        }
        linuxPrompt = chunk.current
 // aviso breve, una vez por sesión, si Android bloquea netlink (ip/ss).
        if (org.nivoshell.penguinshell.core.NetlinkHint.shouldShow(
                if (chunk.current.contains(org.nivoshell.penguinshell.core.NetlinkHint.MARKER)) chunk.completed + chunk.current else chunk.completed)) {
            appendSystem(org.nivoshell.penguinshell.core.NetlinkHint.TEXT)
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
        val draft = beforeInstallDraft
        beforeInstallDraft = null
        if (installingDesktop) {
            installingDesktop = false
            if (showDesktopAfterInstall) {
                if (AppDependencies.linuxProvider.desktopInstalled()) launchDesktop(false, desktopTarget)
                else { finishAutoLaunch(); desktopTarget = null; mobileHome = false }
            }
            showDesktopAfterInstall = false
        }
        linuxPassword = false
        linuxPrompt = ""
        ctrlArmed = false
        if (lastLine != null) append(TermLine(nextId++, lastLine, LineKind.Output))
 // con la shell gestionada, el aviso lo da LinuxEvent.Stopped.
        if (runCatching { AppDependencies.linuxProvider.shellState }.getOrNull() === org.nivoshell.penguinshell.api.NO_LINUX_STATE) appendSystem(LINUX_ENDED)
        if (draft == null) setInput("") else input = draft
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
        lastSessionInput = android.os.SystemClock.elapsedRealtime()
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

    suspend fun visibleApps(): List<org.nivoshell.penguinshell.core.AppMatcher.App> {
        val current = engine ?: return emptyList()
        return withContext(Dispatchers.IO) {
            try { current.visibleApps().distinctBy { it.packageName } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { emptyList() }
        }
    }

    // Open by catalog key only. Never feed an app label through Bash.
    internal suspend fun tryLaunchVisibleApp(app: org.nivoshell.penguinshell.core.AppMatcher.App): String? {
        val current = engine ?: return "El launcher todavía se está preparando."
        return withContext(Dispatchers.IO) {
            current.launchApp(app.packageName)?.let { "No se pudo abrir la aplicación." }
        }
    }

    internal suspend fun appShortcuts(key: String): List<Pair<String, String>> {
        val current = engine ?: return emptyList()
        return withContext(Dispatchers.IO) { runCatching { current.appShortcuts(key) }.getOrDefault(emptyList()) }
    }

    internal suspend fun launchShortcut(key: String, id: String): String? {
        val current = engine ?: return "El launcher todavía se está preparando."
        return withContext(Dispatchers.IO) { current.launchShortcut(key, id) }
    }

    private var launchingApp: Job? = null

    fun launchVisibleApp(app: org.nivoshell.penguinshell.core.AppMatcher.App) {
        if (launchingApp?.isActive == true) return
        launchingApp = viewModelScope.launch {
            val error = tryLaunchVisibleApp(app)
            if (error == null) closePanels() else showToast(error)
        }
    }

    fun openPalette(line: TermLine? = null) {
        paletteLine = line
        screen = Screen.Palette
    }

    fun closePanels() {
        paletteLine = null
        screen = Screen.Terminal
    }

 /** Toque en una entrada de la paleta. Solo abrir apps y acciones de la UI actúan sin Intro. */
    fun onPalettePick(e: org.nivoshell.penguinshell.ui.palette.PaletteEntry) {
        val line = paletteLine
        paletteLine = null
        screen = Screen.Terminal
        when (e.kind) {
            org.nivoshell.penguinshell.ui.palette.PaletteKind.CopyLine -> line?.let { if (e.command == "copy-all") copyBlock(it) else copyLine(it) }
            org.nivoshell.penguinshell.ui.palette.PaletteKind.Favorite -> submit(e.command)
            org.nivoshell.penguinshell.ui.palette.PaletteKind.UiAction ->
                if (e.command == "settings") screen = Screen.Settings else { openTerminal(); startSearch() }
            org.nivoshell.penguinshell.ui.palette.PaletteKind.Command -> insertCommand(e.command)
            org.nivoshell.penguinshell.ui.palette.PaletteKind.CommandWithArgs -> insertCommand(e.command + " ")
        }
    }

 /** doble toque en la salida: al final y a seguirlo. No aplica en pantalla completa. */
    fun jumpToEnd() {
        if (vtScreen != null) return
        followTick++
    }

    // ---------------------------------------------------------------- buscar y copiar la salida

    var find by mutableStateOf<org.nivoshell.penguinshell.ui.terminal.FindState?>(null)
        private set
    private var findJob: Job? = null

    /** Abre la barra o cambia el texto; null la cierra. Se busca fuera del hilo principal. */
    fun findInOutput(query: String?) {
        findJob?.cancel()
        if (query == null || vtScreen != null) { find = null; return }
        val old = find
        find = (old ?: org.nivoshell.penguinshell.ui.terminal.FindState()).copy(query = query)
        val snapshot = lines.toList()
        findJob = viewModelScope.launch {
            // Con miles de líneas no se busca en cada letra.
            if (old != null && snapshot.size > 2_000) kotlinx.coroutines.delay(80)
            val hits = withContext(Dispatchers.Default) {
                if (query.isEmpty()) emptyList() else snapshot.filter { it.kind != LineKind.Command && AnsiParser.strip(it.text).contains(query, ignoreCase = true) }.map { it.id }
            }
            // La más reciente primero: es lo que se acaba de ver pasar.
            find = find?.takeIf { it.query == query }?.copy(hits = hits, current = hits.lastIndex)
        }
    }

    fun findStep(older: Boolean) {
        val f = find ?: return
        if (f.hits.isEmpty()) return
        val next = f.current + if (older) -1 else 1
        if (next !in f.hits.indices) buzz(org.nivoshell.penguinshell.core.HapticPolicy.Kind.HistoryEdge)
        find = f.copy(current = Math.floorMod(next, f.hits.size))
    }

    fun copyOutput(which: String) {
        val all = lines.toList()
        val command = { i: Int -> all[i].kind == LineKind.Command }
        copyRange(all, if (which == "todo") all.indices else
            org.nivoshell.penguinshell.core.OutputBlocks.last(all.size, which.toIntOrNull() ?: 1, command) { all[it].text })
    }

    /** Toda la salida de la orden a la que pertenece [line]. */
    private fun copyBlock(line: TermLine) {
        val all = lines.toList()
        copyRange(all, org.nivoshell.penguinshell.core.OutputBlocks.around(all.size, all.indexOfFirst { it.id == line.id }) { all[it].kind == LineKind.Command })
    }

    private fun copyRange(all: List<TermLine>, range: IntRange) {
        val text = range.joinToString("\n") { AnsiParser.strip(all[it].prefix + all[it].text).trimEnd() }.trim('\n')
        if (text.isEmpty()) { showToast("No hay salida que copiar"); return }
        val done = runCatching {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            // Un texto enorme no cabe en el portapapeles de Android: se queda el final, que es lo último que pasó.
            cm.setPrimaryClip(android.content.ClipData.newPlainText("terminal", text.takeLast(MAX_CLIP)))
        }.isSuccess
        val n = text.count { it == '\n' } + 1
        showToast(if (!done) "No se pudo copiar" else if (text.length > MAX_CLIP) "Copiado el final (era muy largo)" else if (n == 1) "Copiada 1 línea" else "Copiadas $n líneas")
    }

    /** Última tecla mandada a un programa en marcha: salir de nano o de una sesión SSH no es «tardar». */
    @Volatile private var lastSessionInput = 0L

    /** Cuánto ha tardado una orden larga de Debian: en gris al terminar, con una vibración breve. */
    private suspend fun watchLongCommands() {
        var since = 0L
        AppDependencies.linuxProvider.shellState.collect { s ->
            when (s.phase) {
                org.nivoshell.penguinshell.api.LinuxPhase.BUSY -> if (since == 0L) since = android.os.SystemClock.elapsedRealtime()
                org.nivoshell.penguinshell.api.LinuxPhase.FREE -> {
                    val took = if (since == 0L) null else org.nivoshell.penguinshell.core.OutputBlocks.duration(android.os.SystemClock.elapsedRealtime() - maxOf(since, lastSessionInput))
                    since = 0L
                    if (took != null && settings.value.showDuration && linux != null) {
                        appendSystem("Ha tardado $took")
                        buzz(org.nivoshell.penguinshell.core.HapticPolicy.Kind.Execute)
                    }
                }
                else -> since = 0L
            }
        }
    }

 /** pegar el portapapeles en la línea de órdenes (inserta; nunca ejecuta). */
    fun pasteIntoLine() {
        if (vtScreen != null || search != null) return
        val raw = runCatching {
            val cm = getApplication<Application>().getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(getApplication())
        }.getOrNull()
        val text = org.nivoshell.penguinshell.core.PasteRules.sanitize(raw) ?: run { showToast(str(R.string.paste_empty)); return }
        val cur = input
        val (t, pos) = org.nivoshell.penguinshell.core.PasteRules.insert(cur.text, cur.selection.start, cur.selection.end, text)
        acceptedApp = AcceptSuggestion.retain(acceptedApp, t, fromAcceptFill = false)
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
        openTerminal()
        setInput(text)
    }

 /**
 * Deslizar → o TAB: escribe la predicción que se ve en gris tras el cursor (estilo fish).
 * Si esa predicción es una app, SOLO rellena el nombre exacto (nunca `open`); la app se abre con Intro.
 * Si no hay predicción, completa como un TAB normal. Nunca ejecuta la orden: eso es Intro.
 */
    fun acceptSuggestion() {
        val hints = settings.value.showHint
        val session = linux
        if (session != null && !localLine()) {
 // con predicción en gris se escribe en la línea local (sin `\t`); si no, Tab al pty.
            val text = input.text
            val shown = prediction?.takeIf { hints && predictionFor == text }?.let { SuggestionView.ghost(text, it) }
            val full = session.acceptOrTab(text, shown)
            if (full != null) setInput(full) else if (text.isNotEmpty()) setInput("")
            return
        }
        val p = prediction.takeIf { hints }
 // aceptar la app sugerida en gris rellena SOLO el nombre; Intro es quien la abre.
        val g = predictedGhost.takeIf { hints }
        if (g != null && predictedGhostFor == input.text && input.text.isNotBlank() && pendingConfirm == null && search == null) {
            val mark = AcceptSuggestion.mark(g)
            predictedGhost = mark.ghost
            predictedGhostFor = mark.line
            val before = input.text
            setInput(mark.line) // tira cualquier marca previa; la nueva se fija después, contra input.text
            acceptedApp = AcceptSuggestion.retain(mark, input.text, fromAcceptFill = true)
            return
        }
        if (p != null && predictionFor == input.text && p.length > input.text.length && p.startsWith(input.text)) {
            val before = input.text
            setInput(p)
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
    fun pickSuggestion(item: org.nivoshell.penguinshell.ui.terminal.SuggestionItem) {
        when (val tap = org.nivoshell.penguinshell.core.GestureMap.onSuggestionTap(item.line)) {
            is org.nivoshell.penguinshell.core.GestureMap.Tap.Run -> submit(tap.line)
            is org.nivoshell.penguinshell.core.GestureMap.Tap.Fill -> applySuggestion(tap.line)
        }
    }



 /** Inserta texto en la línea de órdenes (desde la paleta). */
    fun insertCommand(text: String) {
        openTerminal()
        setInput(text)
    }

    fun runFromPalette(line: String) {
        openTerminal()
        submit(line)
    }

    fun runFavorite(fav: String) {
        submit("open $fav")
    }

 // ---------------------------------------------------------------- `config` con el selector y `screenshot`

    /** Name and text that `config export file` is about to save. */
    var pendingConfigExport by mutableStateOf<Pair<String, String>?>(null)
        private set
    var pickConfigImport by mutableStateOf(false)
        private set
    /** Grows with each `screenshot`. SystemRequests copies the window, because a ViewModel has none. */
    var captureTick by mutableIntStateOf(0)
        private set

    fun onConfigExportDestination(uri: Uri?) {
        val (_, text) = pendingConfigExport ?: return
        pendingConfigExport = null
        if (uri == null) return appendSystem("config export: cancelado.")
        viewModelScope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching { org.nivoshell.penguinshell.data.ConfigIo.write(getApplication(), uri, text) }.isSuccess
            }
            if (done) appendSystem("Configuración guardada.") else appendError("config export: no se pudo guardar el fichero.")
            followTick++
        }
    }

    /** The chosen file is only staged: its changes are listed and wait for Enter. */
    fun onConfigImportPicked(uri: Uri?) {
        if (!pickConfigImport) return
        pickConfigImport = false
        val eng = engine
        if (uri == null || eng == null) return appendSystem("config import: cancelado.")
        runEngine { eng.importConfig(uri) }
        followTick++
    }

    fun saveCapture(bitmap: android.graphics.Bitmap?) {
        if (bitmap == null) return appendError("screenshot: no se pudo copiar la pantalla.")
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) {
                try {
                    runCatching { org.nivoshell.penguinshell.data.ConfigIo.savePicture(getApplication(), bitmap) }.getOrNull()
                } finally {
                    bitmap.recycle()
                }
            }
            if (name != null) appendSystem("Imagen guardada en Imágenes/$name") else appendError("screenshot: no se pudo guardar la imagen.")
            followTick++
        }
    }

    override fun onCleared() {
        tabs.closeAll()
        org.nivoshell.penguinshell.core.HistoryClear.remove("predictor")
        org.nivoshell.penguinshell.core.HistoryClear.remove("session")
        org.nivoshell.penguinshell.core.HistoryClear.remove("cwd")
        linux?.finish()
        super.onCleared()
    }

    /** A real Home press returns to the current preference without submitting a
     * command, killing a session or replaying the cold-start recovery policy. */
    fun onHomePressed() {
        val action = HomeNavigation.resolve(
            startupMode, launchReady && engineStatus == EngineStatus.Ready,
            desktopVisible || desktopOpening || desktopSession?.isRunning?.value == true
        )
        if (action == HomeNavigation.Action.WAIT) return

        launchPolicy.cancel()
        mobileHomeTick++
        dismissWork()
        // Dismiss UI confirmations as Cancel. Never answer a shell prompt.
        dismissRestart()
        dismissDanger()
        dismissDistroAction()
        if (pendingBackupImportName != null) dismissBackupImport()
        requestApps = false
        if (search != null) cancelSearch()
        closePanels()
        ctrlArmed = false
        confirmStop = false
        followTick++

        if (action == HomeNavigation.Action.TERMINAL || action == HomeNavigation.Action.MOBILE) {
            hideDesktop()
            afterSetup = false
            if (linuxSetupUser != null && !linuxSetupBusy) cancelLinuxSetup()
            if (installingDesktop) {
                showDesktopAfterInstall = false
                mobileHome = action == HomeNavigation.Action.MOBILE
                return
            }
            if (action == HomeNavigation.Action.TERMINAL) {
                openTerminal()
            } else {
                // A tab owns its own session. Selecting the primary prompt keeps it alive.
                if (canOpenWork()) tabs.select(0)
                openMobile()
            }
            return
        }

        if (installingDesktop) {
            showDesktopAfterInstall = true
            return
        }
        if (desktopVisible || !canOpenWork() || !canRouteDesktop() || running || transferPending()) return
        if (action == HomeNavigation.Action.SHOW_XFCE) {
            desktopVisible = true
        } else {
            openPreferredDesktop()
        }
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
        const val MAX_CLIP = 200_000
        const val MAX_CONSECUTIVE_FAILURES = 3
        const val LINUX_UNAVAILABLE = "Linux no está disponible en esta versión."
        const val LINUX_ENDED = "[Sesión de Linux terminada]"
    }
}
