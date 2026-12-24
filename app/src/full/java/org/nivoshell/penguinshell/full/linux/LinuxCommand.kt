package org.nivoshell.penguinshell.full.linux

import android.content.Context
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult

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
        fun distros(): List<org.nivoshell.penguinshell.api.DistroInfo> = emptyList()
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
        fun startPasswd(): String? = "linux passwd: no disponible"
 /** hay un `linux passwd` en curso (espera a la UI o aplicando). */
        val passwdActive: Boolean get() = false
    }

    enum class Mode { SHELL, INSTALL, RESET }

    override val name = "linux"
    override val summary = "Terminal de Debian Linux (proot)"
    override val usage = "linux [install|setup [profile]|reset|remove|log|red [on|off]|passwd|limits]"
    override val manual = """
        linux - terminal de Debian ${RootfsSpec.DEBIAN_VERSION} (bash, apt) con proot, sin root en el móvil.
        linux install   comprueba e instala sin conexión la imagen de Debian incluida
        debian-ui       abre Xfce o vuelve a él
        linux           abre bash; escribe 'exit' para volver
        linux reset     reinstala Debian desde cero (escríbelo dos veces para confirmar); también 'linux reinstall'
        linux remove    borra Debian y todos sus ficheros (escríbelo dos veces para confirmar)
        linux log       muestra el registro del último arranque de Linux
        linux setup     lista los perfiles de paquetes; 'linux setup sysadmin' instala las herramientas de administrador con apt
        linux limits    qué puede y qué no puede hacer proot (sin systemd, sin puertos por debajo de 1024, sin root real)
        linux legacy    instalaciones antiguas de Ubuntu o Fedora que quedan en disco (solo se admite Debian); 'linux legacy remove'
        linux passwd    pone una contraseña nueva a tu usuario de Linux sin saber la anterior
                        (Linux tiene que estar parado: escribe 'exit' antes; pide primero el bloqueo de pantalla)
    """.trimIndent() + "\n\n" + org.nivoshell.penguinshell.core.LinuxHelp.TEXT

    private val ONLY_DEBIAN = "Solo se admite Debian ${RootfsSpec.DEBIAN_VERSION} (Ubuntu y Fedora se quitaron)."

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
            return CommandResult.error("linux: cierra antes las otras pestañas ('tab list', 'tab close <n>').")
        }
        if (sub == "legacy") return legacy(args.getOrNull(1)?.lowercase(), args.size, confirm)
        if (sub == "limits") return CommandResult.ok(org.nivoshell.penguinshell.core.LinuxLimits.TEXT)
        if (sub == "setup") return setup(args.drop(1))
        if (sub == "install" && args.size == 2) {
            val id = args[1].lowercase()
            if (id != RootfsSpec.DEFAULT_ID) return CommandResult.error("linux install: $ONLY_DEBIAN Escribe 'linux install'.")
            if (backend.isBusy) return CommandResult.error("linux: ocupado, espera a que termine la operación en marcha")
            if (backend.isInstalled) return CommandResult.error("linux: ${backend.activeName} ya está instalado")
            backend.prepareInstall(id)
            return open(Mode.INSTALL)
        }
        if (args.size > 1) return usageError()
        if (sub == "passwd") {
 // primero el candado de pantalla (lo pide la UI), luego la contraseña dos veces.
            return backend.startPasswd()?.let { CommandResult.error(it) }
                ?: CommandResult.ok("linux passwd: confirma el bloqueo de pantalla y escribe dos veces la contraseña nueva.")
        }
        if (sub == "log") return backend.log()?.let { CommandResult.ok(it.trimEnd()) }
            ?: CommandResult.ok("linux: todavía no hay registro")
        if (backend.passwdActive) return CommandResult.error("linux: hay un cambio de contraseña en marcha ('linux passwd'). Termínalo o cancélalo antes.")
        if (backend.isBusy && sub != null) return CommandResult.error("linux: ocupado, espera a que termine la operación en marcha")
        return when (sub) {
            null -> when {
                backend.isBusy -> CommandResult.error("linux: ya hay una sesión de Linux abierta")
                !backend.isInstalled -> CommandResult.error("linux: ${backend.activeName} no está instalado. Escribe 'linux install'.")
                else -> open(Mode.SHELL)
            }
            "install" ->
                if (backend.isInstalled) CommandResult.error("linux: ${backend.activeName} ya está instalado")
                else { backend.prepareInstall(null); open(Mode.INSTALL) }
            "reset", "remove" -> {
                if (sub == "remove" && !backend.isInstalled) return CommandResult.error("linux: ${backend.activeName} no está instalado")
                if (confirm != sub || clock() - pendingAt > CONFIRM_MS) {
                    pendingConfirm = sub
                    pendingAt = clock()
                    val what = if (sub == "reset") "reinstalar ${backend.activeName}" else "borrar ${backend.activeName}"
                    return CommandResult.ok("linux: esto va a $what y todos sus ficheros. Escribe 'linux $typed' otra vez para confirmar.")
                }
                if (sub == "reset") open(Mode.RESET)
                else try {
                    backend.remove()
                    CommandResult.ok("${backend.activeName} borrado.")
                } catch (e: Exception) {
                    CommandResult.error("linux remove: " + friendlyError(e))
                }
            }
            else -> usageError()
        }
    }

    private fun net(arg: String?, n: Int): CommandResult {
        if (n > 2) return usageError()
        val now = backend.networkEnabled() ?: return CommandResult.error("linux red: no disponible")
        return when (arg) {
            null -> CommandResult.ok("linux red: la red está " + if (now) "activada" else "desactivada")
            "on", "off" -> try {
                backend.setNetwork(arg == "on")
                CommandResult.ok(
                    if (arg == "on") "linux red: red activada."
                    else "linux red: red desactivada para conexiones nuevas. Las abiertas siguen hasta que se reinicie la sesión de Linux."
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
        return "\nHay una instalación antigua de ${old.joinToString(" y ")} en el disco. Ya no se usa ni se arranca; " +
            "tus ficheros de Debian no cambian. Escribe 'linux legacy remove' para liberar su espacio."
    }

 /** `linux legacy` informa; `linux legacy remove` (dos veces) borra Ubuntu/Fedora antiguos. Debian no se toca. */
    private fun legacy(arg: String?, n: Int, confirm: String?): CommandResult {
        if (n > 2) return usageError()
        val old = backend.legacyDistros()
        if (arg == null) return CommandResult.ok(if (old.isEmpty()) "linux legacy: nada que limpiar. Solo se usa Debian." else legacyNote().trim())
        if (arg != "remove") return usageError()
        if (old.isEmpty()) return CommandResult.ok("linux legacy: nada que borrar.")
        if (backend.isBusy) return CommandResult.error("linux: ocupado, espera a que termine la operación en marcha")
        if (confirm != "legacy" || clock() - pendingAt > CONFIRM_MS) {
            pendingConfirm = "legacy"; pendingAt = clock()
            return CommandResult.ok("linux legacy: esto borra los ficheros antiguos de ${old.joinToString(" y ")} (Debian se queda). Escribe 'linux legacy remove' otra vez para confirmar.")
        }
        return try {
            val gone = backend.removeLegacy()
            CommandResult.ok("linux legacy: borrado: ${gone.joinToString(" y ").ifEmpty { "nada" }}.")
        } catch (e: Exception) {
            CommandResult.error("linux legacy: " + friendlyError(e))
        }
    }

 /** perfiles de paquetes. Se instalan de verdad con apt dentro de Debian (`sudo apt install`). */
    private fun setup(args: List<String>): CommandResult {
        val name = args.firstOrNull()?.lowercase()
        if (name == null) return CommandResult.ok(org.nivoshell.penguinshell.core.LinuxProfiles.listing())
        val p = org.nivoshell.penguinshell.core.LinuxProfiles.byName(name)
            ?: return CommandResult.error("linux setup: perfil desconocido '${name.take(30)}'. " + org.nivoshell.penguinshell.core.LinuxProfiles.names())
        if (!backend.isInstalled) return CommandResult.error("linux setup: Debian no está instalado. Escribe antes 'linux install'.")
        return CommandResult.ok(
            "linux setup ${p.name}: abre Linux ('linux') y ejecuta:\n  ${p.command()}\n" +
                "Instala con apt: ${p.packages.joinToString(" ")}",
        )
    }

    private fun open(mode: Mode): CommandResult {
        backend.prepare(mode)
        return CommandResult(action = CommandResult.Action.OPEN_LINUX)
    }

    private fun usageError() = CommandResult.error("linux: uso: $usage")

    companion object {
 /** lo que modifica el rootfs no se hace con pestañas abiertas. */
        val TAB_BLOCKED = setOf("install", "reset", "remove", "passwd")

        const val CONFIRM_MS = 60_000L
    }
}
