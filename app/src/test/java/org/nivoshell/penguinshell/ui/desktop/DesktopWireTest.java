// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;
import java.io.*;
import java.util.Arrays;
import java.util.concurrent.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DesktopWireTest implements DesktopWire.Screen {
    int shown;
    private boolean visible;
    public boolean acceptsMonochrome() { return visible; }
    public void start(int w,int h) { assertEquals(8,w); assertEquals(1,h); }
    public void pixels(int x,int y,int w,int h,int[] argb) { assertEquals(8,w); }
    public void present() { shown++; }
    private static void header(DataOutputStream d,int mode,int size) throws IOException {
        d.writeBytes("RFB 003.008\n"); d.writeByte(1); d.writeByte(mode);
        d.write(new byte[16]); d.writeInt(0); d.writeShort(size); d.writeShort(1);
        d.write(new byte[16]); d.writeInt(0);
    }
    private DesktopWire feed(int mode,int size,boolean invalidRect) throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,mode,size);
        for(int frame=0;frame<2;frame++){
            d.writeInt(1); d.writeInt(0); d.writeShort(invalidRect?9:8); d.writeShort(1); d.writeInt(0);
            for(int i=0;i<8;i++) d.writeShort(frame*i);
        }
        byte[] key="abcAB123".getBytes("US-ASCII");
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),new ByteArrayOutputStream(),this);
        try { c.open(key); } finally { assertTrue(Arrays.equals(key,new byte[8])); }
        return c;
    }
    @Test public void rejectsAnonymous() { assertThrows(IOException.class,()->feed(1,8,false)); }
    @Test public void rejectsOversize() { assertThrows(IOException.class,()->feed(2,65535,false)); }
    @Test public void clipsNothingOutsideSurface() throws Exception {
        DesktopWire c=feed(2,8,true);
        assertThrows(IOException.class,c::frame);
        assertEquals(0,shown);
    }
    @Test public void keepsSplashUntilContent() throws Exception {
        DesktopWire c=feed(2,8,false);
        c.frame(); assertEquals(0,shown);
        c.frame(); assertEquals(1,shown);
    }

    @Test public void terminalKeepsPaintingAfterMonochromeFallback() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        for(int i=0;i<3;i++) {
            d.writeInt(1); d.writeInt(0); d.writeShort(8); d.writeShort(1); d.writeInt(0);
            for(int pixel=0;pixel<8;pixel++) d.writeShort((pixel+i)%2);
        }
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),new ByteArrayOutputStream(),this);
        c.open(new byte[8]);
        c.frame(); assertEquals(0,shown);
        visible=true;
        c.frame(); assertEquals(1,shown);
        c.frame(); assertEquals(2,shown);
    }

    private static void geometry(DataOutputStream d,int reason,int result) throws IOException {
        d.writeInt(1); d.writeShort(reason); d.writeShort(result);
        d.writeShort(8); d.writeShort(1); d.writeInt(-308);
        d.writeInt(1<<24); d.writeInt(4); d.writeInt(0);
        d.writeShort(8); d.writeShort(1); d.writeInt(0);
    }

    @Test public void rejectedResizeKeepsLaterImeRequestAndDoesNotRetryForever() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream(), sent=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        geometry(d,0,0);
        geometry(d,1,1);
        geometry(d,1,1);
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),sent,this);
        c.open(new byte[8]); c.frame();
        sent.reset();
        c.resize(800,600);
        assertEquals(24,sent.size());
        c.resize(720,520);
        c.resize(720,320);
        assertEquals(24,sent.size());
        sent.reset();
        c.frame();
        DataInputStream packets=new DataInputStream(new ByteArrayInputStream(sent.toByteArray()));
        assertEquals(251,packets.readUnsignedByte());
        assertEquals(0,packets.readUnsignedByte());
        assertEquals(720,packets.readUnsignedShort());
        assertEquals(320,packets.readUnsignedShort());
        sent.reset();
        c.frame();
        assertEquals(10,sent.size()); // Only the incremental frame request remains.
    }

    @Test public void pauseDrainsFrameWithoutRequestingAnotherAndResumeUsesSameStream() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream(),sent=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        geometry(d,0,0);
        geometry(d,0,0);
        DesktopWire.FrameGate gate=new DesktopWire.FrameGate();
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),sent,this,gate);
        c.open(new byte[8]);
        sent.reset();
        ExecutorService reader=Executors.newSingleThreadExecutor();
        try {
            for(boolean resume:new boolean[]{true,false}) {
                gate.setActive(false);
                Future<Void> frame=reader.submit(()->{ c.frame(); return null; });
                assertThrows(TimeoutException.class,()->frame.get(100,TimeUnit.MILLISECONDS));
                assertEquals(0,sent.size());
                if(resume) gate.setActive(true); else gate.close();
                frame.get(2,TimeUnit.SECONDS);
                if(resume) {
                    // Same resolution on return, just one incremental update.
                    c.resize(8,1);
                    assertEquals(10,sent.size());
                    assertEquals(3,sent.toByteArray()[0]);
                    assertEquals(1,sent.toByteArray()[1]);
                    sent.reset();
                } else {
                    gate.setActive(true);
                    assertFalse(gate.active());
                    assertEquals(0,sent.size());
                }
            }
        } finally {
            gate.close();
            reader.shutdownNow();
        }
    }

    @Test public void overlappingHostAndSearchPausesNeverWakeEachOther() {
        DesktopWire.FrameGate gate=new DesktopWire.FrameGate();
        for(int i=0;i<100;i++) {
            assertTrue(gate.setSearching(true));
            assertFalse(gate.setSearching(true));
            assertFalse(gate.setActive(false));
            assertFalse(gate.setSearching(false));
            assertFalse(gate.active());
            assertTrue(gate.setActive(true));
            assertTrue(gate.setActive(false));
            assertFalse(gate.setSearching(true));
            assertFalse(gate.setActive(true));
            assertFalse(gate.active());
            assertTrue(gate.setSearching(false));
            assertTrue(gate.active());
        }
        gate.close();
        assertFalse(gate.setSearching(false));
        assertFalse(gate.setActive(true));
        assertFalse(gate.active());
    }

    @Test public void frameBudgetChangesInPlaceAndResetsWhenObscured() throws IOException {
        DesktopWire.FrameGate gate=new DesktopWire.FrameGate();
        gate.setSpeed(0);
        long before=System.nanoTime();
        assertEquals(0,gate.delayNs(before));
        assertTrue(gate.awaitNext(true));
        // Compare all three profiles at the same instant, on the same connection.
        long saving=gate.delayNs(before);
        gate.setSpeed(1);
        long balanced=gate.delayNs(before);
        gate.setSpeed(2);
        long smooth=gate.delayNs(before);
        assertEquals(1_000_000_000L/12-1_000_000_000L/30,saving-balanced);
        assertEquals(1_000_000_000L/30-1_000_000_000L/60,balanced-smooth);
        assertEquals(0,gate.delayNs(System.nanoTime()+1_000_000_000L));
        gate.setSearching(true);
        gate.setSearching(false);
        assertEquals(0,gate.delayNs(before));
        gate.close();
        assertFalse(gate.awaitNext(true));
    }

    @Test public void searchDropsBothQueuedAndUnsentImeResizes() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream(),sent=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        geometry(d,0,0);
        geometry(d,1,1);
        DesktopWire.FrameGate gate=new DesktopWire.FrameGate();
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),sent,this,gate);
        c.open(new byte[8]);
        c.frame();
        c.resize(800,600);
        c.resize(720,320); // Coalesced while 800x600 is in flight.
        int stale=gate.revision();
        sent.reset();
        gate.setSearching(true);
        c.resize(720,240);
        gate.setSearching(false);
        c.resize(720,272,stale); // Delayed input executor.
        c.frame();
        assertEquals(10,sent.size());
        assertEquals(3,sent.toByteArray()[0]);
        sent.reset();
        c.resize(760,840,gate.revision());
        assertEquals(24,sent.size());
    }

    @Test public void monochromeTimeoutRequiresPixelsForTheCurrentGeometry() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        geometry(d,0,0);
        // Old pixels followed by a resize in the same response.
        d.writeInt(2);
        d.writeInt(0); d.writeShort(8); d.writeShort(1); d.writeInt(0); d.write(new byte[16]);
        d.writeInt(0); d.writeShort(4); d.writeShort(1); d.writeInt(-223);
        d.writeInt(1);
        d.writeInt(0); d.writeShort(4); d.writeShort(1); d.writeInt(0); d.write(new byte[8]);
        int[] timed={0};
        DesktopWire.Screen sink=new DesktopWire.Screen() {
            public void start(int w,int h) {}
            public void pixels(int x,int y,int w,int h,int[] argb) {}
            public void present() { throw new AssertionError(); }
            public void monochromeFrame() { timed[0]++; }
        };
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),new ByteArrayOutputStream(),sink);
        c.open(new byte[8]);
        c.frame();
        assertEquals(0,timed[0]);
        c.frame();
        assertEquals(0,timed[0]);
        c.frame();
        assertEquals(1,timed[0]);
    }

    private static void stripe(DataOutputStream d,int x,int y,int w,int h) throws IOException {
        d.writeInt(1);
        d.writeShort(x); d.writeShort(y);
        d.writeShort(w); d.writeShort(h); d.writeInt(0);
        for(int i=0;i<w*h;i++) d.writeShort(i);
    }

    @Test public void overlappingPanelUpdatesCannotExposePartiallyPaintedDesktop() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream(),sent=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        stripe(d,0,0,8,1);
        d.writeInt(1); d.writeInt(0); d.writeShort(16); d.writeShort(2); d.writeInt(-223);
        stripe(d,0,0,16,1);
        stripe(d,0,0,16,1); // Total area now matches but the bottom is still blank.
        stripe(d,0,1,9,1);
        stripe(d,8,1,8,1);
        stripe(d,2,1,1,1); // Incremental frames can repaint immediately.
        int[] painted={0};
        DesktopWire.Screen sink=new DesktopWire.Screen() {
            public void start(int w,int h) {}
            public void pixels(int x,int y,int w,int h,int[] argb) {}
            public void present() { painted[0]++; }
            public void monochromeFrame() { throw new AssertionError(); }
        };
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),sent,sink);
        c.open(new byte[8]);
        c.frame(); assertEquals(1,painted[0]);
        c.frame(); assertEquals(1,painted[0]);
        sent.reset();
        c.frame(); assertEquals(1,painted[0]);
        assertEquals(0,sent.toByteArray()[1]); // Request the missing pixels once.
        sent.reset();
        c.frame(); assertEquals(1,painted[0]);
        assertEquals(1,sent.toByteArray()[1]);
        c.frame(); assertEquals(1,painted[0]);
        c.frame(); assertEquals(2,painted[0]);
        c.frame(); assertEquals(3,painted[0]);
    }

    @Test public void firstFrameNeedsAllPixelsBeforeLowColourFallback() throws Exception {
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(data);
        header(d,2,8);
        stripe(d,0,0,4,1);
        stripe(d,4,0,4,1);
        int[] fallback={0};
        DesktopWire.Screen sink=new DesktopWire.Screen() {
            public void start(int w,int h) {}
            public void pixels(int x,int y,int w,int h,int[] argb) {}
            public void present() { throw new AssertionError(); }
            public void monochromeFrame() { fallback[0]++; }
        };
        DesktopWire c=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),
                new ByteArrayOutputStream(),sink);
        c.open(new byte[8]);
        c.frame(); assertEquals(0,fallback[0]);
        c.frame(); assertEquals(1,fallback[0]);
    }

    @Test public void inputRaisesTheRateBrieflyAndNeverLowersIt() throws IOException {
        for(int speed=0;speed<=DesktopWire.FrameGate.SCREEN;speed++) {
            DesktopWire.FrameGate gate=new DesktopWire.FrameGate();
            gate.setSpeed(speed,120);
            assertTrue(gate.awaitNext(true));
            long now=System.nanoTime();
            long resting=gate.delayNs(now);
            gate.boost(now);
            long base=1_000_000_000L/DesktopWire.FrameGate.framesPerSecond(speed,120);
            long fast=1_000_000_000L/DesktopWire.FrameGate.activeFramesPerSecond(speed,120);
            assertEquals(Math.max(0,resting-(base-fast)),gate.delayNs(now),0);
            assertTrue(fast<=base);
            // The next request, once the user has stopped, is back to normal.
            assertEquals(0,gate.delayNs(now+DesktopWire.FrameGate.BOOST_NS+base));
            gate.close();
        }
    }
}
