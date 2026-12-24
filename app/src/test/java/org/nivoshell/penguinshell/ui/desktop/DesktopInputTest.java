// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DesktopInputTest {
    private final ByteArrayOutputStream sent=new ByteArrayOutputStream();
    private final DesktopWire wire=new DesktopWire(new ByteArrayInputStream(new byte[0]),sent,null);

    private DataInputStream packets() {
        return new DataInputStream(new ByteArrayInputStream(sent.toByteArray()));
    }

    private void expectKeys(int... keys) throws IOException {
        DataInputStream data=packets();
        for(int key:keys) {
            assertEquals(4,data.readUnsignedByte());
            assertEquals(key>0,data.readBoolean());
            assertEquals(0,data.readUnsignedShort());
            assertEquals(Math.abs(key),data.readInt());
        }
        assertEquals(-1,data.read());
    }

    @Test public void oneWriteForClickOrShortcutAndOnePerDeleteBlock() throws IOException {
        class Counter extends ByteArrayOutputStream {
            int writes;
            @Override public void write(byte[] b,int off,int len) {
                writes++;
                super.write(b,off,len);
            }
        }
        Counter out=new Counter();
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(new byte[0]),out,null);
        c.click(4,0,0);
        assertEquals(1,out.writes);
        assertEquals(12,out.size());
        c.chord(0xffe3,0xffe1,'v');
        assertEquals(2,out.writes);
        c.delete(256,0,DesktopInput.CTRL);
        assertEquals(10,out.writes);
    }

    @Test public void toolbarAndImeUseSameShiftedSymbols() throws IOException {
        wire.chord(0xffe3,0xffe1,'c');
        expectKeys(0xffe3,0xffe1,'C',-'C',-0xffe1,-0xffe3);
    }

    @Test public void wheelKeepsDragPressedAcrossBothAxes() throws IOException {
        wire.wheel(1,0,0,-1,2);
        DataInputStream data=packets();
        for(int mask:new int[]{9,1,9,1,33,1}) {
            assertEquals(5,data.readUnsignedByte());
            assertEquals(mask,data.readUnsignedByte());
            assertEquals(0,data.readInt());
        }
        assertEquals(-1,data.read());
    }

    @Test public void longTwoFingerScrollLocksAxisAndPreservesRemainder() {
        DesktopInput.Scroll gesture=new DesktopInput.Scroll();
        gesture.begin(100,50,true);
        assertTrue(gesture.canTap(101,50,5));
        assertEquals(0,gesture.steps(110,52,24,5));
        assertFalse(gesture.canTap(100,50,5));
        assertEquals(1,gesture.steps(140,54,24,5));
        assertTrue(gesture.horizontal());
        assertEquals(1,gesture.steps(148,130,24,5));
        assertEquals(-1,gesture.steps(124,130,24,5));
        gesture.begin(20,20,true);
        assertEquals(-5,gesture.steps(22,-508,24,5));
        assertFalse(gesture.horizontal());
        assertEquals(0,gesture.steps(22,-508,24,5));
        assertFalse(gesture.canTap(22,-508,5));
    }

    @Test public void onlyStationaryTwoFingerTapsMayRightClick() {
        DesktopInput.Scroll gesture=new DesktopInput.Scroll();
        gesture.begin(20,10,false);
        assertFalse(gesture.canTap(20,10,5));
        gesture.begin(20,10,true);
        assertFalse(gesture.canTap(24,14,5));
        gesture.cancelTap();
        assertFalse(gesture.canTap(20,10,5));
    }

    @Test public void composingDeletionNeverSplitsSurrogatePairs() {
        String s="ñ\ud83d\udc27";
        assertEquals(1,DesktopInput.keepPrefix(s,1,false));
        assertEquals(1,DesktopInput.keepPrefix(s,2,false));
        assertEquals(1,DesktopInput.keepPrefix(s,1,true));
        assertEquals(0,DesktopInput.keepPrefix(s,2,true));
        assertEquals(0,DesktopInput.keepPrefix(s,100,false));
        assertEquals(3,DesktopInput.keepPrefix(s+"á",1,true));
    }

    @Test public void textSupportsSpanishAndSupplementaryCharactersAndSingleCrlf() throws IOException {
        wire.text("ñá\r\n\t\ud83d\udc27\u0000\ud800",0);
        expectKeys(241,-241,225,-225,0xff0d,-0xff0d,0xff09,-0xff09,0x101f427,-0x101f427);
    }

    @Test public void pendingModifiersClearExactlyOnceAndCanBeCancelled() {
        DesktopInput.NextModifiers modifiers=new DesktopInput.NextModifiers();
        int[] called={0};
        modifiers.set(7,()->called[0]++);
        assertEquals(7,modifiers.take());
        assertEquals(0,modifiers.take());
        assertEquals(1,called[0]);
        modifiers.set(1,()->called[0]++);
        modifiers.set(0,null);
        assertEquals(0,modifiers.take());
        assertEquals(1,called[0]);
    }

    @Test public void shortcutConsumesOnlyFirstCharacterAndReleasesInReverse() throws IOException {
        wire.text("cá",7);
        expectKeys(0xffe3,0xffe9,0xffe1,'C',-'C',-0xffe1,-0xffe9,-0xffe3,225,-225);
    }

    @Test public void shiftHandlesAccentedLettersAndMovement() throws IOException {
        wire.modifiedKey(4,'ñ');
        wire.modifiedKey(5,0xff51);
        expectKeys(0xffe1,'Ñ',-'Ñ',-0xffe1,0xffe3,0xffe1,0xff51,-0xff51,-0xffe1,-0xffe3);
    }

    @Test public void accidentalDistantSecondTapCannotStartDragging() {
        assertTrue(DesktopInput.startsDrag(200,340,300,3,-4,5));
        assertFalse(DesktopInput.startsDrag(200,340,300,100,2,5));
        assertFalse(DesktopInput.startsDrag(200,500,300,0,0,5));
        assertFalse(DesktopInput.startsDrag(200,190,300,0,0,5));
        assertFalse(DesktopInput.startsDrag(0,200,300,0,0,5));
    }

    @Test public void firstHoldGrabsCornerAtRestAndRetainsFineMovement() {
        DesktopInput.PadMotion pad=new DesktopInput.PadMotion();
        pad.down(20,50,100,false);
        assertFalse(pad.move(29,51,150,2,1,16));
        assertTrue(pad.tap(29,51,16));
        pad.hold(600);
        assertTrue(pad.dragging());
        assertFalse(pad.tap(29,51,16));
        assertTrue(pad.move(31,51,616,2,1,16));
        // A 1 dp movement starts at the last sample, not the initial touch.
        assertEquals(1.05+1.0/14,pad.deltaX,.001);
        assertEquals(0,pad.deltaY,0);
        pad.down(31,51,650,false);
        assertFalse(pad.dragging());
        assertTrue(pad.tap(31,51,16));
    }

    @Test public void slowMoveCrossesSlopWithoutJumpAndSecondTapStillDrags() {
        DesktopInput.PadMotion pad=new DesktopInput.PadMotion();
        for(boolean secondTap:new boolean[]{false,true}) {
            pad.down(20,50,100,secondTap);
            assertFalse(pad.dragging());
            assertFalse(pad.move(28,50,108,1,1,8));
            assertTrue(pad.move(29,50,116,1,1,8));
            assertEquals(1.05+1.0/14,pad.deltaX,.001);
            assertEquals(secondTap,pad.dragging());
            assertFalse(pad.tap(20,50,8));
            assertTrue(pad.move(28,50,132,1,2,8));
            assertEquals(-(1.05+1.0/14)/2,pad.deltaX,.001);
        }
    }

    @Test public void zoomFollowsPointerOnlyAtViewportEdges() {
        assertTrue(DesktopInput.followCursor(600,1080,54)==0f);
        assertTrue(DesktopInput.followCursor(1027,1080,54)==-1f);
        assertTrue(DesktopInput.followCursor(-64,1080,54)==118f);
        assertTrue(DesktopInput.followCursor(16,32,54)==0f);
    }

    @Test public void mapsTouchAndMouseToSameClippedGuestPixels() {
        assertEquals(0,DesktopInput.pixel(-75,25,200,100));
        assertEquals(50,DesktopInput.pixel(125,25,200,100));
        assertEquals(99,DesktopInput.pixel(225,25,200,100));
        assertEquals(75,DesktopInput.pixel(200,-100,400,100));
    }

    @Test public void batchedDeletePreservesDirectionAndOneShotModifier() throws IOException {
        wire.delete(2,1,DesktopInput.CTRL);
        expectKeys(0xffe3,0xff08,-0xff08,-0xffe3,0xff08,-0xff08,0xffff,-0xffff);
        sent.reset();
        wire.delete(0,1,DesktopInput.SHIFT);
        expectKeys(0xffe1,0xffff,-0xffff,-0xffe1);
    }

    @Test public void largeImeSelectionDeletionKeepsEveryKeyEdge() throws IOException {
        wire.delete(256,256,DesktopInput.ALT);
        DataInputStream data=packets();
        assertEquals((512*2+2)*8,data.available());
        for(int i=0;i<512;i++) {
            if(i==0) assertEquals(8,data.skipBytes(8));
            for(int edge=0;edge<2;edge++) {
                assertEquals(4,data.readUnsignedByte());
                assertEquals(edge==0,data.readBoolean());
                assertEquals(0,data.readUnsignedShort());
                assertEquals(i<256?0xff08:0xffff,data.readInt());
            }
            if(i==0) assertEquals(8,data.skipBytes(8));
        }
        assertEquals(-1,data.read());
    }

    @Test public void trackpadTravelIsIndependentOfSamplingRateAndDensity() {
        for(float density:new float[]{1f,2f,3.5f}) {
            for(int ms:new int[]{4,8,16,32}) {
                float dx=ms*.5f*density;
                float gain=DesktopInput.pointerGain(dx,0,density,ms);
                assertEquals(80*(1.05+8.0/14),dx*gain*160/ms,.001);
            }
        }
        assertEquals(3.0,DesktopInput.pointerGain(1000,0,1,1),.001);
        assertEquals(1.05,DesktopInput.pointerGain(0,0,1,0),.001);
    }

    @Test public void pointerFilteringPreservesButtonTransitionsAndInputBoundaries() {
        DesktopInput.PointerSamples samples=new DesktopInput.PointerSamples();
        assertTrue(samples.changed(0,100,60));
        for(int i=0;i<1000;i++) assertFalse(samples.changed(0,100,60));
        assertTrue(samples.changed(1,100,60));
        assertTrue(samples.changed(1,101,60));
        assertTrue(samples.changed(1,101,61));
        assertFalse(samples.changed(1,101,61));
        assertTrue(samples.changed(0,101,61));
        samples.reset();
        assertTrue(samples.changed(0,101,61));
    }

    @Test public void keypadNavigationIncludesAllDirectionsAndPaging() {
        int[] symbols={0xff63,0xff57,0xff54,0xff56,0xff51,0xff58,0xff53,0xff50,0xff52,0xff55};
        for(int i=0;i<symbols.length;i++) assertEquals(symbols[i],DesktopInput.keypadNavigation(i));
        assertEquals(0,DesktopInput.keypadNavigation(-1));
        assertEquals(0,DesktopInput.keypadNavigation(10));
    }

    @Test public void slowPinchEscapesFitThresholdAndReversesAtMaximum() {
        DesktopInput.Pinch pinch=new DesktopInput.Pinch();
        pinch.begin(1000);
        assertFalse(pinch.moved(1024,16));
        assertTrue(pinch.moved(1026,16));
        float zoom=1f;
        for(int i=1026;i<=1200;i++) zoom=pinch.scale(zoom,i);
        assertEquals(1.2,zoom,.001);
        assertEquals(3.5,pinch.scale(zoom,4000),.001);
        assertEquals(3.15,pinch.scale(3.5f,3600),.001);
        assertEquals(1,pinch.scale(3.15f,900),.001);
    }

    @Test public void threeFingersActOnceOnAClearAxis() {
        DesktopInput.TripleSwipe swipe=new DesktopInput.TripleSwipe();
        assertEquals(DesktopInput.TripleSwipe.NONE,swipe.update(900,0,60));
        int[][] ends={{-80,10,DesktopInput.TripleSwipe.LEFT},{80,-10,DesktopInput.TripleSwipe.RIGHT},
            {5,-80,DesktopInput.TripleSwipe.UP},{5,80,DesktopInput.TripleSwipe.DOWN}};
        for(int[] end:ends) {
            swipe.begin(500,500);
            assertEquals(DesktopInput.TripleSwipe.NONE,swipe.update(530,530,60));
            assertEquals(end[2],swipe.update(500+end[0],500+end[1],60));
            assertEquals(DesktopInput.TripleSwipe.NONE,swipe.update(500+3*end[0],500+3*end[1],60));
            assertFalse(swipe.tap(500,500,8));
        }
        swipe.begin(500,500);
        assertEquals(DesktopInput.TripleSwipe.NONE,swipe.update(600,600,60));
        assertTrue(swipe.tap(503,503,8));
        assertFalse(swipe.tap(600,600,8));
        swipe.end();
        assertFalse(swipe.tap(500,500,8));
    }

    @Test public void flingSlowsDownIndependentlyOfTheRefreshRate() {
        int[] totals=new int[2];
        int index=0;
        for(int step:new int[]{8,16}) {
            DesktopInput.Fling fling=new DesktopInput.Fling();
            assertTrue(fling.start(-3000,60,400));
            int previous=0,time=0;
            while(fling.active() && time<5000) {
                int ticks=fling.advance(step);
                assertTrue(ticks<=0);
                previous+=ticks;
                time+=step;
            }
            assertTrue(time<2000);
            totals[index++]=previous;
        }
        assertEquals(totals[0],totals[1],1);
        assertTrue(totals[0]<-5);
        DesktopInput.Fling fling=new DesktopInput.Fling();
        assertFalse(fling.start(300,60,400));
        assertEquals(0,fling.advance(16));
        fling.start(1e6f,60,400);
        assertTrue(fling.advance(16)<=2);
        fling.stop();
        assertEquals(0,fling.advance(16));
    }

    @Test public void penButtonActionsMapToTouches() {
        for(int i=0;i<4;i++) assertEquals(i,DesktopInput.penAction(211+i));
        for(int same:new int[]{0,1,2,3,7,9,10,11,12,210,215}) assertEquals(same,DesktopInput.penAction(same));
    }
}
