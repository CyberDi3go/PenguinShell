// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.commands

import org.nivoshell.penguinshell.BuildConfig
import org.nivoshell.penguinshell.core.Command
import org.nivoshell.penguinshell.core.CommandContext
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.core.OutputLine
import org.nivoshell.penguinshell.sysadmin.AdminStore
import org.nivoshell.penguinshell.sysadmin.AndroidDns
import org.nivoshell.penguinshell.sysadmin.NetProbe
import org.nivoshell.penguinshell.sysadmin.NetTools
import org.nivoshell.penguinshell.sysadmin.Server
import org.nivoshell.penguinshell.sysadmin.ServerAction
import org.nivoshell.penguinshell.sysadmin.ServerBook
import org.nivoshell.penguinshell.sysadmin.ServerRules
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** La variante sin Linux tampoco tiene permiso de red. */
private fun full() = BuildConfig.FLAVOR == "full"
private fun onlyFull(name: String) = CommandResult.error("$name: solo está en la versión completa, con Debian")

/** `servidores`: panel, conexión directa, estado y alta desde la línea. */
class ServersCommand(private val book: (CommandContext) -> AdminStore = { AdminStore.get(it.appContext) }) : Command {
    override val name = "servidores"
    override val aliases = listOf("srv", "servers")
    override val summary = "Servidores guardados: conexión SSH, estado y resumen"
    override val usage = "servidores [lista|estado|<nombre> [resumen|registros|archivos|clave|encender]|<nombre> ejecutar <orden>|añadir <nombre> <usuario@equipo[:puerto]>|borrar <nombre>]"
    override val manual = """
        |servidores — tus servidores a un toque
        |
        |  srv                    abre el panel
        |  srv web                entra por SSH en el servidor «web», en su propia pestaña
        |  srv web resumen        sistema, memoria, disco, servicios y actualizaciones
        |  srv web registros      registros en directo (Ctrl+C para terminar)
        |  srv web archivos       copia de ficheros con sftp
        |  srv web clave          crea tu clave si no la tienes y la instala en el servidor
        |  srv web encender       lo enciende por red, si has guardado su dirección física
        |  srv web ejecutar df -h ejecuta una orden y muestra el resultado
        |  srv estado             qué servidores contestan ahora
        |  srv añadir web admin@192.168.1.10:2222
        |
        |Los servidores guardados también funcionan en Debian con su nombre:
        |ssh web, scp fichero web:, rsync, git…
        |La app nunca guarda contraseñas. La clave privada se queda en ~/.ssh de Debian,
        |protegida con la contraseña que elijas al crearla.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult {
        if (!full()) return onlyFull(name)
        return handle(args, book(ctx))
    }

    internal fun handle(args: List<String>, store: AdminStore): CommandResult {
        val first = args.firstOrNull()?.lowercase()
            ?: return CommandResult(action = CommandResult.Action.OPEN_ADMIN, actionArg = "servidores")
        val servers = store.state.value.servers
        return when (first) {
            "lista", "list", "ls" -> list(servers)
            "estado", "status" -> status(servers)
            "añadir", "anadir", "add" -> add(args.drop(1), store)
            "borrar", "rm" -> {
                val s = servers.find(args.getOrNull(1).orEmpty()) ?: return unknown(args.getOrNull(1).orEmpty(), servers)
                store.servers { it.remove(s.name) }?.let { return CommandResult.error(it) }
                CommandResult.info("Servidor ${s.name} borrado. En el propio servidor no cambia nada.")
            }
            else -> open(first, args.drop(1), servers)
        }
    }

    private fun unknown(name: String, book: ServerBook) = CommandResult.error(
        if (name.isEmpty()) "servidores: falta el nombre" else "servidores: no hay ninguno llamado '${name.take(32)}'" +
            if (book.servers.isEmpty()) ". Añade el primero con: srv añadir $name usuario@equipo" else ". Tienes: ${book.servers.take(12).joinToString(", ") { it.name }}")

    private fun list(book: ServerBook): CommandResult {
        if (book.servers.isEmpty()) return CommandResult.info("Todavía no hay servidores. Escribe servidores para abrir el panel.")
        val w = book.servers.maxOf { it.name.length }
        return CommandResult.ok(*book.servers.map { "${it.name.padEnd(w)}  ${it.address}" + if (it.group.isEmpty()) "" else "  (${it.group})" }.toTypedArray())
    }

    private fun status(book: ServerBook): CommandResult {
        if (book.servers.isEmpty()) return list(book)
        val pool = Executors.newFixedThreadPool(8) { r -> Thread(r, "servidores-estado").apply { isDaemon = true } }
        val rows = try {
            book.servers.map { s -> s to pool.submit(Callable { NetProbe.health(s) }) }.map { (s, f) -> s to f.get() }
        } finally { pool.shutdownNow() }
        val w = rows.maxOf { it.first.name.length }
        val lines = rows.map { (s, h) ->
            val dot = if (h.allUp) "\u001b[32m●\u001b[0m" else if (h.ssh.up) "\u001b[33m●\u001b[0m" else "\u001b[31m●\u001b[0m"
            val ports = h.watched.entries.joinToString("") { (p, r) -> "  $p ${if (r.up) "bien" else r.problem}" }
            // Detrás de un salto lo normal es no llegar desde el móvil: no se da por caído.
            val main = h.ssh.ms?.let { "$it ms" } ?: if (s.jump.isNotEmpty()) "se entra por ${s.jump}" else h.ssh.problem
            "$dot ${s.name.padEnd(w)}  $main$ports"
        }
        return CommandResult(lines.map { OutputLine(it) }, exitCode = if (rows.all { it.second.allUp }) 0 else 1)
    }

    private fun add(args: List<String>, store: AdminStore): CommandResult {
        if (args.size != 2) return CommandResult.error("usa: srv añadir <nombre> <usuario@equipo[:puerto]>")
        val s = parseTarget(args[0].lowercase(), args[1]) ?: return CommandResult.error("no entiendo '${args[1].take(60)}'. Ejemplo: admin@192.168.1.10:2222")
        store.servers { it.put(s) }?.let { return CommandResult.error(it) }
        return CommandResult.info("Servidor ${s.name} guardado. Para entrar: srv ${s.name}")
    }

    private fun open(name: String, rest: List<String>, book: ServerBook): CommandResult {
        val s = book.find(name) ?: return unknown(name, book)
        val verb = rest.firstOrNull()?.lowercase() ?: return start(s, ServerAction.CONNECT)
        if (verb == "encender" || verb == "wol") {
            if (s.mac.isEmpty()) return CommandResult.error("${s.name} no tiene guardada su dirección física. Añádela en el panel.")
            return NetCommand.run(listOf("encender", s.mac))
        }
        val action = ServerAction.of(verb) ?: return CommandResult.error("no conozco '${verb.take(20)}'. Prueba: resumen, registros, archivos, clave, encender o ejecutar")
        if (action == ServerAction.RUN) {
            val command = rest.drop(1).joinToString(" ")
            return if (command.isBlank()) CommandResult.error("falta la orden. Ejemplo: srv ${s.name} ejecutar df -h") else start(s, action, command)
        }
        return start(s, action)
    }

    private fun start(s: Server, action: ServerAction, command: String = "") =
        CommandResult(action = CommandResult.Action.OPEN_ADMIN, actionArg = listOf("ir", s.name, action.verb, command).joinToString("\t"))

    companion object {
        fun parseTarget(name: String, target: String): Server? {
            val user = target.substringBeforeLast('@', "")
            var host = target.substringAfterLast('@')
            var port = 22
            val v6 = Regex("\\[([^]]+)](?::(\\d+))?").matchEntire(host)
            if (v6 != null) {
                host = v6.groupValues[1]
                if (v6.groupValues[2].isNotEmpty()) port = v6.groupValues[2].toIntOrNull() ?: return null
            } else if (host.count { it == ':' } == 1) {
                port = host.substringAfter(':').toIntOrNull() ?: return null
                host = host.substringBefore(':')
            }
            return Server(name, host, user, port).takeIf { ServerRules.validHost(host) && port in 1..65535 }
        }
    }
}

/** `ordenes`: abre las órdenes favoritas. */
class SnippetsCommand : Command {
    override val name = "ordenes"
    override val aliases = listOf("recetas")
    override val summary = "Órdenes favoritas para usar aquí o en un servidor"
    override val manual = """
        |ordenes — órdenes favoritas
        |
        |Abre la lista. Al tocar una, se escribe en la línea para que la revises antes de pulsar Intro.
        |También puedes mandarla a un servidor guardado: el resultado sale en una pestaña nueva.
        |Incluye consultas habituales de disco, servicios, red y seguridad, y puedes añadir las tuyas.
    """.trimMargin()

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult =
        if (!full()) onlyFull(name) else CommandResult(action = CommandResult.Action.OPEN_ADMIN, actionArg = "ordenes")
}

/** `red`: comprobaciones de red desde el propio móvil, sin arrancar Debian. */
class NetCommand : Command {
    override val name = "red"
    override val aliases = listOf("net")
    override val summary = "Herramientas de red: ping, DNS, puertos, certificados y web"
    override val usage = NetTools.USAGE
    override val manual = "red — herramientas de red\n\n" + tools.help().joinToString("\n") { "  $it" } +
        "\n\nFunciona aunque Debian esté apagado. Cada consulta va directa al equipo que escribas.\n" +
        "Mira solo equipos tuyos o para los que tengas permiso."

    override fun execute(args: List<String>, ctx: CommandContext): CommandResult = if (!full()) onlyFull(name) else run(args)

    companion object {
        val tools = NetTools(AndroidDns::query)
        fun run(args: List<String>): CommandResult {
            val r = tools.run(args)
            val kind = if (r.ok || r.lines.size > 1) OutputLine.Kind.STDOUT else OutputLine.Kind.STDERR
            return CommandResult(r.lines.flatMap { it.split('\n') }.map { OutputLine(it, kind) }, if (r.ok) 0 else 1)
        }
    }
}
