// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubnetMathTest {
    private fun net(text: String) = requireNotNull(SubnetMath.parse(text)) { text }

    @Test fun ordinaryIpv4Subnet() {
        val n = net("192.168.10.77/26")
        assertEquals("192.168.10.64", n.text(n.network))
        assertEquals("192.168.10.127", n.text(n.broadcast!!))
        assertEquals("192.168.10.65", n.text(n.firstHost))
        assertEquals("192.168.10.126", n.text(n.lastHost))
        assertEquals("255.255.255.192", n.text(n.mask))
        assertEquals("0.0.0.63", n.text(n.wildcard))
        assertEquals(62, n.hosts.toInt())
        assertEquals("192.168.10.77/26", n.toString())
        assertEquals(n, net(" 192.168.10.77   255.255.255.192 "))
        assertEquals(n, net("192.168.10.77/255.255.255.192"))
        assertTrue(SubnetMath.parseV4("192.168.10.100")!! in n)
        assertFalse(SubnetMath.parseV4("192.168.10.128")!! in n)
    }

    @Test fun edgesOfIpv4() {
        assertEquals(2, net("10.0.0.0/31").hosts.toInt())
        assertNull(net("10.0.0.0/31").broadcast)
        assertEquals(1, net("10.0.0.9/32").hosts.toInt())
        val all = net("1.2.3.4/0")
        assertEquals("0.0.0.0", all.text(all.network))
        assertEquals("255.255.255.255", all.text(all.last))
        assertEquals("0.0.0.0", all.text(all.mask))
        assertEquals(4294967294L, all.hosts.toLong())
    }

    @Test fun ipv6UsesTheShortForm() {
        val n = net("2001:DB8:0:0:1:0:0:1/64")
        assertEquals("2001:db8::1:0:0:1", n.text(n.address))
        assertEquals("2001:db8::", n.text(n.network))
        assertEquals("2001:db8::ffff:ffff:ffff:ffff", n.text(n.last))
        assertNull(n.broadcast)
        assertEquals("2^64", SubnetMath.describe(n).first { it.label == "Equipos" }.text)
        assertEquals("::", net("::/0").let { it.text(it.address) })
        assertEquals("1::", net("1::/16").let { it.text(it.address) })
        // One lone zero group is not shortened.
        assertEquals("1:0:2:3:4:5:6:7", net("1:0:2:3:4:5:6:7/128").let { it.text(it.address) })
        assertEquals("::ffff:102:304", net("::ffff:1.2.3.4/128").let { it.text(it.address) })
    }

    @Test fun malformedInputIsNotAnAddress() {
        for (text in listOf("", "/", "10.0.0.0", "10.0.0/8", "10.0.0.256/8", "10.0.0.1/33", "10.0.0.1/-1", "10.0.0.1/",
            "010.0.0.1/8", "10.0.0.1/255.0.255.0", "10.0.0.1/1.2.3", "1::2::3/64", ":1/64", "1:2:3:4:5:6:7:8::/64",
            "12345::/16", "g::/16", "+1::/16", "::1/129", "::1 64", "a b", "1/2/3", "9".repeat(100), "::1.2.3.4.5/9")) {
            assertNull(text, SubnetMath.parse(text))
        }
    }

    @Test fun splitAndKind() {
        val parts = net("10.1.0.0/22").split(24)
        assertEquals(listOf("10.1.0.0/24", "10.1.1.0/24", "10.1.2.0/24", "10.1.3.0/24"), parts.map { it.toString() })
        assertEquals(5, net("::/0").split(64, 5).size)
        assertTrue(net("10.0.0.0/24").split(23).isEmpty())
        assertEquals("Privada", SubnetMath.kind(net("172.31.4.4/24")))
        assertEquals("Pública", SubnetMath.kind(net("172.32.4.4/24")))
        assertEquals("Pública", SubnetMath.kind(net("10.0.0.0/7")))
        assertEquals("Enlace local", SubnetMath.kind(net("fe80::1/64")))
    }

    @Test fun quickAnswersNeedAClearFormat() {
        fun first(q: String) = MobileQuickAnswers.of(q).firstOrNull()?.text
        for (name in listOf("", "7", "2048", "whatsapp", "1.1.1.1", "k-9 mail", "f1 tv", "puerto", "http", "exit", "3d", "365 tv")) {
            assertTrue(name, MobileQuickAnswers.of(name).isEmpty())
        }
        assertEquals("10.0.4.0/22", first("10.0.5.9/22"))
        assertEquals("4", first("2+2"))
        assertEquals("52.5", first("15% de 350"))
        assertEquals("HTTPS", first("puerto 443"))
        assertEquals("22", first("puerto ssh"))
        assertEquals("5432", first("port postgre"))
        assertTrue(first("http 502")!!.startsWith("Bad Gateway"))
        assertTrue(first("exit 137")!!.startsWith("SIGKILL"))
        assertNull(first("exit 200"))
        assertNull(first("http 299"))
        assertNotNull(first("0xFF"))
        assertNotNull(first("12 GiB / 100 Mbps"))
        assertNotNull(first("chmod 750"))
        assertNotNull(first("unix 1700000000"))
    }

    @Test fun placesMatchByNameAndByWord() {
        fun ids(q: String) = SearchPlaces.matching(q).map { it.id }
        assertEquals("wifi", ids("wi-fi").first())
        assertEquals("wifi", ids("wifi").first())
        assertEquals("battery", ids("bater").first())
        assertEquals("developer", ids("adb").first())
        assertEquals("terminal", ids("consola").first())
        assertEquals("developer", ids("opciones desarr").first())
        assertTrue(ids("a").isEmpty() && ids("   ").isEmpty() && ids("zzz").isEmpty())
        assertTrue(ids("red").size <= 3)
    }
}
