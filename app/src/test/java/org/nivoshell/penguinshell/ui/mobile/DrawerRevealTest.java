// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;
import java.util.List;

import static org.junit.Assert.*;

public final class DrawerRevealTest {
    @Test public void opensAndReturnsToEmptySpaceWithoutAButton() {
        DrawerReveal reveal = new DrawerReveal();
        reveal.startAt(93, 548, true, 12);
        assertTrue(reveal.update(12));
        reveal.place(301, 44, 8);
        assertEquals(93, reveal.drawX, .001);
        assertEquals(548, reveal.drawY, .001);
        run(reveal, 12, 900);
        assertFalse(reveal.update(912));
        reveal.place(301, 44, 8);
        assertEquals(301, reveal.drawX, .001);
        assertEquals(44, reveal.drawY, .001);
        reveal.startAt(93, 548, false, 500);
        assertTrue(reveal.update(600));
        run(reveal, 600, 800);
        assertFalse(reveal.update(1500));
    }

    /** Frames at 120 Hz. */
    private static void run(DrawerReveal reveal, long from, int ms) {
        for (int t = 8; t <= ms; t += 8) reveal.update(from + t);
    }

    @Test public void theFingerHoldsThePageAndHandsOverItsSpeed() {
        DrawerReveal reveal = new DrawerReveal();
        reveal.calm = true;
        reveal.startAt(200, 700, true, 0);
        reveal.hold(.3f);
        run(reveal, 0, 400);
        assertEquals("Nothing moves under a still finger", .3f, reveal.progress, .0001f);
        reveal.hold(3);
        assertTrue("Past the end it only gives a little", reveal.progress > 1 && reveal.progress < 1.12f);
        reveal.hold(.3f);
        reveal.release(3, true, 400);
        reveal.update(416);
        assertTrue("It leaves with the speed of the finger", reveal.progress > .34f);
        float most = 0;
        for (long t = 424; t < 1400 && reveal.isActive(); t += 8) { reveal.update(t); most = Math.max(most, reveal.progress); }
        assertFalse(reveal.isActive());
        assertTrue("One soft rebound: " + most, most > 1.01f && most < 1.2f);
    }

    @Test public void aPageThatIsSentBackWaitsForItsOwner() {
        DrawerReveal reveal = new DrawerReveal();
        reveal.calm = true;
        reveal.startAt(200, 700, true, 0);
        reveal.hold(.4f);
        reveal.release(-1, false, 0);
        run(reveal, 0, 800);
        assertTrue(reveal.hasReturned());
        assertTrue("The old page stays on screen until it is back for good", reveal.update(900));
        reveal.place(10, 10, 0);
        assertEquals(0, reveal.opacity, .001f);
        reveal.release(0, true, 900);
        run(reveal, 900, 1000);
        assertFalse(reveal.isActive());
    }

    @Test public void theSamePathAt60And120Hz() {
        DrawerReveal slow = new DrawerReveal(), fast = new DrawerReveal();
        slow.calm = fast.calm = true;
        slow.startAt(0, 0, true, 0);
        fast.startAt(0, 0, true, 0);
        for (int t = 8; t <= 160; t += 8) {
            fast.update(t);
            if (t % 16 == 0) { slow.update(t); assertEquals(fast.progress, slow.progress, .002f); }
        }
    }

    @Test public void opensFromDraggedControlWithoutMovingTheActualScene() {
        Flow world = new Flow();
        world.resize(360,780);
        world.sync(List.of("drawer","terminal"));
        world.grab("drawer");
        world.drag(68,513);
        world.release(0,0);
        Flow.Item at = world.get("drawer");
        DrawerReveal reveal = new DrawerReveal();
        reveal.start(at,true,1_000);
        assertTrue(reveal.update(1_000));
        reveal.place(225,85,301);
        assertEquals(68,reveal.drawX,.001);
        assertEquals(513,reveal.drawY,.001);
        assertEquals(0,reveal.scale,.001);
        for (long ms=1_001; ms<1_250; ms++) {
            assertTrue(reveal.update(ms));
            for (int i=0; i<31; i++) {
                reveal.place(225,85,i);
                assertTrue(reveal.scale >= 0 && reveal.scale <= 1.05f);
            }
        }
        run(reveal, 1_250, 900);
        assertFalse(reveal.update(2_200));
        reveal.place(225,85,301);
        assertEquals(225,reveal.drawX,.001);
        assertEquals(85,reveal.drawY,.001);
        assertEquals(1,reveal.scale,.001);
        assertEquals(68,at.x,.001);
        assertEquals(513,at.y,.001);
    }

    @Test public void interruptedOrMissingTriggerCannotLeaveIconsInvisible() {
        Flow world = new Flow();
        world.sync(List.of("back"));
        DrawerReveal reveal = new DrawerReveal();
        reveal.start(world.get("back"),false,5);
        assertTrue(reveal.update(30));
        reveal.end();
        assertFalse(reveal.update(45));
        reveal.start(null,false,64);
        assertFalse(reveal.update(78));
    }

    @Test public void sharedPinIsContinuousAndOutgoingControlsFadeOut() {
        Flow home = new Flow(), drawer = new Flow();
        home.sync(List.of("drawer","a"));
        drawer.sync(List.of("back","a","b"));
        Flow.Item start = home.get("a"), end = drawer.get("a");
        start.x = 40; start.y = 64; start.size = 50;
        end.x = 270; end.y = 502; end.size = 19;
        DrawerReveal reveal = new DrawerReveal();
        reveal.start(home.get("drawer"), true, 0);
        float last = -1;
        for (int ms=0; ms<=900; ms++) {
            reveal.update(ms);
            reveal.pin(start,end);
            assertTrue(reveal.drawX >= last);
            last = reveal.drawX;
            assertTrue(reveal.scale >= .999f && reveal.scale <= 2.64f);
            if (ms == 0) {
                assertEquals(start.x,reveal.drawX,.001);
                assertEquals(start.size,reveal.scale * end.size,.001);
            }
            if (ms == 900) {
                assertEquals(end.x,reveal.drawX,.001);
                assertEquals(end.y,reveal.drawY,.001);
                assertEquals(1,reveal.scale,.001);
            }
            reveal.outgoing(home.get("drawer"));
            if (ms == 0) assertEquals(1,reveal.opacity,.001);
            if (ms > 330) assertEquals(0,reveal.opacity,.001);
        }
    }
}
