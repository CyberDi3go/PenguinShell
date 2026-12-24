/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package org.nivoshell.penguinshell.core

import android.content.Context
import org.nivoshell.penguinshell.api.EmergencyExit
import org.nivoshell.penguinshell.api.SettingsStore
import org.nivoshell.penguinshell.data.LocalStore
import org.nivoshell.penguinshell.system.AndroidController

/**
 * Motor de la terminal: parsea la línea, resuelve el comando y lo ejecuta.
 * No conoce Compose ni Views: solo el registro y el controlador de Android.
 */
class CommandEngine(
    private val registry: CommandRegistry,
    private val android: AndroidController,
    private val appContext: Context,
    private val emergencyExit: EmergencyExit,
    private val settingsStore: SettingsStore? = null,
) {
    private val store = LocalStore.get(appContext)

 /** `config`: diff + confirmación pendiente (null si no hay SettingsStore). */
    val config: ConfigManager? = settingsStore?.let { st ->
        ConfigManager(
            settings = st,
            aliases = { store.aliases() },
            setAlias = { k, v -> store.setAlias(k, v) },
            isBuiltin = { registry.find(it) != null },
            tags = { store.tags() },
            setTag = { g, l -> store.setTagGroup(g, l) },
        )
    }

 /** Texto de la confirmación pendiente, o null. */
    fun pendingConfirmation(): String? =
        config?.pending?.let { "${it.title}: ${it.plan.lines.size} cambios. Pulsa Intro para aplicarlos." }

 /** Valida un archivo de configuración elegido con SAF y deja el diff pendiente de Intro. */
    fun stageConfig(bytes: ByteArray): CommandResult =
        config?.stage(bytes, "el fichero") ?: CommandResult.error("config: los ajustes no están disponibles")
 /** historial persistente privado (sin espacio inicial, sin eco apagado; ver [HistoryRules]). */
    private val history = store.historyStore
    private val env = linkedMapOf(
        "USER" to "user",
        "HOSTNAME" to "android",
        "HOME" to (runCatching { appContext.filesDir.absolutePath }.getOrNull() ?: "~"),
        "SHELL" to "tlsh",
        "TERM" to "xterm-256color",
    )

    val promptUser: String get() = env["USER"] ?: "user"
    val promptHost: String get() = env["HOSTNAME"] ?: "android"

    fun prompt(): String = "$promptUser@$promptHost:~$ "

    fun alias(name: String): String? = try { store.alias(name) } catch (_: Exception) { null }

    fun historySnapshot(): List<String> = history.entries()

    fun setEnv(key: String, value: String) {
        env[key] = value
    }

    fun unsetEnv(key: String) {
        env.remove(key)
    }

    fun getEnv(): Map<String, String> = env.toMap()

    fun execute(raw: String): CommandResult {
        return try {
            executeInner(raw)
        } catch (t: Throwable) {
 // Relanzar fallos intencionados de crash-test; el resto se encapsula.
            if (t is IllegalStateException && t.message == "simulated engine failure") throw t
            CommandResult.error("Algo ha fallado. Prueba otra vez; si se repite, escribe doctor.")
        }
    }

    private fun executeInner(raw: String): CommandResult {
        val line = raw.trim()
 // Confirmación pendiente (config import/reset): Intro en la línea vacía o «config apply»
 // escrito a mano la aplica; cualquier otra orden la cancela antes de ejecutarse.
        val cfg = config
        var cancelled = false
        if (cfg != null && cfg.hasPending) {
            if (line.isEmpty()) return cfg.apply()
            if (!isTypedConfigApply(line)) cancelled = cfg.cancel()
        }
        if (line.isEmpty()) return CommandResult.EMPTY
 // 1.2.9: !!, !n, !-n, !prefijo (como bash). Se guarda en el historial la orden ya expandida.
        val result = when (val h = HistoryExpansion.expand(line, historySnapshot())) {
            is HistoryExpansion.Result.None -> executeLine(raw, line)
            is HistoryExpansion.Result.Fail -> CommandResult.error(h.message)
            is HistoryExpansion.Result.Expanded -> {
                if (HistoryGuard.runsConfigApply(h.line) { store.alias(it) }) {
                    CommandResult.error("config apply: escríbelo a mano para confirmar (no vale desde el historial)")
                } else {
                    val r = executeLine(if (raw.startsWith(" ")) " " + h.line else h.line, h.line)
                    r.copy(lines = listOf(OutputLine(h.line, OutputLine.Kind.INFO)) + r.lines)
                }
            }
        }
        return if (cancelled) {
            result.copy(lines = listOf(OutputLine(ConfigManager.CANCELLED, OutputLine.Kind.INFO)) + result.lines)
        } else result
    }

 /**
 * `history clear` / `history -c`. Borra el historial del launcher (memoria y disco) y
 * ejecuta los borrados registrados en [HistoryClear] (predictor de Linux, sesión guardada con scrollback
 * y cwd…).
 */
    fun clearAllHistory(): CommandResult {
        try { history.clear() } catch (_: Exception) { }
        val failed = HistoryClear.clearAll()
        return if (failed.isEmpty() && history.lastWriteOk) CommandResult.info("Historial borrado (launcher, predictor de Linux y sesión guardada).")
        else CommandResult.error("history: no se pudo borrar todo" + (if (failed.isEmpty()) "" else " (${failed.joinToString()})"))
    }

    private fun isTypedConfigApply(line: String): Boolean {
        val t = Tokenizer.parse(line).tokens
        return t.size == 2 && t[0].equals("config", true) && t[1].equals("apply", true)
    }

    private fun executeLine(raw: String, line: String): CommandResult {

 // una sola puerta. Una línea que empieza por espacio (se mira la CRUDA, antes
 // de recortar) no se guarda en ningún sitio: ni memoria ni disco. Repetida seguida, tampoco
 // (HISTCONTROL=ignoredups). Las vacías, tampoco.
        try { history.append(line.take(LocalStore.MAX_TEXT), raw) } catch (_: Exception) { }

 // 1.3.0: `a; b`, `a && b`, `a || b`. Se guarda la línea entera una vez en el historial.
        when (val ch = Chain.split(line)) {
            is Chain.Result.Fail -> return CommandResult.error(ch.message)
            is Chain.Result.Many -> {
                val aliasOf: (String) -> String? = { try { store.alias(it) } catch (_: Exception) { null } }
                if (ch.segments.size > 1 && ch.segments.any { HistoryGuard.runsConfigApply(it.text, aliasOf) }) {
                    return CommandResult.error("config apply: escríbelo en su propia línea para confirmar")
                }
                return Chain.run(ch.segments) { runSegment(it) }
            }
            is Chain.Result.Single -> Unit
        }
        return runSegment(line)
    }

 /** Una orden (con su posible tubería de filtros). */
    private fun runSegment(raw: String): CommandResult {
 // 1.3.0: $VAR, ${VAR} y $? antes de partir la línea.
        val line = when (val v = VarExpansion.expand(raw) { if (it == "?") lastExit.toString() else env[it] }) {
            is VarExpansion.Result.Fail -> return CommandResult.error(v.message).also { lastExit = it.exitCode }
            is VarExpansion.Result.Ok -> v.line
        }
        if (line != raw && HistoryGuard.runsConfigApply(line) && !HistoryGuard.runsConfigApply(raw)) {
            return CommandResult.error("config apply: escríbelo a mano para confirmar").also { lastExit = it.exitCode }
        }
        return runSegmentInner(line).also { lastExit = it.exitCode }
    }

 /** Código de salida de la última orden (`$?`). */
    @Volatile private var lastExit = 0

 /** el mismo valor que `$?`, para que la UI lo muestre en el prompt si no es 0. */
    val lastExitCode: Int get() = lastExit

    private fun runSegmentInner(line: String): CommandResult {
 // 1.2.11: un alias con tubería (`alias ag='apps | grep'`) se expande antes de partir la línea.
        val piped = AliasPipe.expand(
            line,
            isBuiltin = { registry.find(it) != null },
            resolveAlias = { try { store.alias(it) } catch (_: Exception) { null } },
        ) ?: line
 // 1.2.7: «cmd | grep x | head 5». A la derecha solo filtros internos de texto.
        val stages = Pipeline.split(piped)
        if (stages.size > 1) {
            if (stages.size > Pipeline.MAX_STAGES) return CommandResult.error("pipe: demasiadas etapas")
            if (stages[0].isEmpty()) return CommandResult.error("pipe: falta la orden antes de '|'")
            val filters = stages.drop(1).map {
                when (val p = Pipeline.parseFilter(it)) {
                    is Pipeline.Parsed.Fail -> return CommandResult.error(p.message)
                    is Pipeline.Parsed.Ok -> p.filter
                }
            }
            return Pipeline.apply(runParsed(piped, stages[0]), filters)
        }
        return runParsed(line, line)
    }

    private fun context(columns: Int) = CommandContext(
        android = android,
        registry = registry,
        env = env,
        history = historySnapshot(),
        appContext = appContext,
        emergencyExit = emergencyExit,
        store = store,
        settings = settingsStore,
        config = config,
        columns = columns,
        apps = { apps() },
        allApps = ::allApps,
        launch = ::launchAndRecord,
    )

    /** Una orden pedida desde un programa de Debian: sin alias, historial, variables ni confirmaciones. */
    fun runBridged(args: List<String>): CommandResult {
        val name = args[0]
        // Texto sin partir en columnas: lo normal es que acabe en una tubería.
        val ctx = context(0)
        if (name == "app") {
            val line = args.drop(1).joinToString(" ")
            val label = exactApp(line)?.takeIf { AppMatcher.isExactLabel(line, it) } ?: return CommandResult(exitCode = 127)
            return registry.find("open")!!.execute(listOf(label), ctx)
        }
        val command = registry.find(name) ?: return CommandResult.error("$name: orden no encontrada", 127)
        return ErrorStyle.normalize(name, command.execute(args.drop(1), ctx))
    }

    private fun runParsed(fullLine: String, line: String): CommandResult {
        val parsed = LineParser.parse(
            line,
            isBuiltin = { registry.find(it) != null },
            resolveAlias = { try { store.alias(it) } catch (_: Exception) { null } },
        )
        val ok = when (parsed) {
            is LineParser.Result.Empty -> return CommandResult.EMPTY
            is LineParser.Result.Fail -> return CommandResult.error(parsed.message)
            is LineParser.Result.Ok -> parsed
        }
        val name = ok.name
        val args = ok.args
 // «config apply» solo vale escrito a mano, nunca a través de un alias.
        if (name.equals("config", true) && args.firstOrNull().equals("apply", true) && !isTypedConfigApply(fullLine)) {
            return CommandResult.error("config apply: escríbelo a mano para confirmar (no vale con un alias)")
        }
 // set hostname / set linux idle / which (LÓGICA, core).
        LinuxLauncherHooks.intercept(name, args, settingsStore, env, { registry.find(it) != null }, ::exactApp)
            ?.let { return ErrorStyle.normalize(name, it) }
        val command = registry.find(name)
            ?: return openAppOrFail(line, name)

        val ctx = context(columns)
        return try {
            if (command.name == "history" && args.size == 1 && (args[0] == "-c" || args[0] == "clear")) {
                return clearAllHistory()
            }
 // 1.2.14: errores uniformes «cmd: error» (estilo bash).
            ErrorStyle.normalize(name, command.execute(args, ctx))
        } catch (t: Throwable) {
            if (t is IllegalStateException && t.message == "simulated engine failure") throw t
            CommandResult.error("$name: algo ha fallado. Prueba otra vez; si se repite, escribe doctor.")
        }
    }

 // --- Apps: abrir escribiendo unas letras (nunca por delante de un comando o alias) ---

    private val installed = InstalledApps {
        try {
            android.listApps().mapNotNull { entry ->
                if (entry.packageName == appContext.packageName) null
                else AppMatcher.App(entry.label, entry.packageName)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
    @Volatile private var watching = false

 /** 1.2.12: precarga perezosa fuera del hilo principal (apps y snapshot del historial). */
    fun warmUp() {
 // lista recargada al instalar, quitar o actualizar apps (LauncherApps, sin permisos).
        if (!watching) {
            watching = true
            runCatching { android.watchPackages { invalidateApps() } }
        }
        apps()
        historySnapshot()
    }

 /** La UI lo llama al instalar o desinstalar apps (o al volver al launcher). */
    fun invalidateApps() = installed.invalidate()

 /** Nº de apps con icono en el launcher (sin contar este), para «Packages» de fastfetch. */
    fun appCount(): Int = apps().size

 /** 1.2.13: orden elegido con `set app-sort` (name|recent|frequent). */
    private fun appSort(): String = try { settingsStore?.settings?.value?.appSort ?: "name" } catch (_: Exception) { "name" }

 /** 1.2.13: apps visibles: sin las ocultas y en el orden elegido. */
    private fun apps(currentUsage: Map<String, AppPrefs.Usage>? = null): List<AppMatcher.App> {
        val all = allApps()
        val hidden = try { store.hidden() } catch (_: Exception) { emptySet() }
        val visible = if (hidden.isEmpty()) all else all.filter { it.packageName !in hidden }
        val mode = appSort()
        if (mode == "name") return visible
        val usage = currentUsage ?: try { store.usage() } catch (_: Exception) { emptyMap() }
        return AppPrefs.sort(visible, mode, usage, { it.packageName }, { it.label })
    }

 /** Todas las apps con icono (incluidas las ocultas), sin este launcher. */
    internal fun allApps(): List<AppMatcher.App> = installed.read()

 /**
 * etiqueta de la app que abriría [name] si no es una orden: una única mejor
 * coincidencia (sin espacios, tildes ni mayúsculas), o null si no hay o hay empate.
 */
    fun exactApp(name: String): String? = try {
        if (!AppMatcher.isPlainName(name)) null
        else (AppMatcher.resolve(name, apps()) as? AppMatcher.Match.One)?.app?.label
    } catch (_: Throwable) {
        null
    }

 /**
 * app que se predice en gris para [text] (null si es una orden real). [isCommand] dice
 * si una palabra es una orden de Linux o del launcher (la UI conoce el PATH); aquí se suman
 * las órdenes y alias propios.
 */
    fun predictApp(text: String, isCommand: (String) -> Boolean, isGuestOnly: (String) -> Boolean = { false }): AppGhost.Ghost? = try {
        val aliases = try { store.aliases().keys } catch (_: Exception) { emptySet() }
        val usage = try { store.usage() } catch (_: Exception) { emptyMap() }
        val own = { w: String -> registry.find(w) != null || w in aliases || w.lowercase() in AppMatcher.EMERGENCY }
        AppGhost.predict(
            text, apps(usage), usage,
            isCommand = { w -> own(w) || isCommand(w) },
            isGuestOnly = { w -> !own(w) && !own(w.lowercase()) && isGuestOnly(w) },
        )
    } catch (_: Throwable) {
        null
    }

 /** abre la app por su clave (la de [predictApp]) y anota el uso. null = abierta. */
    fun launchApp(key: String): String? = try {
        when (val r = launchAndRecord(key)) {
            is AndroidController.Result.Ok -> null
            is AndroidController.Result.Err -> r.message
        }
    } catch (_: Throwable) {
        "No se pudo abrir la app."
    }

    fun appShortcuts(key: String): List<Pair<String, String>> =
        android.shortcuts(key).first.orEmpty().map { it.id to it.label }

    fun launchShortcut(key: String, id: String): String? = when (val r = android.startShortcut(key, id)) {
        is AndroidController.Result.Ok -> {
            try { store.recordLaunch(key) } catch (_: Exception) {}
            null
        }
        is AndroidController.Result.Err -> r.message
    }

 /** etiquetas de las apps (TAB sin Linux). */
    fun visibleApps(): List<AppMatcher.App> = apps()

    fun appLabels(): List<String> = try { apps().map { it.label } } catch (_: Throwable) { emptyList() }

 /**
 * solo la app con ese nombre EXACTO (paso 4); si no, el
 * «command not found» de bash. Nunca se abre una app por parecido.
 */
    private fun openAppOrFail(line: String, name: String): CommandResult {
        val all = runCatching { apps() }.getOrDefault(emptyList())
        if (!AppMatcher.isPlainName(line)) return NotFound.result(name, suggestFor(name))
        return when (AppMatcher.resolve(line, all)) {
            is AppMatcher.Match.None ->
                NotFound.result(name, suggestFor(name) ?: AppMatcher.weak(line, all).firstOrNull()?.label)
            else -> resolveAppLaunch(line, name, all, null, ::launchAndRecord)
        }
    }

 /** 1.2.14: orden o alias parecido para «did you mean» (solo si el nombre es una palabra). */
    private fun suggestFor(name: String): String? = try {
        if (name.contains(' ')) null
        else ErrorStyle.didYouMean(name, registry.names() + store.aliases().keys)
    } catch (_: Exception) {
        null
    }

 /** 1.2.13: abre y anota el uso (solo en el móvil) para `set app-sort recent|frequent`. */
    internal fun launchAndRecord(key: String): AndroidController.Result {
        val r = android.openAppByPackage(key)
        if (r is AndroidController.Result.Ok) try { store.recordLaunch(key) } catch (_: Exception) {}
        return r
    }

    /** Programas de Debian que se pueden proponer al escribir; vacío en la edición sin Linux. */
    private val linuxNames: Collection<String> get() = if (RealLinux.ACTIVE) RealLinux.PROGRAMS else emptyList()

 /** Sugerencias en vivo: emergencia > comandos y alias. sin nombres de apps (para eso, `apps`). */
    fun suggest(partialLine: String, limit: Int = 8): List<String> = try {
        val aliasKeys = try { store.aliases().keys } catch (_: Exception) { emptySet() }
        Suggester.suggest(partialLine.take(LineParser.MAX_LINE), registry.names(), aliasKeys, apps(), limit, appSort() != "name", linuxNames)
    } catch (_: Throwable) {
        emptyList()
    }

 /** Columnas visibles; la UI lo actualiza al medir la pantalla o girarla. */
    @Volatile var columns: Int = 0
        set(v) { field = v.coerceIn(0, 1000) }

    fun predict(partialLine: String): String? = try {
        if (partialLine.length > LineParser.MAX_LINE) null else {
            val aliasKeys = try { store.aliases().keys } catch (_: Exception) { emptySet() }
            // La predicción de comandos ignora las apps. No consultar Android, uso ni ocultas aquí.
            Suggester.predict(partialLine, registry.names(), aliasKeys, emptyList(), programs = linuxNames)
        }
    } catch (_: Throwable) {
        null
    }

    fun complete(partialLine: String): CompleteResult = try {
        completeInner(if (partialLine.length > LineParser.MAX_LINE) partialLine.take(LineParser.MAX_LINE) else partialLine)
    } catch (_: Throwable) {
        CompleteResult.None
    }

    private fun completeInner(partialLine: String): CompleteResult {
        val aliasKeys = try { store.aliases().keys } catch (_: Exception) { emptySet() }
 // 1.2.14: también argumentos (apps, apps ocultas por etiqueta, grupos de tag).
        val args = CommandCompleter.ArgSource(
            apps = { apps().map { it.label } },
            hidden = {
                val h = try { store.hidden() } catch (_: Exception) { emptySet() }
                allApps().filter { it.packageName in h }.map { it.label }
            },
            tags = { try { store.tags().keys.toList() } catch (_: Exception) { emptyList() } },
        )
        return CommandCompleter.complete(partialLine, registry.names(), aliasKeys, args)
    }

    companion object {
        internal fun resolveAppLaunch(
            line: String,
            name: String,
            apps: List<AppMatcher.App>,
            didYouMean: String? = null,
            launch: (String) -> AndroidController.Result,
        ): CommandResult = when (val m = AppMatcher.resolve(line, apps)) {
            is AppMatcher.Match.None -> NotFound.result(name, didYouMean)
            is AppMatcher.Match.One -> when (val r = launch(m.app.packageName)) {
                is AndroidController.Result.Ok -> CommandResult.EMPTY
                is AndroidController.Result.Err -> CommandResult.error(r.message)
            }
            is AppMatcher.Match.Many -> {
                val shown = m.apps.take(MAX_LISTED)
                val lines = mutableListOf("Varias apps coinciden con '$line'. Escribe una:")
                shown.forEach { lines += "  ${it.label}" }
                if (m.apps.size > MAX_LISTED) lines += "  ... y ${m.apps.size - MAX_LISTED} más"
                CommandResult.info(*lines.toTypedArray())
            }
        }
    }
}

private const val MAX_LISTED = 12

sealed class CompleteResult {
    data object None : CompleteResult()
    data class Replace(val text: String) : CompleteResult()
    data class Candidates(val names: List<String>) : CompleteResult()
}
