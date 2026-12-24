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
import java.net.URI
import java.net.UnknownHostException
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager
import javax.net.ssl.X509TrustManager

/**
 * Comprobaciones de red que pide el usuario. Todo tiene tiempo máximo y tamaño máximo.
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

    // ------------------------------------------------------------ web

    data class Web(
        val url: String, val status: Int, val reason: String, val headers: List<Pair<String, String>>,
        val dnsMs: Long, val connectMs: Long, val tlsMs: Long?, val firstByteMs: Long, val tls: String?,
    ) {
        fun header(name: String) = headers.firstOrNull { it.first.equals(name, true) }?.second
        val totalMs get() = dnsMs + connectMs + (tlsMs ?: 0) + firstByteMs
    }

    class Bad(message: String) : IOException(message)

    /** «ejemplo.com» → https://ejemplo.com/. Solo http y https, sin usuario dentro de la dirección. */
    fun webUrl(text: String): URI? {
        val full = if ("://" in text) text else "https://$text"
        val u = runCatching { URI(full) }.getOrNull() ?: return null
        val host = u.host?.removeSurrounding("[", "]") ?: return null
        if (u.scheme?.lowercase() !in setOf("http", "https") || u.rawUserInfo != null || !ServerRules.validHost(host)) return null
        return u
    }

    /** Una petición GET sin seguir redirecciones: lo que interesa es lo que contesta esa dirección. */
    fun web(uri: URI, timeout: Int = 8_000): Web {
        val secure = uri.scheme.equals("https", true)
        val host = uri.host.removeSurrounding("[", "]")
        val port = if (uri.port > 0) uri.port else if (secure) 443 else 80
        var t = System.nanoTime()
        fun lap(): Long { val n = System.nanoTime(); return ((n - t) / 1_000_000).also { t = n } }
        val address = InetAddress.getByName(host)
        val dns = lap()
        Socket().use { plain ->
            plain.connect(InetSocketAddress(address, port), timeout)
            plain.soTimeout = timeout
            val connect = lap()
            var socket = plain
            var tlsMs: Long? = null
            var tlsName: String? = null
            if (secure) {
                val s = (SSLContext.getDefault().socketFactory.createSocket(plain, host, port, true) as SSLSocket)
                s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                s.startHandshake()
                tlsMs = lap(); tlsName = s.session.protocol; socket = s
            }
            val path = (uri.rawPath.ifNullOrEmpty("/")) + (uri.rawQuery?.let { "?$it" } ?: "")
            val shown = uri.host + if (uri.port > 0) ":${uri.port}" else ""
            socket.getOutputStream().apply {
                write("GET $path HTTP/1.1\r\nHost: $shown\r\nUser-Agent: curl/8\r\nAccept: */*\r\nConnection: close\r\n\r\n".toByteArray())
                flush()
            }
            val input = socket.getInputStream().buffered()
            val first = line(input, 1_000)
            val wait = lap()
            val m = Regex("HTTP/[0-9.]+ ([0-9]{3}) ?(.*)").matchEntire(first) ?: throw Bad("ese puerto no contesta como una web")
            val headers = ArrayList<Pair<String, String>>()
            while (headers.size < 100) {
                val h = line(input, 8_000)
                if (h.isEmpty()) break
                val cut = h.indexOf(':')
                if (cut > 0) headers += h.substring(0, cut).trim() to h.substring(cut + 1).trim()
            }
            return Web(uri.toString(), m.groupValues[1].toInt(), m.groupValues[2], headers, dns, connect, tlsMs, wait, tlsName)
        }
    }

    private fun String?.ifNullOrEmpty(other: String) = if (isNullOrEmpty()) other else this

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

    // ------------------------------------------------------------ certificados

    data class Cert(
        val subject: String, val issuer: String, val names: List<String>, val from: Long, val until: Long,
        /** null = el móvil confía en él y corresponde al nombre pedido. */
        val problem: String?,
        val protocol: String?, val sha256: String,
    ) {
        fun daysLeft(now: Long): Long = Math.floorDiv(until - now, 86_400_000L)
    }

    /**
     * Mira la cadena que presenta el servidor sin aceptarla: la comprobación la hace el sistema y, si la
     * rechaza, la conexión se corta. Solo se guarda una copia para poder decir qué pasa.
     */
    fun cert(host: String, port: Int = 443, timeout: Int = 8_000): Cert {
        val spy = Spy(systemTrust())
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(spy), null) }
        var protocol: String? = null
        var failure: Throwable? = null
        Socket().use { plain ->
            plain.connect(InetSocketAddress(InetAddress.getByName(host), port), timeout)
            plain.soTimeout = timeout
            val s = context.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            try { s.startHandshake(); protocol = s.session.protocol } catch (e: IOException) { failure = e }
        }
        val leaf = spy.chain?.firstOrNull() ?: throw (failure as? SocketTimeoutException) ?: Bad("ese puerto no usa certificados (TLS)")
        val names = altNames(leaf)
        val now = System.currentTimeMillis()
        val problem = when {
            now > leaf.notAfter.time -> "ha caducado"
            now < leaf.notBefore.time -> "todavía no es válido"
            !matches(host, names) -> "no corresponde a $host"
            spy.rejected != null -> if (leaf.subjectX500Principal == leaf.issuerX500Principal) "está firmado por el propio servidor"
                else "Android no confía en quien lo firma"
            failure != null -> "la conexión segura ha fallado"
            else -> null
        }
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(leaf.encoded).joinToString(":") { "%02X".format(it) }
        return Cert(commonName(leaf.subjectX500Principal.name), commonName(leaf.issuerX500Principal.name), names,
            leaf.notBefore.time, leaf.notAfter.time, problem, protocol, hash)
    }

    private fun altNames(c: X509Certificate): List<String> = runCatching {
        c.subjectAlternativeNames.orEmpty().mapNotNull { e -> (e.getOrNull(1) as? String)?.takeIf { e[0] == 2 || e[0] == 7 } }
    }.getOrDefault(emptyList()).map { n -> n.filter { !it.isISOControl() } }

    internal fun commonName(dn: String): String =
        (Regex("(?:^|,)CN=((?:\\\\.|[^,\\\\])*)").find(dn) ?: Regex("(?:^|,)O=((?:\\\\.|[^,\\\\])*)").find(dn))
            ?.groupValues?.get(1)?.replace("\\", "")?.filter { !it.isISOControl() } ?: dn.take(80)

    /** `*.ejemplo.com` vale para un solo nivel: `web.ejemplo.com`, no `a.web.ejemplo.com`. */
    internal fun matches(host: String, names: List<String>): Boolean = names.any { n ->
        n.equals(host, true) || (n.startsWith("*.") && host.substringAfter('.', "").let { '.' in it && it.equals(n.drop(2), true) })
    }

    private fun systemTrust(): X509TrustManager {
        val f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        f.init(null as KeyStore?)
        return f.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    /** Delega siempre en el sistema y vuelve a lanzar su rechazo: nunca acepta por su cuenta. */
    private class Spy(private val system: X509TrustManager) : X509ExtendedTrustManager() {
        var chain: List<X509Certificate>? = null
        var rejected: CertificateException? = null

        private inline fun check(c: Array<X509Certificate>, verify: () -> Unit) {
            chain = c.toList()
            try { verify() } catch (e: CertificateException) { rejected = e; throw e }
        }

        override fun checkServerTrusted(c: Array<X509Certificate>, auth: String) = check(c) { system.checkServerTrusted(c, auth) }
        override fun checkServerTrusted(c: Array<X509Certificate>, auth: String, s: Socket) = check(c) {
            if (system is X509ExtendedTrustManager) system.checkServerTrusted(c, auth, s) else system.checkServerTrusted(c, auth)
        }
        override fun checkServerTrusted(c: Array<X509Certificate>, auth: String, e: SSLEngine) = check(c) {
            if (system is X509ExtendedTrustManager) system.checkServerTrusted(c, auth, e) else system.checkServerTrusted(c, auth)
        }
        override fun checkClientTrusted(c: Array<X509Certificate>, auth: String) = system.checkClientTrusted(c, auth)
        override fun checkClientTrusted(c: Array<X509Certificate>, auth: String, s: Socket) = system.checkClientTrusted(c, auth)
        override fun checkClientTrusted(c: Array<X509Certificate>, auth: String, e: SSLEngine) = system.checkClientTrusted(c, auth)
        override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
    }

    // ------------------------------------------------------------ ping, encendido y direcciones propias

    data class Ping(val sent: Int, val received: Int, val times: List<Double>)

    /** Lee la salida de `/system/bin/ping`. null = no se entiende. */
    fun parsePing(text: String): Ping? {
        val m = Regex("(\\d+) packets transmitted, (\\d+) received").find(text) ?: return null
        val times = Regex("time=([0-9.]+) ms").findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        return Ping(m.groupValues[1].toInt(), m.groupValues[2].toInt(), times)
    }

    fun ping(host: String, count: Int = 4): Ping {
        require(ServerRules.validHost(host))
        InetAddress.getByName(host)
        val v6 = ':' in host
        val p = ProcessBuilder(if (v6) "/system/bin/ping6" else "/system/bin/ping", "-c", "$count", "-i", "0.3", "-W", "2", host)
            .redirectErrorStream(true).start()
        try {
            p.outputStream.close()
            val reader = Executors.newSingleThreadExecutor { r -> Thread(r, "red-ping").apply { isDaemon = true } }
            val text = try {
                reader.submit(Callable { String(p.inputStream.readNBytesCompat(16_384)) }).get(12, TimeUnit.SECONDS)
            } finally { reader.shutdownNow() }
            return parsePing(text) ?: throw Bad("Android no ha dejado hacer ping")
        } finally { p.destroy() }
    }

    private fun InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val b = ByteArray(2048)
        while (out.size() < max) { val n = read(b); if (n < 0) break; out.write(b, 0, n) }
        return out.toByteArray()
    }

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
