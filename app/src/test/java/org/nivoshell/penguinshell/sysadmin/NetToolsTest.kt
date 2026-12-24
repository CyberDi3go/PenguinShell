// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class NetToolsTest {
    @Test fun puertosDeVerdad() {
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { open ->
            val closed = ServerSocket(0).use { it.localPort }
            val r = NetProbe.tcpAll("127.0.0.1", listOf(open.localPort, closed), 1_000)
            assertTrue(r.getValue(open.localPort).up)
            assertEquals("puerto cerrado", r.getValue(closed).problem)
            val h = NetProbe.health(Server("x", "127.0.0.1", port = open.localPort, watch = listOf(closed)))
            assertTrue(h.ssh.up); assertFalse(h.allUp)
        }
    }

    @Test fun encendidoPorRed() {
        val p = NetProbe.magicPacket("AA:BB:CC:DD:EE:01")
        assertEquals(102, p.size)
        assertTrue(p.take(6).all { it == 0xff.toByte() })
        assertArrayEquals(p.copyOfRange(6, 12), p.copyOfRange(96, 102))
        assertEquals(0x01.toByte(), p[101])
    }

    @Test fun laPestañaDeRedNoInterpretaLoQueSeEscribe() {
        assertTrue(ServerScripts.net(listOf("dns", "ejemplo.com")).startsWith("red dns ejemplo.com\n"))
        assertTrue(ServerScripts.net(listOf("ping", "x; rm -rf ~")).startsWith("red ping 'x; rm -rf ~'\n"))
    }
}
