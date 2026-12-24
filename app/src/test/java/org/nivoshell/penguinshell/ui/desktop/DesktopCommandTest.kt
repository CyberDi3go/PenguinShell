// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop
import org.junit.Assert.*
import org.junit.Test
import org.nivoshell.penguinshell.ui.terminal.BashTabSource
import org.nivoshell.penguinshell.ui.terminal.CompletionSource
import kotlinx.coroutines.runBlocking

class DesktopCommandTest {
    @Test fun onlyWholeCommands() {
        assertEquals("start", DesktopCommand.parse("  debian-ui "))
        assertEquals("stop", DesktopCommand.parse("debian-ui stop"))
        assertEquals("status", DesktopCommand.parse("debian-ui status"))
        assertEquals("help", DesktopCommand.parse("help debian-ui"))
        for (cmd in listOf("!debian-ui","debian-ui; exit","debian-ui\nstop","debian-ui &","echo debian-ui"))
            assertNull(DesktopCommand.parse(cmd))
    }
    @Test fun mobileAliasesAndCompletions() {
        assertEquals("start", DesktopCommand.parse("debian xfce"))
        assertEquals("status", DesktopCommand.parse("debian-xfce status"))
        assertEquals("debian-ui", DesktopCommand.predict("deb"))
        assertEquals("debian xfce", DesktopCommand.predict("debian xf"))
        assertEquals(listOf("status"), DesktopCommand.words("debian-ui stat"))
        assertEquals(listOf("start", "status", "stop"), DesktopCommand.words("debian-ui st"))
        for (s in listOf("de", "sudo deb", "debian xfce;id", "echo deb", "deb\n", "debian-ui;")) {
            assertTrue(s, DesktopCommand.words(s).isEmpty())
            assertNull(DesktopCommand.predict(s))
        }
    }

    @Test fun shortcutsOnlyCarryLiteralVerbs() {
        assertNull(DesktopCommand.parse("xfce juegos")); assertNull(DesktopCommand.target("juegos"))
        assertEquals("start", DesktopCommand.parse("xfce"))
        assertEquals("stop", DesktopCommand.parse("xfce stop"))
        assertEquals("help", DesktopCommand.parse("xfce --help"))
        assertEquals("help", DesktopCommand.parse("help xfce"))
        assertEquals("xfce", DesktopCommand.predict("xf"))
        assertEquals("xfce archivos", DesktopCommand.predict("xfce ar"))
        assertEquals("debian-ui documentos", DesktopCommand.predict("debian-ui doc"))
        assertEquals("console", DesktopCommand.target("terminal"))
        assertEquals("files", DesktopCommand.target("archivos"))
        assertEquals("document", DesktopCommand.target("documentos"))
        for (alias in listOf("xfce","debian-ui","debian xfce","debian-xfce")) {
            for (verb in DesktopCommand.words("xfce ").drop(4)) {
                assertEquals(verb, DesktopCommand.parse("$alias $verb"))
                assertTrue(requireNotNull(DesktopCommand.target(verb)).matches(Regex("[a-z]+")))
            }
        }
        for (raw in listOf("xfce writer a.odt", "xfce files; id","xfce quit","xfce -c","xfce\nstop","xfce \n","xfce4","xfce \$HOME","xfce writer | less")) {
            assertNull(raw, DesktopCommand.parse(raw))
            assertNull(raw, DesktopCommand.target(raw))
        }
    }

    @Test fun tabCompletesOnlyAtAnIdlePromptAndEndOfLine() = runBlocking {
        var enabled=true
        val base=object : CompletionSource {
            override suspend fun complete(line:String, cursor:Int)=listOf("fallback")
        }
        val tab=BashTabSource(base, { null }, { false }, desktopEnabled={enabled})
        assertEquals(listOf("xfce"),tab.complete("xf",2))
        assertEquals(listOf("writer"),tab.complete("xfce wr",7))
        assertEquals(listOf("fallback"),tab.complete("xfce wr",5))
        assertEquals(listOf("fallback"),tab.complete("xfce wr;",8))
        enabled=false
        assertEquals(listOf("fallback"),tab.complete("xfce wr",7))
    }

    @Test fun sizeAndAspect() {
        for (d in listOf(1f,2f,3.5f,4f)) {
            for ((w,h) in listOf(1080 to 2200,1080 to 1250,2200 to 1080,2200 to 570,3840 to 2160,1920 to 1200,480 to 480)) {
                val (x,y)=DisplaySize.fit(w,h,d)
                assertTrue(x*y <= 1350000 && x in 640..1800 && y in 216..1800)
                assertTrue(x%8==0 && y%8==0)
                assertEquals((w.toDouble()/h).coerceIn(.32,7.5),x.toDouble()/y,.05)
            }
        }
        assertTrue(DisplaySize.fit(1080,2200,3f)[1]>DisplaySize.fit(1080,1140,3f)[1])
    }
}
