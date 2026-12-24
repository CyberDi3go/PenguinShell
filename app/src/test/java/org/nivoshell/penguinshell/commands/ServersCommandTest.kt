// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.commands

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.nivoshell.penguinshell.core.CommandResult
import org.nivoshell.penguinshell.sysadmin.AdminStore

class ServersCommandTest {
    @get:Rule val folder = TemporaryFolder()
    private val c = ServersCommand()

    @Test fun altaConexionYBorradoDesdeLaLinea() {
        val store = AdminStore(folder.newFolder())
        fun run(vararg a: String): CommandResult = c.handle(a.toList(), store)
        assertEquals("servidores", run().actionArg)
        assertNotEquals(0, run("web").exitCode)
        assertEquals(0, run("añadir", "Web", "admin@192.168.1.10:2222").exitCode)
        val s = store.state.value.servers.find("web")!!
        assertEquals(listOf("192.168.1.10", "admin", 2222), listOf(s.host, s.user, s.port))
        assertEquals("ir\tweb\tconectar\t", run("web").actionArg)
        assertEquals("ir\tweb\tresumen\t", run("WEB", "resumen").actionArg)
        assertEquals("ir\tweb\tejecutar\tdf -h", run("web", "ejecutar", "df", "-h").actionArg)
        assertNotEquals(0, run("web", "ejecutar").exitCode)
        assertNotEquals(0, run("web", "encender").exitCode)
        assertNotEquals(0, run("web", "nada").exitCode)
        assertTrue(run("lista").lines.single().text.contains("admin@192.168.1.10:2222"))
        assertEquals(0, run("borrar", "web").exitCode)
        assertTrue(store.state.value.servers.servers.isEmpty())
    }

    @Test fun formasDeEscribirElEquipo() {
        fun t(x: String) = ServersCommand.parseTarget("a", x)
        assertEquals(22, t("nas.local")!!.port)
        assertEquals("2001:db8::1", t("root@2001:db8::1")!!.host)
        assertEquals(2022, t("root@[2001:db8::1]:2022")!!.port)
        for (bad in listOf("a@b:x", "a@b:99999", "-oX", "a b", "")) assertNull(bad, t(bad))
    }
}
