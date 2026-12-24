// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * Lo que el panel necesita aunque Debian esté apagado: si un servidor contesta, encenderlo por la red y
 * las direcciones del móvil. Las consultas de red las hacen los programas de Debian (orden `red`).
 * Bloquean: hay que llamarlas fuera del hilo principal.
 */
object NetProbe {
    const val TIMEOUT_MS = 3_000

    /** [ms] = tardó en abrir la conexión; null con [problem] = no se pudo. */
    data class Reach(val ms: Long?, val problem: String? = null, val banner: String? = null) {
        val up: Boolean get() = ms != null
    }

    fun problem(e: Throwable): String = when (e) {
        is UnknownHostException -> "no se encuentra ese nombre"
        is SocketTimeoutException -> "no responde"
        is NoRouteToHostException -> "no hay camino hasta el equipo"
        is ConnectException -> if (e.message.orEmpty().contains("refused", true)) "puerto cerrado" else "no se puede llegar"
        is SecurityException -> "la app no tiene permiso de red"
        else -> "no se pudo conectar"
    }

    /** Abre y cierra una conexión TCP. Con [readBanner] lee además el saludo (SSH lo manda siempre). */
    fun tcp(host: String, port: Int, timeout: Int = TIMEOUT_MS, readBanner: Boolean = false): Reach = try {
        val address = InetSocketAddress(InetAddress.getByName(host), port)
        Socket().use { s ->
            val t0 = System.nanoTime()
            s.connect(address, timeout)
            val ms = (System.nanoTime() - t0) / 1_000_000
            s.soTimeout = 1_500
            Reach(ms, banner = if (readBanner) runCatching { line(s.getInputStream(), 120) }.getOrNull()?.ifBlank { null } else null)
        }
    } catch (e: Exception) { Reach(null, problem(e)) }

    /** Estado de un servidor: su puerto de SSH y los que se vigilan. */
    data class Health(val ssh: Reach, val watched: Map<Int, Reach>, val at: Long) {
        val allUp: Boolean get() = ssh.up && watched.values.all { it.up }
    }

    fun health(s: Server, now: () -> Long = System::currentTimeMillis): Health {
        val ports = tcpAll(s.host, listOf(s.port) + s.watch.filter { it != s.port })
        return Health(ports.getValue(s.port), s.watch.associateWith { ports.getValue(it) }, now())
    }

    /** Varios puertos a la vez, de [parallel] en [parallel]. */
    fun tcpAll(host: String, ports: List<Int>, timeout: Int = TIMEOUT_MS, parallel: Int = 24): Map<Int, Reach> {
        if (ports.isEmpty()) return emptyMap()
        if (ports.size == 1) return mapOf(ports[0] to tcp(host, ports[0], timeout))
        // Un nombre que no existe no se pregunta una vez por puerto.
        val address = try { InetAddress.getByName(host).hostAddress ?: host } catch (e: Exception) {
            val r = Reach(null, problem(e)); return ports.associateWith { r }
        }
        val pool = Executors.newFixedThreadPool(minOf(parallel, ports.size)) { r -> Thread(r, "red-puertos").apply { isDaemon = true } }
        try {
            val jobs = ports.distinct().map { p -> p to pool.submit(Callable { tcp(address, p, timeout) }) }
            return jobs.associate { (p, f) -> p to f.get() }
        } finally { pool.shutdownNow() }
    }

    /** Una línea sin caracteres de control (lo que llega de la red se pinta en el terminal). */
    private fun line(input: InputStream, max: Int): String {
        val out = java.io.ByteArrayOutputStream()
        while (out.size() < max) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            out.write(b)
        }
        return String(out.toByteArray(), Charsets.UTF_8).filter { !it.isISOControl() }
    }

    // ------------------------------------------------------------ encendido y direcciones propias

    class Bad(message: String) : IOException(message)

    /** Paquete que enciende un equipo: seis FF y la dirección física dieciséis veces. */
    fun magicPacket(mac: String): ByteArray {
        val m = requireNotNull(ServerRules.mac(mac)).split(':').map { it.toInt(16).toByte() }.toByteArray()
        return ByteArray(6) { 0xff.toByte() } + ByteArray(96) { m[it % 6] }
    }

    fun wake(mac: String) {
        val data = magicPacket(mac)
        val targets = localAddresses().mapNotNull { it.broadcast } + "255.255.255.255"
        DatagramSocket().use { s ->
            s.broadcast = true
            var sent = 0
            for (t in targets.distinct()) runCatching { s.send(DatagramPacket(data, data.size, InetAddress.getByName(t), 9)); sent++ }
            if (sent == 0) throw Bad("no hay ninguna red local por la que enviarlo")
        }
    }

    data class Local(val card: String, val address: String, val prefix: Int, val broadcast: String?)

    fun localAddresses(): List<Local> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { n ->
            n.interfaceAddresses.orEmpty().filterNotNull().map { a ->
                Local(n.name, a.address.hostAddress.orEmpty().substringBefore('%'), a.networkPrefixLength.toInt(), a.broadcast?.hostAddress)
            }
        }.sortedBy { ':' in it.address }
    }.getOrDefault(emptyList())
}
