// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Moves the pointer of Xfce by a distance instead of to a place. RFB only
 * knows places, so a 3D game that turns with the mouse would stop turning at
 * the edge of the screen. This speaks the few words of X11 that it takes, with
 * the XTEST extension, over the private socket of the display. */
final class RelativePointer {
    private static final int MOTION=6, PRESS=4, RELEASE=5;
    private static final String AUTH="MIT-MAGIC-COOKIE-1";
    private final DataInputStream in;
    private final OutputStream out;
    // Recent X servers refuse any other byte order than their own, and every
    // processor that runs this app is little-endian.
    private final ByteBuffer request=buffer(new byte[512]);
    private int root, extension;
    private int held;

    RelativePointer(InputStream input,OutputStream output) {
        in=new DataInputStream(new BufferedInputStream(input,512));
        out=output;
    }
    private static ByteBuffer buffer(byte[] bytes) { return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); }
    private static void check(boolean ok) throws IOException { if(!ok) throw new IOException("Unexpected X11 answer"); }
    private void send() throws IOException {
        out.write(request.array(),0,request.position());
        out.flush();
        request.clear();
    }
    void open(byte[] cookie) throws IOException {
        check(cookie.length==16);
        request.put((byte)'l').put((byte)0).putShort((short)11).putShort((short)0)
            .putShort((short)AUTH.length()).putShort((short)cookie.length).putShort((short)0)
            .put(AUTH.getBytes("US-ASCII")).putShort((short)0).put(cookie);
        send();
        byte[] head=new byte[8];
        in.readFully(head);
        check(head[0]==1);
        byte[] rest=new byte[(buffer(head).getShort(6)&0xffff)*4];
        in.readFully(rest);
        check(rest.length>=32);
        ByteBuffer setup=buffer(rest);
        int screen=32+((setup.getShort(16)&0xffff)+3)/4*4+8*(setup.get(21)&255);
        check(rest.length>=screen+4);
        root=setup.getInt(screen);
        // QueryExtension
        request.put((byte)98).put((byte)0).putShort((short)4).putShort((short)5).putShort((short)0)
            .put("XTEST".getBytes("US-ASCII")).put(new byte[3]);
        send();
        ByteBuffer answer=reply();
        check(answer.get(8)!=0);
        extension=answer.get(9)&255;
    }
    /** The next reply. Notices that X sends to every program have no use here. */
    private ByteBuffer reply() throws IOException {
        byte[] message=new byte[32];
        while(true) {
            in.readFully(message);
            check(message[0]!=0);
            if(message[0]!=1) continue;
            ByteBuffer answer=buffer(message);
            check(answer.getInt(4)==0);
            return answer;
        }
    }
    private void fake(int type,int detail,int x,int y) {
        request.put((byte)extension).put((byte)2).putShort((short)9)
            .put((byte)type).put((byte)detail).putShort((short)0)
            .putInt(0).putInt(0).putLong(0).putShort((short)x).putShort((short)y).putLong(0);
    }
    private void flush() throws IOException {
        send();
        // Never let the notices pile up, or X would drop this connection.
        while(in.available()>=32) in.readFully(new byte[32]);
    }
    void move(int dx,int dy) throws IOException {
        fake(MOTION,1,limit(dx),limit(dy));
        flush();
    }
    private static int limit(int distance) { return Math.max(-4096,Math.min(4096,distance)); }

    int held() { return held; }
    /** The mask of RFB: bit 0 is the first button, and so on. */
    void buttons(int mask) throws IOException {
        for(int i=0;i<3;i++) if(((mask^held)>>i&1)!=0) fake((mask>>i&1)!=0 ? PRESS : RELEASE,i+1,0,0);
        held=mask&7;
        flush();
    }
    void click(int mask) throws IOException {
        for(int i=0;i<7;i++) if((mask>>i&1)!=0) { fake(PRESS,i+1,0,0); fake(RELEASE,i+1,0,0); }
        flush();
    }
    /** Where the pointer is now, as x and y. */
    int[] position() throws IOException {
        request.put((byte)38).put((byte)0).putShort((short)2).putInt(root); // QueryPointer
        send();
        ByteBuffer answer=reply();
        return new int[]{answer.getShort(16),answer.getShort(18)};
    }

    /** The key of the display from a file of xauth, or null. */
    static byte[] cookie(InputStream file) throws IOException {
        DataInputStream d=new DataInputStream(file);
        while(true) {
            try { d.readUnsignedShort(); } catch(EOFException end) { return null; }
            byte[][] parts=new byte[4][]; // Address, display, kind of key, key.
            for(int i=0;i<parts.length;i++) {
                parts[i]=new byte[d.readUnsignedShort()];
                d.readFully(parts[i]);
            }
            if(parts[3].length==16 && AUTH.equals(new String(parts[2],"US-ASCII"))) return parts[3];
        }
    }
}
