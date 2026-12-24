// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import org.nivoshell.penguinshell.ui.settings.SubnetMath
import java.net.InetAddress
import java.util.Locale

/** Las herramientas de red como texto: las usan la orden `red` y la pestaña Red del panel. */
class NetTools(private val dns: (name: String, type: DnsWire.Type) -> ByteArray?) {

    data class Out(val lines: List<String>, val ok: Boolean = true)

    companion object {
        const val USAGE = "red [ping|dns|puertos|cert|web|subred|encender|ip] <equipo>"
        /** Puertos que se miran si no se dice cuáles, con su uso habitual. */
        val COMMON = linkedMapOf(
            21 to "FTP", 22 to "SSH", 25 to "correo", 53 to "DNS", 80 to "web", 110 to "POP3", 143 to "IMAP",
            443 to "web segura", 445 to "archivos Windows", 465 to "correo", 587 to "correo", 993 to "IMAP",
            1433 to "SQL Server", 3000 to "aplicación web", 3306 to "MySQL", 3389 to "escritorio Windows",
            5432 to "PostgreSQL", 5900 to "VNC", 6379 to "Redis", 8006 to "Proxmox", 8080 to "web",
            8443 to "web segura", 9090 to "Cockpit", 9100 to "impresora", 27017 to "MongoDB",
        )
        const val MAX_PORTS = 256

        /** «22,80,8000-8010» → lista de puertos, o null si no vale o son demasiados. */
        fun portList(text: String): List<Int>? {
            val out = LinkedHashSet<Int>()
            for (part in text.split(',').filter { it.isNotBlank() }) {
                val ends = part.trim().split('-')
                val a = ends[0].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
                val b = if (ends.size == 1) a else if (ends.size == 2) ends[1].toIntOrNull()?.takeIf { it in a..65535 } ?: return null else return null
                if (b - a >= MAX_PORTS) return null
                out += a..b
                if (out.size > MAX_PORTS) return null
            }
            return out.toList().ifEmpty { null }
        }

        /** «https://ejemplo.com/x» o «ejemplo.com» → ejemplo.com, para no obligar a borrar nada al pegar. */
        fun hostOf(text: String): String? {
            val t = text.trim()
            val host = if ("://" in t) NetProbe.webUrl(t)?.host else t.removeSuffix("/")
            return host?.removeSurrounding("[", "]")?.takeIf { ServerRules.validHost(it) }
        }

        private fun fail(text: String) = Out(listOf(text), false)
        private fun ms(v: Double) = String.format(Locale.ROOT, if (v < 10) "%.1f" else "%.0f", v).replace('.', ',') + " ms"
        private fun date(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            .let { "%02d/%02d/%04d".format(it.dayOfMonth, it.monthValue, it.year) }
        fun duration(seconds: Long): String = when {
            seconds >= 86_400 -> "${seconds / 86_400} d"
            seconds >= 3_600 -> "${seconds / 3_600} h"
            seconds >= 60 -> "${seconds / 60} min"
            else -> "$seconds s"
        }
    }

    fun run(args: List<String>): Out {
        val verb = args.firstOrNull()?.lowercase() ?: return Out(help())
        val rest = args.drop(1)
        if (verb == "ayuda" || verb == "help") return Out(help())
        if (verb == "ip") return ip()
        if (verb == "subred" || verb == "subnet") return subnet(rest.joinToString(" "))
        val known = verb in setOf("ping", "dns", "puertos", "ports", "cert", "web", "http", "encender", "wol")
        if (!known) {
            // «red ejemplo.com»: lo más útil de una vez.
            val host = hostOf(verb) ?: return fail("no conozco '$verb'. Usa: $USAGE")
            return if (rest.isEmpty()) overview(host) else fail("usa: $USAGE")
        }
        val target = rest.firstOrNull() ?: return fail("falta el equipo. Ejemplo: red $verb ${if (verb in setOf("encender", "wol")) "AA:BB:CC:DD:EE:FF" else "ejemplo.com"}")
        return try {
            when (verb) {
                "encender", "wol" -> wake(target)
                "web", "http" -> web(target)
                else -> {
                    val host = hostOf(target.substringBeforePort(verb)) ?: return fail("'${target.take(60)}' no es una dirección válida")
                    when (verb) {
                        "ping" -> ping(host)
                        "dns" -> dns(host, rest.drop(1))
                        "cert" -> cert(host, rest.getOrNull(1) ?: target.portAfter())
                        else -> ports(host, rest.drop(1).joinToString(","))
                    }
                }
            }
        } catch (e: NetProbe.Bad) { fail(e.message.orEmpty()) }
        catch (e: javax.net.ssl.SSLException) { fail("la conexión segura ha fallado. Prueba: red cert ${hostOf(target) ?: target.take(60)}") }
        catch (e: Exception) { fail(NetProbe.problem(e)) }
    }

    // `cert ejemplo.com:8443` es como lo escribe todo el mundo; una IPv6 lleva varios «:» y se deja igual.
    private fun String.substringBeforePort(verb: String) =
        if (verb == "cert" && "://" !in this && count { it == ':' } == 1) substringBefore(':') else this
    private fun String.portAfter(): String? = if ("://" !in this && count { it == ':' } == 1) substringAfter(':') else null

    fun help(): List<String> = listOf(
        "red ejemplo.com              nombre, ping, web y certificado de una vez",
        "red ping ejemplo.com         si contesta y cuánto tarda",
        "red dns ejemplo.com mx       consulta DNS (a, aaaa, mx, txt, ns, cname, soa, srv, caa)",
        "red dns 9.9.9.9              nombre que corresponde a una IP",
        "red puertos 10.0.0.5         puertos habituales abiertos",
        "red puertos 10.0.0.5 22,8000-8010",
        "red cert ejemplo.com         caducidad y emisor del certificado",
        "red web https://ejemplo.com  código, tiempos y cabeceras",
        "red subred 10.0.5.9/22       calcula la red, los equipos y la máscara",
        "red encender AA:BB:CC:DD:EE:FF  enciende un equipo de tu red",
        "red ip                       direcciones de este móvil",
    )

    /** Solo cálculo: no abre ninguna conexión. */
    private fun subnet(text: String): Out {
        val net = SubnetMath.parse(text) ?: return fail("escribe una dirección con su máscara. Ejemplo: red subred 192.168.1.10/24")
        val rows = SubnetMath.describe(net)
        val width = rows.maxOf { it.label.length } + 2
        return Out(rows.map { it.label.padEnd(width) + it.text })
    }

    private fun overview(host: String): Out {
        val out = ArrayList<String>()
        fun part(title: String, block: () -> Out) {
            val r = try { block() } catch (e: NetProbe.Bad) { fail(e.message.orEmpty()) } catch (e: Exception) { fail(NetProbe.problem(e)) }
            out += (if (out.isEmpty()) "" else "\n") + "\u001b[1m$title\u001b[0m"
            out += r.lines.map { "  $it" }
        }
        try { InetAddress.getByName(host) } catch (_: Exception) { return fail("$host: no se encuentra ese nombre") }
        part("Nombre") { dns(host, emptyList()) }
        part("Ping") { ping(host) }
        part("Web") { val w = NetProbe.web(NetProbe.webUrl("https://" + if (':' in host) "[$host]" else host)!!); Out(listOf(status(w))) }
        part("Certificado") { cert(host, null).let { it.copy(lines = it.lines.take(2)) } }
        return Out(out)
    }

    private fun ping(host: String): Out {
        val p = NetProbe.ping(host)
        if (p.received == 0) return fail("$host no contesta al ping (algunos equipos lo tienen desactivado)")
        val t = p.times.ifEmpty { listOf(0.0) }
        return Out(listOf("$host contesta: ${p.received} de ${p.sent}",
            "media ${ms(t.average())} · mínimo ${ms(t.min())} · máximo ${ms(t.max())}"))
    }

    private fun dns(host: String, types: List<String>): Out {
        val literal = host.all { it.isDigit() || it == '.' } || ':' in host
        if (literal) {
            val a = DnsWire.parse(dns(DnsWire.reverseName(InetAddress.getByName(host).address), DnsWire.Type.PTR) ?: return fail("sin respuesta del DNS"))
                ?: return fail("respuesta DNS que no se entiende")
            return if (a.records.isEmpty()) fail("$host no tiene nombre asignado") else Out(a.records.map { it.value })
        }
        val wanted = if (types.isEmpty()) listOf(DnsWire.Type.A, DnsWire.Type.AAAA)
            else types.map { t -> DnsWire.Type.entries.firstOrNull { it.name.equals(t, true) } ?: return fail("tipo desconocido: ${t.take(10)}") }.take(4)
        val rows = ArrayList<DnsWire.Record>()
        var why: String? = null
        for (type in wanted) {
            val a = dns(host, type)?.let { DnsWire.parse(it) }
            if (a == null) { why = "sin respuesta del DNS"; continue }
            DnsWire.error(a.code)?.let { why = it }
            rows += a.records
        }
        if (rows.isEmpty()) return fail("$host: ${why ?: "no tiene registros ${wanted.joinToString("/") { it.name }}"}")
        return Out(rows.distinct().map { "${it.type.padEnd(6)}${it.value}  (${duration(it.ttl)})" })
    }

    private fun ports(host: String, list: String): Out {
        val ports = if (list.isBlank()) COMMON.keys.toList() else portList(list) ?: return fail("puertos no válidos (máximo $MAX_PORTS). Ejemplo: 22,80,8000-8010")
        val r = NetProbe.tcpAll(host, ports, timeout = 2_000)
        r.values.firstOrNull()?.problem?.takeIf { p -> r.values.all { it.problem == p } && p == "no se encuentra ese nombre" }?.let { return fail("$host: $it") }
        val open = r.filterValues { it.up }
        val lines = open.map { (p, v) -> "\u001b[32m●\u001b[0m ${p.toString().padEnd(6)}${COMMON[p].orEmpty().padEnd(20)}${v.ms} ms" }
        val closed = r.values.count { it.problem == "puerto cerrado" }
        val silent = r.size - open.size - closed
        return Out(lines + "${open.size} abiertos · $closed cerrados · $silent sin respuesta", open.isNotEmpty())
    }

    private fun cert(host: String, port: String?): Out {
        val p = port?.let { it.toIntOrNull()?.takeIf { n -> n in 1..65535 } ?: return fail("puerto no válido") } ?: 443
        val c = NetProbe.cert(host, p)
        val days = c.daysLeft(System.currentTimeMillis())
        val color = if (c.problem != null || days < 0) 31 else if (days < 21) 33 else 32
        val state = if (c.problem != null) "problema: ${c.problem}" else "válido"
        val left = if (days < 0) "caducó hace ${-days} días" else "caduca en $days días"
        val names = c.names.take(6).joinToString(", ") + if (c.names.size > 6) " y ${c.names.size - 6} más" else ""
        return Out(listOfNotNull("\u001b[${color}m●\u001b[0m $state", "$left (${date(c.until)})", "para: ${c.subject}",
            names.takeIf { it.isNotEmpty() }?.let { "nombres: $it" }, "emisor: ${c.issuer}", c.protocol?.let { "protocolo: $it" },
            "huella SHA-256: ${c.sha256}"), c.problem == null)
    }

    private fun status(w: NetProbe.Web): String {
        val color = when (w.status / 100) { 2 -> 32; 3 -> 36; 4 -> 33; else -> 31 }
        return "\u001b[${color}m${w.status}\u001b[0m ${w.reason} · ${w.totalMs} ms"
    }

    private fun web(target: String): Out {
        val u = NetProbe.webUrl(target.trim()) ?: return fail("'${target.take(60)}' no es una dirección web válida")
        val w = NetProbe.web(u)
        val steps = listOfNotNull("DNS ${w.dnsMs}", "conexión ${w.connectMs}", w.tlsMs?.let { "cifrado $it" }, "respuesta ${w.firstByteMs}")
        val keep = listOf("location", "server", "content-type", "content-length", "cache-control", "strict-transport-security")
        return Out(listOf(status(w), steps.joinToString(" · ") + " (ms)" + (w.tls?.let { " · $it" } ?: "")) +
            keep.mapNotNull { k -> w.header(k)?.let { "$k: ${it.take(200)}" } }, w.status < 400)
    }

    private fun wake(target: String): Out {
        val mac = ServerRules.mac(target) ?: return fail("la dirección física tiene la forma AA:BB:CC:DD:EE:FF")
        NetProbe.wake(mac)
        return Out(listOf("Señal de encendido enviada a $mac. Puede tardar un minuto en contestar."))
    }

    private fun ip(): Out {
        val all = NetProbe.localAddresses()
        if (all.isEmpty()) return fail("este móvil no está conectado a ninguna red")
        return Out(all.map { "${it.card.padEnd(10)}${it.address}/${it.prefix}" })
    }
}
