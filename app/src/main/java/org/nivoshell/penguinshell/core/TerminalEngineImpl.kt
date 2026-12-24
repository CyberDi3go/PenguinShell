/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import androidx.core.content.edit
import android.content.Context
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.api.EngineEvent
import org.nivoshell.penguinshell.api.PromptInfo
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.api.TerminalEngine
import org.nivoshell.penguinshell.data.ConfigIo
import org.nivoshell.penguinshell.data.SettingsStoreImpl
import org.nivoshell.penguinshell.system.AndroidController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * Implementación del contrato [TerminalEngine] para la UI.
 * Traduce CommandResult → EngineEvent. Trabajo pesado en Default/IO.
 */
class TerminalEngineImpl(
    context: Context,
    private val settingsStore: SettingsStore,
    emergencyExit: EmergencyExit,
) : TerminalEngine {

    private val appContext = context.applicationContext
    private val android = AndroidController(appContext)
    private val registry = CommandsBootstrap.appRegistry()
    private val engine = CommandEngine(registry, android, appContext, emergencyExit, settingsStore)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _prompt = MutableStateFlow(
        PromptInfo(
            user = settingsStore.settings.value.user,
            host = settingsStore.settings.value.host,
            cwd = "~",
        ),
    )
    override val prompt: StateFlow<PromptInfo> = _prompt.asStateFlow()

    init {
        if (RealLinux.ACTIVE) org.nivoshell.penguinshell.ui.AppDependencies.androidCommands = engine::runBridged
        engine.setEnv("USER", settingsStore.settings.value.user)
        engine.setEnv("HOSTNAME", settingsStore.settings.value.host)
 // 1.2.12: precarga en segundo plano (lista de apps e historial) para que la primera
 // tecla no espere al PackageManager. Si falla, se carga como antes al usarla.
        scope.launch { runCatching { engine.warmUp() } }
 // Prompt refleja cambios de SettingsStore (ajustes de la UI).
        scope.launch {
            settingsStore.settings.collect { s ->
                engine.setEnv("USER", s.user)
                engine.setEnv("HOSTNAME", s.host)
                val cur = _prompt.value
                if (cur.user != s.user || cur.host != s.host) {
                    _prompt.value = cur.copy(user = s.user, host = s.host)
                }
            }
        }
    }

    override fun execute(line: String): Flow<EngineEvent> = flow {
        val result = engine.execute(line)
        syncPromptFromEnv()
        emitResult(result)
    }.flowOn(Dispatchers.Default)

    override fun importConfig(uri: android.net.Uri): Flow<EngineEvent> = flow {
        val result = try {
            engine.stageConfig(ConfigIo.read(appContext, uri))
        } catch (e: Exception) {
            CommandResult.error("config import: no se pudo leer el fichero (${e.javaClass.simpleName})")
        }
        emitResult(result)
    }.flowOn(Dispatchers.IO)

    override fun pendingConfirmation(): String? = engine.pendingConfirmation()

    override fun lastExitCode(): Int? = engine.lastExitCode

    override fun startupMessages(): List<EngineEvent> {
        val out = ArrayList<EngineEvent>()
        try {
            (settingsStore as? SettingsStoreImpl)?.consumeStartupWarnings()?.forEach {
                out += EngineEvent.Output(it, isError = true)
            }
            // The desktop edition starts at a bare prompt. Keep configuration warnings above.
            if (org.nivoshell.penguinshell.BuildConfig.FLAVOR != "full") {
                val prefs = appContext.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE)
                if (!prefs.getBoolean(KEY_START_V28, false)) {
                    prefs.edit { putBoolean(KEY_START_V28, true) }
                    GestureMap.LEGEND.forEach { out += EngineEvent.Output(it, isError = false) }
                }
            }
        } catch (_: Exception) {
 // Nunca bloquea el arranque.
        }
        return out
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<EngineEvent>.emitResult(result: CommandResult) {
        when (result.action) {
            CommandResult.Action.CLEAR_SCREEN -> emit(EngineEvent.Clear)
            CommandResult.Action.OPEN_SETTINGS -> emit(EngineEvent.OpenSettings)
            CommandResult.Action.OPEN_MANUAL -> emit(EngineEvent.OpenManual(result.actionArg))
            CommandResult.Action.SET_THEME -> {
                val id = result.actionArg ?: org.nivoshell.penguinshell.ui.theme.TerminalThemes.DEFAULT_ID
                settingsStore.update { it.copy(themeId = id) }
                emit(EngineEvent.SetTheme(id))
            }
            CommandResult.Action.REQUEST_NOTIFICATIONS ->
                emit(EngineEvent.RequestPermission("android.permission.POST_NOTIFICATIONS", result.actionArg))
            CommandResult.Action.CAPTURE_TERMINAL -> emit(EngineEvent.CaptureTerminal)
            CommandResult.Action.OPEN_PALETTE -> emit(EngineEvent.OpenPalette)
            CommandResult.Action.PICK_CONFIG_FILE -> emit(EngineEvent.PickConfigFile)
            CommandResult.Action.OPEN_BTOP -> emit(EngineEvent.OpenBtop)
            CommandResult.Action.OPEN_HTOP -> emit(EngineEvent.OpenHtop)
            CommandResult.Action.OPEN_CMATRIX -> emit(EngineEvent.OpenCmatrix)
            CommandResult.Action.OPEN_SL -> emit(EngineEvent.OpenSl)
            CommandResult.Action.EXPORT_CONFIG_FILE -> result.actionArg?.let {
                emit(EngineEvent.ExportConfigFile(ConfigIo.fileName(), it))
            }
            CommandResult.Action.OPEN_PIPES -> {
                val parts = result.actionArg?.split(",").orEmpty()
                val pipes = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(1, 8) ?: 5
                val style = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 2) ?: 0
                emit(EngineEvent.OpenPipes(pipes = pipes, style = style))
            }
            CommandResult.Action.OPEN_BONSAI -> {
                val parts = result.actionArg?.split(",").orEmpty()
                val live = parts.getOrNull(0)?.toBooleanStrictOrNull() ?: true
                val infinite = parts.getOrNull(1)?.toBooleanStrictOrNull() ?: false
                val blossom = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: false
                emit(EngineEvent.OpenBonsai(live = live, infinite = infinite, blossom = blossom))
            }
            CommandResult.Action.OPEN_TTY_CLOCK -> {
                emit(EngineEvent.OpenTtyClock(color = result.actionArg?.ifBlank { "green" } ?: "green"))
            }
            CommandResult.Action.OPEN_ADMIN -> emit(EngineEvent.OpenAdmin(result.actionArg.orEmpty()))
            CommandResult.Action.FIND_OUTPUT -> emit(EngineEvent.FindOutput(result.actionArg.orEmpty()))
            CommandResult.Action.COPY_OUTPUT -> emit(EngineEvent.CopyOutput(result.actionArg ?: "1"))
            CommandResult.Action.OPEN_LINUX -> emit(EngineEvent.OpenLinux)
            CommandResult.Action.NONE -> Unit
        }
        for (lineOut in result.lines) {
            val isError = lineOut.kind == OutputLine.Kind.STDERR
            emit(EngineEvent.Output(lineOut.text, isError = isError))
        }
    }

    override fun complete(partial: String): List<String> {
        return when (val r = engine.complete(partial)) {
            is CompleteResult.None -> emptyList()
            is CompleteResult.Replace -> {
 // Línea completa si hay varias palabras; si no, palabra suelta.
                val text = r.text.trimEnd()
                listOf(text)
            }
            is CompleteResult.Candidates -> r.names
        }
    }

    override fun suggest(partial: String): List<String> = engine.suggest(partial)

    override fun invalidateApps() = engine.invalidateApps()

    override fun appCount(): Int = engine.appCount()

    override fun predict(partial: String): String? = engine.predict(partial)

    override fun setColumns(columns: Int) { engine.columns = columns }

    override fun history(): List<String> = engine.historySnapshot()

    override fun alias(name: String): String? = engine.alias(name)

    fun manualText(topic: String?): String = ManualTexts.render(registry, topic)

    private fun syncPromptFromEnv() {
        val user = engine.promptUser
        val host = engine.promptHost
        val cur = _prompt.value
        if (cur.user != user || cur.host != host) {
            _prompt.value = cur.copy(user = user, host = host)
            settingsStore.update { it.copy(user = user, host = host) }
        }
    }

    private companion object {
        const val STATE_PREFS = "logic_state"
        const val KEY_LEGEND = "legend_v110_shown"
        const val KEY_START_V28 = "start_hint_v28_shown"
    }

    override fun appFor(name: String): String? = engine.exactApp(name)

    override fun visibleApps() = engine.visibleApps()
    override fun appLabels(): List<String> = engine.appLabels()

    override fun predictApp(text: String, isCommand: (String) -> Boolean, isGuestOnly: (String) -> Boolean): AppGhost.Ghost? =
        engine.predictApp(text, isCommand, isGuestOnly)

    override fun launchApp(key: String): String? = engine.launchApp(key)
    override fun appShortcuts(key: String) = engine.appShortcuts(key)
    override fun launchShortcut(key: String, id: String): String? = engine.launchShortcut(key, id)
}
