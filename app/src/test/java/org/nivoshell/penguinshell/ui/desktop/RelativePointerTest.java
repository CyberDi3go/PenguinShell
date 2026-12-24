// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.*;
import java.nio.*;
import java.util.Arrays;

public class RelativePointerTest {
    private static ByteBuffer bytes(int size) { return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN); }
    /** What a display with one screen and XTEST as extension 132 answers. */
    private static byte[] answers(boolean xtest) {
        ByteBuffer b=bytes(8+88+32+32+32);
        b.put((byte)1).put((byte)0).putShort((short)11).putShort((short)0).putShort((short)(88/4));
        int setup=b.position();
        b.putShort(setup+16,(short)5).put(setup+21,(byte)1).putInt(setup+32+8+8,0x123);
        b.position(setup+88);
        int query=b.position();
        b.put(query,(byte)1).put(query+8,(byte)(xtest ? 1 : 0)).put(query+9,(byte)132);
        b.put(query+32,(byte)22); // A notice in between.
        b.put(query+64,(byte)1).putShort(query+64+16,(short)640).putShort(query+64+18,(short)-3);
        return b.array();
    }
    /** Hands over the last answers only once they are asked for, as a display does. */
    private static final class Display extends ByteArrayInputStream {
        Display(byte[] all,int later) { super(all,0,all.length-later); }
        void answer() { count=buf.length; }
    }
    private static final byte[] KEY=new byte[16];
    static { Arrays.fill(KEY,(byte)7); }

    @Test public void movesByDistanceAndKeepsTrackOfButtons() throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Display display=new Display(answers(true),32);
        RelativePointer p=new RelativePointer(display,out);
        p.open(KEY);
        byte[] hello=out.toByteArray();
        assertEquals(12+20+16+16,hello.length);
        assertEquals('l',hello[0]);
        assertArrayEquals(KEY,Arrays.copyOfRange(hello,32,48));
        out.reset();
        p.move(-70000,3);
        ByteBuffer move=ByteBuffer.wrap(out.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(36,move.limit());
        assertEquals(132,move.get(0)&255); assertEquals(2,move.get(1)); assertEquals(9,move.getShort(2));
        assertEquals(6,move.get(4)); assertEquals(1,move.get(5)); // Motion, by a distance.
        assertEquals(-4096,move.getShort(24)); assertEquals(3,move.getShort(26));
        out.reset();
        p.buttons(5);
        assertEquals("4:1 4:3",steps(out)); assertEquals(5,p.held());
        p.buttons(4); assertEquals("5:1",steps(out));
        p.buttons(4); assertEquals("",steps(out));
        p.click(8); assertEquals("4:4 5:4",steps(out));
        display.answer();
        assertArrayEquals(new int[]{640,-3},p.position());
    }
    private static String steps(ByteArrayOutputStream out) {
        byte[] b=out.toByteArray(); out.reset();
        StringBuilder s=new StringBuilder();
        for(int i=0;i<b.length;i+=36) s.append(i==0 ? "" : " ").append(b[i+4]).append(':').append(b[i+5]);
        return s.toString();
    }

    @Test public void refusesDisplaysThatCannotDoIt() throws IOException {
        byte[] denied=answers(true); denied[0]=0;
        for(byte[] answer:new byte[][]{answers(false),denied,Arrays.copyOf(answers(true),50)}) {
            RelativePointer p=new RelativePointer(new ByteArrayInputStream(answer),new ByteArrayOutputStream());
            try { p.open(KEY); fail(); } catch(IOException expected) { }
        }
    }

    @Test public void findsTheKeyOfTheDisplay() throws IOException {
        ByteArrayOutputStream file=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(file);
        entry(d,"XDM-AUTHORIZATION-1",new byte[16]);
        entry(d,"MIT-MAGIC-COOKIE-1",KEY);
        byte[] whole=file.toByteArray();
        assertArrayEquals(KEY,RelativePointer.cookie(new ByteArrayInputStream(whole)));
        assertNull(RelativePointer.cookie(new ByteArrayInputStream(new byte[0])));
        try { RelativePointer.cookie(new ByteArrayInputStream(whole,0,whole.length-4)); fail(); } catch(EOFException expected) { }
    }
    private static void entry(DataOutputStream d,String kind,byte[] key) throws IOException {
        d.writeShort(256); d.writeUTF("localhost"); d.writeUTF("27"); d.writeUTF(kind);
        d.writeShort(key.length); d.write(key);
    }
}
