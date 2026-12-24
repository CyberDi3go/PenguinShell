// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.sysadmin

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class ServerBookTest {
    @get:Rule val folder = TemporaryFolder()
    private val web = Server("web", "192.168.1.10", "admin", 2222, "Casa", watch = listOf(80, 443), mac = "AA:BB:CC:DD:EE:FF")
    private val db = Server("db", "db.example.com", jump = "web", key = "~/.ssh/id_db")
    private fun book(vararg s: Server) = s.fold(ServerBook()) { b, x -> b.put(x).also { assertNull(it.second) }.first }

    @Test fun loGuardadoVuelveIgual() {
        val b = book(web, db)
        assertEquals(b, ServerBook.decode(b.encode()))
    }

    @Test fun unFicheroAjenoNoSeInterpretaComoVacio() {
        assertNull(ServerBook.decode(""))
        assertNull(ServerBook.decode("penguinshell-servidores 2\nweb\t1.1.1.1"))
        assertNull(SnippetBook.decode("otra cosa"))
    }

    @Test fun nadaQuePuedaInyectarOpcionesDeSshSeAcepta() {
        for (bad in listOf("-oProxyCommand=x", "web\nProxyCommand x", "Web", "a b", "", "*"))
            assertNotNull(bad, ServerBook().put(web.copy(name = bad)).second)
        for (bad in listOf("-oProxyCommand=x", "a b", "a;b", "1.2.3.400", "1.2.3", "a..b", "h\nUser root", "", "\$(id)", "a:b"))
            assertNotNull(bad, ServerBook().put(web.copy(host = bad)).second)
        for (bad in listOf("-l", "a b", "a\nb", "%r"))
            assertNotNull(bad, ServerBook().put(web.copy(user = bad)).second)
        for (bad in listOf("id_rsa", "~/../x", "~/a b", "~/a\nb", "%d/x"))
            assertNotNull(bad, ServerBook().put(web.copy(key = bad)).second)
        for (bad in listOf(0, 65536)) assertNotNull(ServerBook().put(web.copy(port = bad)).second)
    }

    @Test fun direccionesHabituales() {
        for (ok in listOf("10.0.0.1", "nas", "nas.local", "xn--mxico-bsa.com", "2001:db8::1", "fe80::1%wlan0", "mi_host"))
            assertTrue(ok, ServerRules.validHost(ok))
    }

    @Test fun losSaltosNoFormanCirculosNiSeRompenAlRenombrar() {
        val b = book(web, db)
        assertNotNull(b.put(web.copy(jump = "db"), "web").second)
        assertNotNull(b.put(web.copy(jump = "web"), "web").second)
        assertNotNull(b.put(Server("x", "x.org", jump = "falta")).second)
        assertNotNull("tiene quien pasa por él", b.remove("web").second)
        val renamed = b.put(web.copy(name = "puerta"), "web")
        assertNull(renamed.second)
        assertEquals("puerta", renamed.first.find("db")!!.jump)
        assertNull(renamed.first.find("web"))
        assertEquals(renamed.first, ServerBook.decode(renamed.first.encode()))
    }

    @Test fun nombreRepetidoNoPisaAlOtro() {
        assertNotNull(book(web, db).put(Server("web", "otro.org")).second)
        assertNotNull(book(web, db).put(db.copy(name = "web", jump = ""), "db").second)
    }

    @Test fun laConfiguracionDeSshSeIncluyeUnaSolaVezYAlPrincipio() {
        val mine = "Host *\n  User yo\n"
        val once = SshConfig.withInclude(mine)!!
        assertTrue(once.startsWith(SshConfig.BEGIN))
        assertTrue(once.endsWith(mine))
        assertNull(SshConfig.withInclude(once))
        val text = SshConfig.render(book(web, db))
        assertTrue(text.contains("Host db\n    HostName db.example.com\n    Port 22\n    ProxyJump web\n    IdentityFile ~/.ssh/id_db\n"))
    }

    @Test fun elAlmacenGuardaYNoPisaLoQueNoEntiende() {
        val dir = folder.newFolder("a")
        val store = AdminStore(dir)
        assertNull(store.servers { it.put(web) })
        assertNull(store.snippets { it.put(Snippet("Uno", "df -h | sort")) })
        val again = AdminStore(dir).state.value
        assertEquals(listOf(web), again.servers.servers)
        assertEquals("df -h | sort", again.snippets.mine.single().command)
        assertNull(again.problem)

        val file = File(dir, "servidores.txt").apply { writeText("de una versión futura") }
        val broken = AdminStore(dir)
        assertEquals(AdminStore.UNREADABLE, broken.state.value.problem)
        assertEquals(AdminStore.UNREADABLE, broken.servers { it.put(db) })
        assertEquals("de una versión futura", file.readText())
        assertNull("lo demás sigue funcionando", broken.snippets { it.put(Snippet("Dos", "uptime")) })
    }

    @Test fun unErrorNoCambiaNada() {
        val store = AdminStore(folder.newFolder("b"))
        assertNull(store.servers { it.put(web) })
        assertNotNull(store.servers { it.put(web) })
        assertEquals(1, store.state.value.servers.servers.size)
    }

    @Test fun ordenesFavoritas() {
        val (b, why) = SnippetBook().put(Snippet(" Web ", " systemctl restart nginx "))
        assertNull(why)
        assertEquals(Snippet("Web", "systemctl restart nginx"), b.mine.single())
        assertNotNull(b.put(Snippet("Web", "x")).second)
        assertNotNull(b.put(Snippet("Dos", "a\nb")).second)
        assertNull(b.put(Snippet("Web", "otra"), b.mine.single()).second)
        assertTrue(SnippetBook.INCLUDED.flatMap { it.second }.all { SnippetBook().put(it).second == null })
    }

    /** Todo guion tiene que ser sintaxis válida de `sh`, también con comillas y símbolos en la orden. */
    @Test fun losGuionesSonShValido() {
        for (a in ServerAction.entries) for (s in listOf(web, db)) {
            val script = ServerScripts.tab(s, a, "echo 'hola' \"\$HOME\" `id`; ls | wc -l")
            val f = Files.createTempFile("guion", ".sh").toFile().apply { writeText(script); deleteOnExit() }
            val p = ProcessBuilder("sh", "-n", f.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            assertEquals("$a: $out", 0, p.waitFor())
        }
    }

    /** Con un `ssh` falso que ejecuta en local como haría sshd: la orden llega tal cual, sin ampliarse antes. */
    @Test fun laOrdenLlegaEnteraAlServidor() {
        val bin = folder.newFolder("bin")
        File(bin, "ssh").apply {
            writeText("#!/bin/sh\nwhile [ \"\${1#-}\" != \"\$1\" ]; do shift; done\n[ \$# -eq 2 ] || { echo \"argumentos: \$#\"; exit 9; }\necho \"a \$1\"; exec env LUGAR=remoto sh -c \"\$2\"\n")
            setExecutable(true)
        }
        fun run(action: ServerAction, command: String = ""): String {
            val p = ProcessBuilder("sh", "-c", ServerScripts.tab(web, action, command).replace("exec /bin/bash -l", "exit 0"))
                .redirectErrorStream(true).apply { environment()["PATH"] = bin.path + ":" + System.getenv("PATH"); environment()["LUGAR"] = "movil" }.start()
            p.outputStream.close()
            return p.inputStream.bufferedReader().readText().also { p.waitFor() }
        }
        val out = run(ServerAction.RUN, "echo \"\$LUGAR\" 'un  dos'; false")
        assertTrue(out, out.contains("a web\nremoto un  dos\n"))
        assertTrue(out, out.contains("código 1"))
        val summary = run(ServerAction.SUMMARY)
        assertTrue(summary, summary.contains("Memoria") && summary.contains("Disco") && !summary.contains("código"))
        assertFalse(summary, summary.contains("not found") || summary.contains("Syntax"))
    }
}
