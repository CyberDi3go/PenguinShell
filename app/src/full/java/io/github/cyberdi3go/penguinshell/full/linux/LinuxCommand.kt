package io.github.cyberdi3go.penguinshell.full.linux

import android.content.Context
import io.github.cyberdi3go.penguinshell.core.Command
import io.github.cyberdi3go.penguinshell.core.CommandContext
import io.github.cyberdi3go.penguinshell.core.CommandResult

/** `linux`, `linux install`, `linux reset`, `linux remove`. Lo que abre sesión va como OPEN_LINUX. */
class LinuxCommand(
    private val backend: Backend,
    private val clock: () -> Long = System::currentTimeMillis,
) : Command {

    interface Backend {
        fun attach(context: Context)
        val isInstalled: Boolean
 /** Hay una sesión o una instalación en marcha. */
        val isBusy: Boolean
 /** Lo que devolverá el próximo LinuxProvider.open(). */
        fun prepare(mode: Mode)
        fun remove()
 /** Último log de arranque de proot (privado de la app), o null si no hay. */
        fun log(): String? = null
 /** `linux red`: red del guest (parche 3 de proot). null = no disponible. */
        fun networkEnabled(): Boolean? = null
        fun setNetwork(on: Boolean) = Unit
 /** F3: nombre de la distro activa, para los mensajes. */
        val activeName: String get() = "Debian"
 /** F3: distros instalables (id, nombre, instalada, activa). */
        fun distros(): List<io.github.cyberdi3go.penguinshell.api.DistroInfo> = emptyList()
 /** F3: cambia la distro activa; false si no existe, no está instalada o hay algo en marcha. */
        fun switchDistro(id: String): Boolean = false
 /** F3: `linux install <id>`: distro que instalará el próximo open() en modo INSTALL (null = la activa). */
        fun prepareInstall(id: String?) = Unit
 /** pestañas Debian abiertas (bloquean reset, borrar, instalar y limpiar lo antiguo). */
        val openTabs: Int get() = 0
 /** nombres de distros antiguas (Ubuntu/Fedora) que siguen en disco. Nunca se arrancan. */
        fun legacyDistros(): List<String> = emptyList()
 /** borra esas carpetas antiguas (Debian no se toca). Devuelve las borradas. */
        fun removeLegacy(): List<String> = emptyList()
 /**
 * `linux passwd`. null = empezado (la UI confirma el bloqueo de pantalla y pide la
 * contraseña); si no, el motivo en una línea (Linux en marcha, sin usuario, sin chpasswd…).
 */
        fun startPasswd(): String? = "linux passwd: not available"
 /** hay un `linux passwd` en curso (espera a la UI o aplicando). */
        val passwdActive: Boolean get() = false
    }

    enum class Mode { SHELL, INSTALL, RESET }

    override val name = "linux"
    override val summary = "Debian Linux shell (proot)"
    override val usage = "linux [install|setup [profile]|reset|remove|log|red [on|off]|passwd|limits]"
    override val manual = """
        linux - Debian ${RootfsSpec.DEBIAN_VERSION} shell (bash, apt) running in proot, no root needed.
        linux install   download and verify Debian (about 50 MB), only when you type it
        linux           open bash; type 'exit' to come back
        linux reset     reinstall Debian from scratch (type it twice to confirm); also 'linux reinstall'
        linux remove    delete Debian and all its files (type it twice to confirm)
        linux log       show the log of the last Linux start
        linux setup     list package profiles; 'linux setup sysadmin' installs the sysadmin toolkit with apt
        linux limits    what proot can and cannot do (no systemd, no ports below 1024, no real root)
        linux legacy    old Ubuntu/Fedora installs left on disk (only Debian is supported); 'linux legacy remove'
        linux passwd    set a new password for your Linux user without knowing the old one
                        (Linux must be stopped: type 'exit' first; asks for your screen lock first)
    """.trimIndent() + "\n\n" + io.github.cyberdi3go.penguinshell.core.LinuxHelp.TEXT

    private val ONLY_DEBIAN = "Only Debian ${RootfsSpec.DEBIAN_VERSION} is supported (Ubuntu and Fedora were removed)."

    private var pendingConfirm: String? = null
    private var pendingAt = 0L

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        runCatching { backend.attach(ctx.appContext) }
        return handle(args)
    }

 /** La lógica, sin Android (tests JVM). */
    fun handle(args: List<String>): CommandResult {
        val typed = args.firstOrNull()?.lowercase()
 // `linux reinstall` es alias de `linux reset` (lo sugiere el aviso de la base de dpkg dañada).
        val sub = if (typed == "reinstall") "reset" else typed
        val confirm = pendingConfirm
        pendingConfirm = null
        if (sub == "red" || sub == "net") return net(args.getOrNull(1)?.lowercase(), args.size)
        if (sub == "distro") return CommandResult.ok(ONLY_DEBIAN + legacyNote())
        if (backend.openTabs > 0 && (sub in TAB_BLOCKED || (sub == "legacy" && args.size > 1))) {
            return CommandResult.error("linux: close the other tabs first ('tab list', 'tab close <n>').")
        }
        if (sub == "legacy") return legacy(args.getOrNull(1)?.lowercase(), args.size, confirm)
        if (sub == "limits") return CommandResult.ok(io.github.cyberdi3go.penguinshell.core.LinuxLimits.TEXT)
        if (sub == "setup") return setup(args.drop(1))
        if (sub == "install" && args.size == 2) {
            val id = args[1].lowercase()
            if (id != RootfsSpec.DEFAULT_ID) return CommandResult.error("linux install: $ONLY_DEBIAN Type 'linux install'.")
            if (backend.isBusy) return CommandResult.error("linux: busy, wait for the current operation")
            if (backend.isInstalled) return CommandResult.error("linux: ${backend.activeName} is already installed")
            backend.prepareInstall(id)
            return open(Mode.INSTALL)
        }
        if (args.size > 1) return usageError()
        if (sub == "passwd") {
 // primero el candado de pantalla (lo pide la UI), luego la contraseña dos veces.
            return backend.startPasswd()?.let { CommandResult.error(it) }
                ?: CommandResult.ok("linux passwd: confirm your screen lock, then type the new password twice.")
        }
        if (sub == "log") return backend.log()?.let { CommandResult.ok(it.trimEnd()) }
            ?: CommandResult.ok("linux: no log yet")
        if (backend.passwdActive) return CommandResult.error("linux: a password change is in progress ('linux passwd'). Finish or cancel it first.")
        if (backend.isBusy && sub != null) return CommandResult.error("linux: busy, wait for the current operation")
        return when (sub) {
            null -> when {
                backend.isBusy -> CommandResult.error("linux: a Linux session is already running")
                !backend.isInstalled -> CommandResult.error("linux: ${backend.activeName} is not installed. Type 'linux install'.")
                else -> open(Mode.SHELL)
            }
            "install" ->
                if (backend.isInstalled) CommandResult.error("linux: ${backend.activeName} is already installed")
                else { backend.prepareInstall(null); open(Mode.INSTALL) }
            "reset", "remove" -> {
                if (sub == "remove" && !backend.isInstalled) return CommandResult.error("linux: ${backend.activeName} is not installed")
                if (confirm != sub || clock() - pendingAt > CONFIRM_MS) {
                    pendingConfirm = sub
                    pendingAt = clock()
                    val what = if (sub == "reset") "reinstall ${backend.activeName}" else "delete ${backend.activeName}"
                    return CommandResult.ok("linux: this will $what and all its files. Type 'linux $typed' again to confirm.")
                }
                if (sub == "reset") open(Mode.RESET)
                else try {
                    backend.remove()
                    CommandResult.ok("${backend.activeName} removed.")
                } catch (e: Exception) {
                    CommandResult.error("linux remove: " + friendlyError(e))
                }
            }
            else -> usageError()
        }
    }

    private fun net(arg: String?, n: Int): CommandResult {
        if (n > 2) return usageError()
        val now = backend.networkEnabled() ?: return CommandResult.error("linux red: not available")
        return when (arg) {
            null -> CommandResult.ok("linux red: network is " + if (now) "on" else "off")
            "on", "off" -> try {
                backend.setNetwork(arg == "on")
                CommandResult.ok(
                    if (arg == "on") "linux red: network on."
                    else "linux red: network off for new connections. Open ones stay alive until the Linux session restarts."
                )
            } catch (e: Exception) {
                CommandResult.error("linux red: " + friendlyError(e))
            }
            else -> usageError()
        }
    }

    private fun legacyNote(): String {
        val old = backend.legacyDistros()
        if (old.isEmpty()) return ""
        return "\nFound an old ${old.joinToString(" and ")} install on disk. It is no longer supported and is never started; " +
            "your Debian files are not affected. Type 'linux legacy remove' to free its space."
    }

 /** `linux legacy` informa; `linux legacy remove` (dos veces) borra Ubuntu/Fedora antiguos. Debian no se toca. */
    private fun legacy(arg: String?, n: Int, confirm: String?): CommandResult {
        if (n > 2) return usageError()
        val old = backend.legacyDistros()
        if (arg == null) return CommandResult.ok(if (old.isEmpty()) "linux legacy: nothing to clean. Only Debian is used." else legacyNote().trim())
        if (arg != "remove") return usageError()
        if (old.isEmpty()) return CommandResult.ok("linux legacy: nothing to remove.")
        if (backend.isBusy) return CommandResult.error("linux: busy, wait for the current operation")
        if (confirm != "legacy" || clock() - pendingAt > CONFIRM_MS) {
            pendingConfirm = "legacy"; pendingAt = clock()
            return CommandResult.ok("linux legacy: this deletes the old ${old.joinToString(" and ")} files (Debian stays). Type 'linux legacy remove' again to confirm.")
        }
        return try {
            val gone = backend.removeLegacy()
            CommandResult.ok("linux legacy: removed ${gone.joinToString(" and ").ifEmpty { "nothing" }}.")
        } catch (e: Exception) {
            CommandResult.error("linux legacy: " + friendlyError(e))
        }
    }

 /** perfiles de paquetes. Se instalan de verdad con apt dentro de Debian (`sudo apt install`). */
    private fun setup(args: List<String>): CommandResult {
        val name = args.firstOrNull()?.lowercase()
        if (name == null) return CommandResult.ok(io.github.cyberdi3go.penguinshell.core.LinuxProfiles.listing())
        val p = io.github.cyberdi3go.penguinshell.core.LinuxProfiles.byName(name)
            ?: return CommandResult.error("linux setup: unknown profile '${name.take(30)}'. " + io.github.cyberdi3go.penguinshell.core.LinuxProfiles.names())
        if (!backend.isInstalled) return CommandResult.error("linux setup: Debian is not installed. Type 'linux install' first.")
        return CommandResult.ok(
            "linux setup ${p.name}: open Linux ('linux') and run:\n  ${p.command()}\n" +
                "It installs with apt: ${p.packages.joinToString(" ")}",
        )
    }

    private fun open(mode: Mode): CommandResult {
        backend.prepare(mode)
        return CommandResult(action = CommandResult.Action.OPEN_LINUX)
    }

    private fun usageError() = CommandResult.error("linux: usage: $usage")

    companion object {
 /** lo que modifica el rootfs no se hace con pestañas abiertas. */
        val TAB_BLOCKED = setOf("install", "reset", "remove", "passwd")

        const val CONFIRM_MS = 60_000L
    }
}
