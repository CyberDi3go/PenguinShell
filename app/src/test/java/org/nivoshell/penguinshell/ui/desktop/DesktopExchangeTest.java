// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.*;
import java.util.*;

import org.junit.Test;

import static org.junit.Assert.*;

/** Pointer, moved areas and clipboard, over the production reader and writer. */
public final class DesktopExchangeTest {
    private static final int CAPS=1<<24, REQUEST=1<<25, PEEK=1<<26, NOTIFY=1<<27, PROVIDE=1<<28;

    private static class Sink implements DesktopWire.Screen {
        final List<String> events=new ArrayList<>();
        int[] cursor;
        @Override public void start(int w,int h) { events.add("start"); }
        @Override public void pixels(int x,int y,int w,int h,int[] rgb) { events.add("pixels"); }
        @Override public void present() { events.add("present"); }
        @Override public void copy(int x,int y,int w,int h,int fromX,int fromY) {
            events.add("copy "+x+" "+y+" "+w+" "+h+" "+fromX+" "+fromY);
        }
        @Override public void cursor(int w,int h,int hotX,int hotY,int[] argb) {
            events.add("cursor "+w+" "+h+" "+hotX+" "+hotY);
            cursor=argb;
        }
        @Override public void pointerMoved(int x,int y) { events.add("pointer "+x+" "+y); }
    }
    private static final class Text implements DesktopWire.Clipboard.Listener {
        int announced;
        final List<String> texts=new ArrayList<>();
        @Override public void available() { announced++; }
        @Override public void received(String text) { texts.add(text); }
    }

    private final ByteArrayOutputStream data=new ByteArrayOutputStream();
    private final DataOutputStream guest=new DataOutputStream(data);
    private final ByteArrayOutputStream sent=new ByteArrayOutputStream();
    private final Sink sink=new Sink();
    private final Text text=new Text();
    private DesktopWire wire;

    private void header() throws IOException {
        guest.writeBytes("RFB 003.008\n");
        guest.writeByte(1);
        guest.writeByte(2);
        guest.write(new byte[16]);
        guest.writeInt(0);
        guest.writeShort(64);
        guest.writeShort(32);
        guest.write(new byte[16]);
        guest.writeInt(0);
    }
    private void update(int rectangles) throws IOException { guest.writeShort(0); guest.writeShort(rectangles); }
    private void rect(int x,int y,int w,int h,int encoding) throws IOException {
        guest.writeShort(x); guest.writeShort(y); guest.writeShort(w); guest.writeShort(h); guest.writeInt(encoding);
    }
    private void paint() throws IOException {
        update(1);
        rect(0,0,64,32,0);
        for(int i=0;i<64*32;i++) guest.writeShort(i);
    }
    private void clip(int flags,byte[] body) throws IOException {
        guest.writeByte(3); guest.write(new byte[3]);
        guest.writeInt(-(4+body.length));
        guest.writeInt(flags);
        guest.write(body);
    }
    private DesktopWire open() throws Exception {
        wire=new DesktopWire(new ByteArrayInputStream(data.toByteArray()),sent,sink);
        wire.setClipboard(text);
        wire.open(new byte[8]);
        sent.reset();
        return wire;
    }
    /** Extended clipboard messages written by the viewer, as flags and body. */
    private List<Object[]> clips() throws IOException {
        List<Object[]> found=new ArrayList<>();
        DataInputStream d=new DataInputStream(new ByteArrayInputStream(sent.toByteArray()));
        while(d.available()>0) {
            int type=d.readUnsignedByte();
            if(type==3) { d.skipBytes(9); continue; }
            assertEquals(6,type);
            d.skipBytes(3);
            byte[] body=new byte[-d.readInt()-4];
            int flags=d.readInt();
            d.readFully(body);
            found.add(new Object[]{flags,body});
        }
        return found;
    }

    @Test public void pointerImageAndWarpArriveWithoutARepaint() throws Exception {
        header(); paint();
        update(2);
        rect(1,5,2,1,-314);
        guest.writeInt(0);
        guest.write(new byte[]{1,2,3,4, (byte)255,(byte)254,(byte)253,(byte)255});
        rect(70,9,0,0,0x574d5666);
        update(1);
        rect(0,0,0,0,-314);
        guest.writeInt(0);
        DesktopWire w=open();
        w.frame();
        sink.events.clear();
        w.frame();
        // The hot spot and the position are limited to what can be drawn.
        assertEquals(Arrays.asList("cursor 2 1 1 0","pointer 63 9"),sink.events);
        assertArrayEquals(new int[]{0x04010203,0xfffffefd},sink.cursor);
        w.frame();
        assertEquals("cursor 0 0 0 0",sink.events.get(2));
    }

    @Test public void hostilePointerIsRefused() throws Exception {
        header();
        update(1);
        rect(0,0,129,1,-314);
        guest.writeInt(0);
        DesktopWire w=open();
        assertThrows(IOException.class,w::frame);
    }

