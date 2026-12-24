// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class DesktopExtrasTest {
    @Test fun onlyPlainWebAddressesAreOffered() {
        for (url in listOf("https://example.org/", "http://192.168.1.1:8080/a?b=1#c", "HTTPS://Example.org/x"))
            assertEquals(url, DesktopLinks.parse(url))
        for (bad in listOf("", "file:///etc/passwd", "intent://scan/#Intent;end", "javascript:alert(1)", "https://", "https:///x",
            "https://bank.example@other.example/", "https://a b.example/", "https://ñandu.example/", "https://a.example/\u001b[0m",
            "tel:123456789", "content://media/1", "https://a.example/" + "x".repeat(2000)))
            assertNull(bad, DesktopLinks.parse(bad))
        assertEquals("example.org", DesktopLinks.host("https://example.org:444/x"))
    }

    @Test fun aPipeMayCutOrJoinLines() {
        val lines = DesktopLinks.Lines()
        val got = mutableListOf<String>()
        fun feed(text: String) = text.toByteArray().let { lines.feed(it, it.size) { line -> got += line } }
        feed("https://one"); feed(".example/\nhttps://two.example/\n\nhttps://th"); feed("ree.example/\n")
        assertEquals(listOf("https://one.example/", "https://two.example/", "https://three.example/"), got)
        got.clear()
        repeat(40) { feed("x".repeat(1000)) } // Without an end, nothing accumulates.
        feed("\nhttps://after.example/\n")
        assertEquals(listOf("https://after.example/"), got)
    }

    @Test fun quickTextsStayOnOneLineAndSurviveStorage() {
        assertEquals("rm x  reboot", QuickTexts.clean(" rm x\n\nreboot\u0000 "))
        var texts = emptyList<String>()
        for (n in 1..QuickTexts.MOST + 5) texts = QuickTexts.add(texts, "orden $n")
        assertEquals(QuickTexts.MOST, texts.size)
        assertEquals("orden ${QuickTexts.MOST + 5}", texts.first())
        texts = QuickTexts.add(texts, "orden 20")
        assertEquals("orden 20", texts.first())
        assertEquals(1, texts.count { it == "orden 20" })
        assertEquals(texts, QuickTexts.decode(QuickTexts.encode(texts)))
        assertEquals(texts, QuickTexts.add(texts, "  \n "))
        assertEquals(emptyList<String>(), QuickTexts.decode(null))
    }

    @Test fun zoomGlidesWithoutOvershoot() {
        for ((from, to) in listOf(1f to 2f, 5f to 1f)) {
            assertEquals(from, DesktopInput.glide(from, to, 0f), .001f)
            assertEquals(to, DesktopInput.glide(from, to, 1f), 0f)
            var last = from
            for (n in 1..20) {
                val next = DesktopInput.glide(from, to, n / 20f)
                assertTrue(if (to > from) next in last..to else next in to..last)
                last = next
            }
        }
    }

    @Test fun theLastProfileFollowsTheScreenWithinReason() {
        assertEquals(listOf(12, 30, 60, 120), (0..3).map { DesktopWire.FrameGate.framesPerSecond(it, 120) })
        assertEquals(120, DesktopWire.FrameGate.screenRate(119.98f))
        assertEquals(60, DesktopWire.FrameGate.screenRate(24f))
        assertEquals(60, DesktopWire.FrameGate.screenRate(Float.NaN))
        assertEquals(240, DesktopWire.FrameGate.screenRate(1000f))
    }

    @Test fun theMeterReportsTheBusiestRecentSecond() {
        val meter = DesktopInput.FrameMeter()
        val second = 1_000_000_000L
        assertEquals(0, meter.peak(5 * second))
        for (n in 0 until 90) meter.mark(10 * second + n * second / 90)
        for (n in 0 until 20) meter.mark(12 * second + n * second / 20)
        assertEquals(90, meter.peak(14 * second))
        assertEquals(20, meter.peak(71 * second + second / 2))
        assertEquals(0, meter.peak(80 * second))
        // A pause between two pictures is not a slow second.
        for (n in 0..300) meter.mark(100 * second + n * 3 * second)
        assertEquals(1, meter.peak(1001 * second))
    }

    @Test fun everyAccentIsReadableOnThePanel() {
        for (accent in listOf(0xff000000, 0xff0000ff, 0xffff0000, 0xff4466ff, 0xff8fe4d2, 0xffffffff)) {
            val ink = inkOf(Color(accent))
            val contrast = (ink.luminance() + .05f) / (panel.luminance() + .05f)
            assertTrue("${accent.toString(16)} $contrast", contrast >= 4.5f)
        }
    }

    @Test fun picturesSayNothingAboutTheDevice() {
        assertTrue(Regex("""Xfce \d{4}-\d\d-\d\d \d\d\.\d\d\.\d\d\.png""").matches(DesktopPicture.name(java.util.Date(0))))
    }

    @Test fun everyIconIsAValidDrawing() {
        for (glyph in Glyph.entries)
            assertTrue(glyph.name, androidx.compose.ui.graphics.vector.PathParser().parsePathString(glyph.path).toNodes().size > 1)
    }
}
