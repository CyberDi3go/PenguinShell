// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import kotlin.concurrent.thread

class NetToolsTest {
    private fun name(s: String) = s.split('.').fold(ByteArray(0)) { a, l -> a + l.length.toByte() + l.toByteArray() } + 0
    private fun reply(code: Int, vararg records: Pair<Int, ByteArray>): ByteArray = ByteArrayOutputStream().apply {
        fun u16(v: Int) { write(v shr 8); write(v) }
        u16(7); u16(0x8180 or code); u16(1); u16(records.size); u16(0); u16(0)
        write(name("example.com")); u16(1); u16(1)
        for ((type, data) in records) { u16(0xc00c); u16(type); u16(1); u16(0); u16(300); u16(data.size); write(data) }
    }.toByteArray()

    @Test fun leeLosTiposHabituales() {
        val a = DnsWire.parse(reply(0,
            1 to byteArrayOf(93, 184.toByte(), 1, 2),
            15 to byteArrayOf(0, 10, 4) + "mail".toByteArray() + byteArrayOf(0xc0.toByte(), 12),
            16 to byteArrayOf(5) + "hola\u0007".toByteArray(),
            257 to byteArrayOf(0, 5) + "issue".toByteArray() + "le.org".toByteArray()))!!
        assertEquals(listOf("93.184.1.2", "10 mail.example.com", "hola", "0 issue \"le.org\""), a.records.map { it.value })
        assertEquals(300L, a.records[0].ttl)
        assertEquals(3, DnsWire.parse(reply(3))!!.code)
    }

    @Test fun unaRespuestaCortadaOMalaNoRompeNada() {
        val ok = reply(0, 1 to byteArrayOf(1, 2, 3, 4), 15 to byteArrayOf(0, 1) + name("a.b"))
        for (n in 0 until ok.size) assertNull("cortada en $n", DnsWire.parse(ok.copyOf(n)))
        val loop = reply(0, 5 to byteArrayOf(0xc0.toByte(), 45))
        DnsWire.parse(loop)
        val random = java.util.Random(4)
        repeat(20_000) { val b = ok.copyOf(); repeat(4) { b[random.nextInt(b.size)] = random.nextInt().toByte() }; DnsWire.parse(b) }
    }

    @Test fun nombresInversos() {
        assertEquals("10.1.168.192.in-addr.arpa", DnsWire.reverseName(InetAddress.getByName("192.168.1.10").address))
        val six = DnsWire.reverseName(InetAddress.getByName("2001:db8::567:89ab").address)
        assertEquals("b.a.9.8.7.6.5.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.0.8.b.d.0.1.0.0.2.ip6.arpa", six)
    }

    @Test fun entradasDelUsuario() {
        assertEquals(listOf(22, 80, 81, 82), NetTools.portList("22,80-82,80"))
        for (bad in listOf("", "0", "80-", "90-80", "1-65535", "a")) assertNull(bad, NetTools.portList(bad))
        assertEquals("ejemplo.com", NetTools.hostOf("https://ejemplo.com/ruta?x"))
        assertNull(NetTools.hostOf("-f"))
        assertNull(NetTools.hostOf("a b"))
        val t = NetTools { _, _ -> null }
        for (bad in listOf(listOf("ping", "-f"), listOf("dns"), listOf("puertos", "localhost", "x"), listOf("encender", "zz"), listOf("web", "file:///etc/passwd")))
            assertFalse(bad.toString(), t.run(bad).ok)
        assertTrue(t.run(emptyList()).lines.isNotEmpty())
    }

    @Test fun consultaDnsCompleta() {
        val t = NetTools { n, type -> assertEquals("example.com", n); if (type == DnsWire.Type.A) reply(0, 1 to byteArrayOf(1, 2, 3, 4)) else reply(0) }
        assertEquals(listOf("A     1.2.3.4  (5 min)"), t.run(listOf("dns", "example.com")).lines)
        assertTrue(NetTools { _, _ -> reply(3) }.run(listOf("dns", "no.example")).lines.single().contains("no existe"))
    }

    @Test fun puertosDeVerdad() {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { open ->
            val closed = ServerSocket(0).use { it.localPort }
            val r = NetProbe.tcpAll("127.0.0.1", listOf(open.localPort, closed), 1_000)
            assertTrue(r.getValue(open.localPort).up)
            assertEquals("puerto cerrado", r.getValue(closed).problem)
            val h = NetProbe.health(Server("x", "127.0.0.1", port = open.localPort, watch = listOf(closed)))
            assertTrue(h.ssh.up); assertFalse(h.allUp)
            assertTrue(NetTools { _, _ -> null }.run(listOf("puertos", "127.0.0.1", "${open.localPort},$closed")).lines.last().startsWith("1 abiertos · 1 cerrados"))
        }
    }

    @Test fun webDeVerdad() {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { s ->
            var seen = ""
            thread(isDaemon = true) {
                s.accept().use { c ->
                    val r = c.getInputStream().bufferedReader()
                    seen = generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.joinToString("\n")
                    c.getOutputStream().write("HTTP/1.1 301 Moved\r\nLocation: https://x/\r\nServer: a\u001b[31mb\r\n\r\n".toByteArray())
                }
            }
            val w = NetProbe.web(URI("http://127.0.0.1:${s.localPort}/"))
            assertEquals(301, w.status)
            assertEquals("https://x/", w.header("location"))
            assertFalse("sin códigos de control del servidor", w.header("server")!!.contains('\u001b'))
            assertFalse(seen, seen.contains("Penguin", true))
        }
    }

    @Test fun calculoDeSubred() {
        val r = NetTools { _, _ -> error("no debe consultar nada") }.run(listOf("subred", "10.0.5.9/22"))
        assertTrue(r.ok)
        val text = r.lines.joinToString("\n")
        assertTrue(text, text.contains("10.0.4.0/22") && text.contains("1022") && text.contains("255.255.252.0"))
        assertFalse(NetTools { _, _ -> null }.run(listOf("subred", "hola")).ok)
    }

    @Test fun encendidoPorRed() {
        val p = NetProbe.magicPacket("AA:BB:CC:DD:EE:01")
        assertEquals(102, p.size)
        assertTrue(p.take(6).all { it == 0xff.toByte() })
        assertArrayEquals(p.copyOfRange(6, 12), p.copyOfRange(96, 102))
        assertEquals(0x01.toByte(), p[101])
    }

    @Test fun certificados() {
        assertTrue(NetProbe.matches("a.ejemplo.com", listOf("*.ejemplo.com")))
        assertFalse(NetProbe.matches("a.b.ejemplo.com", listOf("*.ejemplo.com")))
        assertFalse(NetProbe.matches("ejemplo.com", listOf("*.ejemplo.com")))
        assertTrue(NetProbe.matches("Ejemplo.com", listOf("ejemplo.com")))
    }

    @Test fun resultadoDelPing() {
        val p = NetProbe.parsePing("64 bytes from 1.1.1.1: icmp_seq=1 ttl=57 time=10.5 ms\n64 bytes from 1.1.1.1: icmp_seq=2 ttl=57 time=12 ms\n\n--- 1.1.1.1 ping statistics ---\n4 packets transmitted, 2 received, 50% packet loss, time 3004ms")!!
        assertEquals(listOf(4, 2), listOf(p.sent, p.received))
        assertEquals(listOf(10.5, 12.0), p.times)
        assertNull(NetProbe.parsePing("ping: unknown host"))
    }
}
