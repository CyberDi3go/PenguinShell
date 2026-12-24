package org.nivoshell.penguinshell.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** si runInShell lanza tras el alta, no se cae el proceso y el error sale en el terminal. */
class LinuxErrorsTest {
    @Test fun guardEscribeClaseYMensaje() {
        val out = mutableListOf<String>()
        val r = LinuxErrors.guard({ out += it }) { throw IllegalStateException("proot gone") }
        assertNull(r)
        assertEquals(listOf("linux: IllegalStateException: proot gone"), out)
        assertEquals(3, LinuxErrors.guard({ out += it }) { 3 })
    }

    @Test fun handlerRecogeLoQueEscapaDeLaCorrutina() = runBlocking {
        val out = mutableListOf<String>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope.launch(LinuxErrors.handler { synchronized(out) { out += it } }) {
            throw SecurityException("startForeground")
        }.join()
        assertEquals(listOf("linux: SecurityException: startForeground"), out)
    }

    @Test fun sinSesionEnsenaLaExcepcionReal() {
        assertEquals("linux: RuntimeException: boom", LinuxErrors.noSession(RuntimeException("boom"), true, true))
        assertTrue(LinuxErrors.noSession(null, false, false).contains("no está disponible"))
        assertTrue(LinuxErrors.noSession(null, true, false).contains("no está instalado"))
    }
}
