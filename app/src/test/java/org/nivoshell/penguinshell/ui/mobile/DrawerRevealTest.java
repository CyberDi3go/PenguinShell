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
        assertFalse(reveal.update(432));
        reveal.place(301, 44, 8);
        assertEquals(301, reveal.drawX, .001);
        assertEquals(44, reveal.drawY, .001);
        reveal.startAt(93, 548, false, 500);
        assertTrue(reveal.update(760));
        assertFalse(reveal.update(830));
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
        for (long ms=1_001; ms<1_420; ms++) {
            assertTrue(reveal.update(ms));
            for (int i=0; i<31; i++) {
                reveal.place(225,85,i);
                assertTrue(reveal.scale >= 0 && reveal.scale <= 1.05f);
            }
        }
        assertFalse(reveal.update(1_420));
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
        for (int ms=0; ms<=420; ms++) {
            reveal.update(ms);
            reveal.pin(start,end);
            assertTrue(reveal.drawX >= last);
            last = reveal.drawX;
            assertTrue(reveal.scale >= .999f && reveal.scale <= 2.64f);
            if (ms == 0) {
                assertEquals(start.x,reveal.drawX,.001);
                assertEquals(start.size,reveal.scale * end.size,.001);
            }
            if (ms == 420) {
                assertEquals(end.x,reveal.drawX,.001);
                assertEquals(end.y,reveal.drawY,.001);
                assertEquals(1,reveal.scale,.001);
            }
            reveal.outgoing(home.get("drawer"));
            if (ms == 0) assertEquals(1,reveal.opacity,.001);
            if (ms > 250) assertEquals(0,reveal.opacity,.001);
        }
    }
}