    @Test public void movedAreasStayInsideAndNeverCompleteTheFirstFrame() throws Exception {
        header();
        update(1);
        rect(0,0,64,32,1); guest.writeShort(0); guest.writeShort(0);
        paint();
        update(1);
        rect(0,0,64,24,1); guest.writeShort(0); guest.writeShort(8);
        update(1);
        rect(0,0,64,24,1); guest.writeShort(0); guest.writeShort(9);
        DesktopWire w=open();
        w.frame();
        assertFalse(sink.events.contains("present"));
        w.frame();
        assertTrue(sink.events.contains("present"));
        sink.events.clear();
        w.frame();
        assertEquals(Arrays.asList("copy 0 0 64 24 0 8","present"),sink.events);
        assertThrows(IOException.class,w::frame);
    }

    @Test public void textOnlyCrossesWhenSomebodyAsks() throws Exception {
        header();
        clip(CAPS|REQUEST|NOTIFY|PROVIDE|1,new byte[4]);
        clip(PROVIDE|1,DesktopWire.Clipboard.pack("sin pedir"));
        clip(NOTIFY|1,new byte[0]);
        paint();
        clip(PROVIDE|1,DesktopWire.Clipboard.pack("año €\nfin"));
        clip(PROVIDE|1,DesktopWire.Clipboard.pack("repetido"));
        paint();
        DesktopWire w=open();
        assertFalse(w.requestText()); // Not before the guest says it can.
        w.frame();
        assertEquals(1,text.announced);
        assertTrue(text.texts.isEmpty());
        assertTrue(w.requestText());
        w.frame();
        assertEquals(Arrays.asList("año €\nfin"),text.texts);
        List<Object[]> out=clips();
        assertEquals(CAPS|REQUEST|PEEK|NOTIFY|PROVIDE|1,out.get(0)[0]);
        assertArrayEquals("Size zero: announce, never push",new byte[4],(byte[])out.get(0)[1]);
        assertEquals(REQUEST|1,out.get(1)[0]);
        assertEquals(2,out.size());
    }

    @Test public void androidTextIsReadAtPasteTimeOnly() throws Exception {
        header();
        clip(CAPS|REQUEST|1,new byte[4]);
        paint();
        clip(PEEK,new byte[0]);
        clip(REQUEST|1,new byte[0]);
        paint();
        DesktopWire w=open();
        w.frame();
        int[] reads={0};
        assertTrue(w.offer(()->{ reads[0]++; return "ls -la\n"; }));
        assertEquals(0,reads[0]);
        w.frame();
        assertEquals(1,reads[0]);
        List<Object[]> out=clips();
        assertEquals(NOTIFY|1,out.get(1)[0]);
        assertEquals(NOTIFY|1,out.get(2)[0]);
        assertEquals(PROVIDE|1,out.get(3)[0]);
        assertEquals("ls -la\n",DesktopWire.Clipboard.unpack((byte[])out.get(3)[1]));
    }

    @Test public void damagedOrOversizeCopiesDoNotCloseTheDesktop() throws Exception {
        header();
        clip(CAPS|1,new byte[4]);
        paint();
        clip(PROVIDE|1,new byte[]{1,2,3,4,5,6,7,8});
        guest.writeByte(3); guest.write(new byte[3]);
        guest.writeInt(100_000); // Old style text is skipped, whatever its size.
        guest.write(new byte[100_000]);
        paint();
        ByteArrayOutputStream bomb=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(new java.util.zip.DeflaterOutputStream(bomb));
        d.writeInt(0x7fffffff); d.write(new byte[1000]); d.close();
        clip(PROVIDE|1,bomb.toByteArray());
        paint();
        DesktopWire w=open();
        w.frame();
        w.requestText();
        w.frame();
        w.requestText();
        w.frame();
        assertEquals(Arrays.asList("",""),text.texts);
    }

    @Test public void packedTextKeepsLinesAndWholeCharacters() throws Exception {
        for(String s:new String[]{"","a","dos\nlíneas\n","🐧 y ñ"})
            assertEquals(s,DesktopWire.Clipboard.unpack(DesktopWire.Clipboard.pack(s)));
        assertEquals("a\nb\nc",DesktopWire.Clipboard.unpack(DesktopWire.Clipboard.pack("a\r\nb\rc\0")));
        char[] many=new char[DesktopWire.Clipboard.MAX_CHARS+10];
        Arrays.fill(many,'x');
        many[DesktopWire.Clipboard.MAX_CHARS-1]='\ud83d';
        many[DesktopWire.Clipboard.MAX_CHARS]='\udc27';
        String cut=DesktopWire.Clipboard.unpack(DesktopWire.Clipboard.pack(new String(many)));
        assertEquals(DesktopWire.Clipboard.MAX_CHARS-1,cut.length());
        assertEquals('x',cut.charAt(cut.length()-1));
    }
}
