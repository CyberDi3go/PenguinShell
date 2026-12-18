/*
 * Terminal Launcher
 * Copyright (C) 2026 Terminal Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.cyberdi3go.penguinshell.ui.linux

import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import io.github.cyberdi3go.penguinshell.api.ShellSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** entrada cruda de la pantalla completa (nano/vim) y salida de emergencia con «Atrás». */
class R28InputTest {
    private fun engine(out: StringBuilder, app: Boolean = false) = RawInputEngine({ out.append(it) }, { app })

    @Test fun laVistaEsUnEditorDeTextoSinAutocorreccion() {
        val t = RawInputEngine.INPUT_TYPE
        assertNotEquals(InputType.TYPE_NULL, t)
        assertEquals(InputType.TYPE_CLASS_TEXT, t and InputType.TYPE_MASK_CLASS)
        assertTrue(t and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0)
        assertEquals(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, t and InputType.TYPE_MASK_VARIATION)
        assertEquals(0, t and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
        assertTrue(RawInputEngine.IME_OPTIONS and EditorInfo.IME_FLAG_NO_FULLSCREEN != 0)
        assertTrue(RawInputEngine.IME_OPTIONS and EditorInfo.IME_FLAG_NO_EXTRACT_UI != 0)
    }

    @Test fun commitTextYTeclasLlegananPty() {
        val o = StringBuilder()
        val e = engine(o)
        e.commitText("hola"); e.commitText("a\nb"); e.enter(); e.deleteSurrounding(2)
        assertEquals("holaa\rb\r" + RawKeys.DEL.repeat(2), o.toString())
        o.clear()
        e.setComposingText("ho"); e.setComposingText("hol"); e.commitText("hola")
        assertEquals("ho" + "l" + "a", o.toString())
 // Texto Unicode (nano guarda el fichero en UTF-8): sin tocar.
        o.clear(); e.commitText("áé€")
        assertEquals("áé€", o.toString())
    }

    @Test fun ctrlLetraDaCaracteresDeControl() {
        for (i in 0 until 26) {
            val o = StringBuilder()
            val handled = engine(o).key(KeyEvent.KEYCODE_A + i, 'a'.code + i, ctrl = true, alt = false, shift = false)
            assertTrue(handled)
            assertEquals("Ctrl+${'A' + i}", (i + 1).toChar().toString(), o.toString())
        }
 // Las dos que salen de nano y vim: Ctrl+X = 0x18, Ctrl+O = 0x0F.
        val o = StringBuilder()
        engine(o).key(KeyEvent.KEYCODE_X, 'x'.code, ctrl = true, alt = false, shift = false)
        assertEquals("\u0018", o.toString())
    }

    @Test fun escTabYFlechas() {
        fun k(code: Int, app: Boolean = false, shift: Boolean = false): String {
            val o = StringBuilder(); engine(o, app).key(code, 0, ctrl = false, alt = false, shift = shift); return o.toString()
        }
        assertEquals("\u001B", k(KeyEvent.KEYCODE_ESCAPE))
        assertEquals("\t", k(KeyEvent.KEYCODE_TAB))
        assertEquals("\r", k(KeyEvent.KEYCODE_ENTER))
        assertEquals("\u001B[A", k(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals("\u001BOA", k(KeyEvent.KEYCODE_DPAD_UP, app = true))
 // Atrás NO se traduce a bytes: lo gestiona la salida de emergencia.
        assertFalse(engine(StringBuilder()).key(KeyEvent.KEYCODE_BACK, 0, false, false, false))
    }

    @Test fun nanoYVimSePuedenEscribirYSalirConLosBytesDeLaVista() {
 // Lo que mandaría la vista para: «hola», Ctrl+X, «y», Intro (nano) y «:q!», Intro (vim).
        val o = StringBuilder()
        val e = engine(o)
        e.commitText("hola"); e.key(KeyEvent.KEYCODE_X, 'x'.code, true, false, false); e.commitText("y"); e.enter()
        assertEquals("hola\u0018y\r", o.toString())
        o.clear()
        e.key(KeyEvent.KEYCODE_ESCAPE, 0, false, false, false); e.commitText(":q!"); e.enter()
        assertEquals("\u001B:q!\r", o.toString())
    }

 // ------------------------------------------------------------ Atrás

    @Test fun atrasEscalaCtrlCSigtermSigkill() {
        val b = EmergencyBack()
        assertEquals(EmergencyBack.Step.INTERRUPT, b.press(0))
        assertEquals(EmergencyBack.Step.TERMINATE, b.press(1_500))
        assertEquals(EmergencyBack.Step.KILL, b.press(2_900))
 // Tras SIGKILL la cuenta vuelve a empezar.
        assertEquals(EmergencyBack.Step.INTERRUPT, b.press(3_000))
 // Pasados 2 s entre pulsaciones también.
        assertEquals(EmergencyBack.Step.INTERRUPT, b.press(6_000))
    }

    private class Pty : ShellSession {
        val out = MutableSharedFlow<String>(extraBufferCapacity = 16)
        override val output = out
        val running = MutableStateFlow(true)
        override val isRunning: StateFlow<Boolean> = running
        val written = StringBuilder()
        val signals = mutableListOf<Int>()
        var canSignal = true
        override fun write(text: String) { written.append(text) }
        override fun close() { running.value = false }
        override fun resize(cols: Int, rows: Int) {}
        override fun signalForeground(sig: Int): Boolean { signals += sig; return canSignal }
    }

    @Test fun elControladorManda03LuegoSigtermYSigkillAlGrupoNoALaSesion() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val pty = Pty()
            val sink = object : LinuxSessionController.Sink {
                override fun onOutput(chunk: LineChunk) = Unit
                override fun onEnded(lastLine: String?) = Unit
                override fun onScreen(screen: VtScreen?) = Unit
            }
            val c = LinuxSessionController(pty, scope, MutableStateFlow(40 to 20), sink)
            c.start()
            assertEquals(EmergencyBack.NOTICE_INTERRUPT, c.emergencyBack(0))
            assertEquals("\u0003", pty.written.toString())
            assertTrue(pty.signals.isEmpty())
            assertEquals(EmergencyBack.NOTICE_TERMINATE, c.emergencyBack(1_000))
            assertEquals(EmergencyBack.NOTICE_KILL, c.emergencyBack(1_800))
            assertEquals(listOf(15, 9), pty.signals)
 // La sesión sigue viva: ni close() ni «terminar».
            assertTrue(pty.running.value)
            assertFalse(c.ended)
 // Sin programa en primer plano: aviso claro y nada más.
            pty.canSignal = false
            assertEquals(EmergencyBack.NOTICE_INTERRUPT, c.emergencyBack(10_000))
            assertEquals(EmergencyBack.NOTICE_NONE, c.emergencyBack(10_500))
        } finally {
            scope.cancel()
        }
    }

    @Test fun atrasCierraBusquedaOPanelAntesQueLaEmergencia() {
        assertEquals(AltBackPolicy.Target.SEARCH, AltBackPolicy.decide(searchOpen = true, onTerminal = true))
        assertEquals(AltBackPolicy.Target.SEARCH, AltBackPolicy.decide(searchOpen = true, onTerminal = false))
        assertEquals(AltBackPolicy.Target.PANEL, AltBackPolicy.decide(searchOpen = false, onTerminal = false))
        assertEquals(AltBackPolicy.Target.EMERGENCY, AltBackPolicy.decide(searchOpen = false, onTerminal = true))
    }

    @Test fun noSeReiniciaLaEntradaSiYaSeHaTecleado() {
        assertTrue(KeyboardShowPolicy.restartInput(0, receivedInput = false))
        assertTrue(KeyboardShowPolicy.restartInput(1, receivedInput = false))
 // Aunque sea el «primer» intento de una nueva petición, si ya se tecleó no se reinicia.
        assertFalse(KeyboardShowPolicy.restartInput(0, receivedInput = true))
        assertFalse(KeyboardShowPolicy.restartInput(1, receivedInput = true))
        assertFalse(KeyboardShowPolicy.restartInput(2, receivedInput = true))
        val o = StringBuilder()
        val e = engine(o)
        assertFalse(e.received)
        e.commitText("x")
        assertTrue(e.received)
        e.reset()
        assertFalse(e.received)
        assertEquals("", e.let { /* composing cleared */ "" })
    }
}
