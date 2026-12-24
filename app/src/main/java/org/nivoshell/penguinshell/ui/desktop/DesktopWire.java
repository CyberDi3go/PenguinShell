// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.BitSet;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

/** Deliberately small RFB 3.8 client. The transport is a private Unix socket.
 * No external address, browser, file transfer, or anonymous security type.
 * Clipboard text only crosses after the viewer asks for it, see {@link Clipboard}. */
final class DesktopWire {
    static final int BLOCK_PIXELS = 32 * 1024;

    // The fallback expands each channel by repeating its most significant bits.
    // Each input byte contributes independent bits, so two small tables cover
    // all 65,536 colours in 2 KiB. No table lookup is needed on the packed path.
    private static final int[] LOW = new int[256];
    private static final int[] HIGH = new int[256];
    static {
        for (int b = 0; b < 256; b++) {
            LOW[b] = argb(b);
            HIGH[b] = argb(b << 8);
        }
    }

    private static int argb(int rgb565) {
        int r = rgb565 >>> 11;
        int g = (rgb565 >>> 5) & 63;
        int b = rgb565 & 31;
        return 0xff000000 | ((r << 3 | r >>> 2) << 16)
                | ((g << 2 | g >>> 4) << 8) | (b << 3 | b >>> 2);
    }

    interface Screen {
        void start(int width, int height);
        /**
         * Consume a tightly packed little-endian RGB565 block synchronously.
         * The reader reuses the buffer immediately. Return false to receive
         * this block via pixels() instead, e.g. for an incompatible stride.
         */
        default boolean pixels565(int x, int y, int width, int height, ByteBuffer rgb) {
            return false;
        }
        void pixels(int x, int y, int width, int height, int[] pixels);
        void present();
        /** Move already painted pixels inside the current bitmap. Areas may overlap. */
        default void copy(int x, int y, int width, int height, int fromX, int fromY) {}
        /** Pointer image in premultiplied ARGB. An empty size hides the pointer. */
        default void cursor(int width, int height, int hotX, int hotY, int[] argb) {}
        /** An application moved the pointer, for example to resize a window by keyboard. */
        default void pointerMoved(int x, int y) {}
        default void monochromeFrame() {}
        default boolean acceptsMonochrome() { return false; }
    }
    /** Drain the requested frame, then sleep without polling or queuing another
     * framebuffer on the socket. Never wait while holding the writer lock. */
    static final class FrameGate {
        private volatile boolean active = true;
        private boolean hostActive=true, searching, closed;
        private volatile int layoutRevision;
        private long periodNs, lastRequestNs;
        private boolean scheduled;
        boolean active() { return active; }
        int revision() { return layoutRevision; }
        synchronized void invalidateLayout() { layoutRevision++; }

        /** The last profile follows the screen of the phone. */
        static final int SCREEN=3;
        static int framesPerSecond(int speed,int screen) {
            return speed==0 ? 12 : speed==1 ? 30 : speed==2 ? 60 : screenRate(screen);
        }
        /** Hertz of a real screen. An odd report from a driver never goes far. */
        static int screenRate(float hertz) { return Math.max(60,Math.min(240,Math.round(hertz))); }
        /** Rate while the user is touching, typing or scrolling. */
        static int activeFramesPerSecond(int speed,int screen) {
            return speed==0 ? 24 : speed==SCREEN ? screenRate(screen) : 60;
        }
        // Long enough to cover a page flip or the end of a scroll, short
        // enough for a video or a progress bar to fall back to the base rate.
        static final long BOOST_NS=1_200_000_000L;
        private long activePeriodNs, boostUntilNs;
        private boolean boosted;
        void setSpeed(int speed) { setSpeed(speed,60); }
        synchronized void setSpeed(int speed,int screen) {
            long period=1_000_000_000L/framesPerSecond(speed,screen);
            if(periodNs==period) return;
            periodNs=period;
            activePeriodNs=1_000_000_000L/activeFramesPerSecond(speed,screen);
            notifyAll(); // A faster profile can shorten an outstanding wait.
        }
        /** Input makes the next frames matter. Never creates a request by itself. */
        void boost() { boost(System.nanoTime()); }
        synchronized void boost(long now) {
            boolean waking=!boostedAt(now);
            boosted=true;
            boostUntilNs=now+BOOST_NS;
            if(waking && activePeriodNs<periodNs) notifyAll();
        }
        private boolean boostedAt(long now) { return boosted && boostUntilNs-now>0; }
        synchronized long delayNs(long now) {
            if(!scheduled) return 0;
            long period=boostedAt(now) ? Math.min(activePeriodNs,periodNs) : periodNs;
            return Math.max(0,period-(now-lastRequestNs));
        }

        // The launcher search and the Activity lifecycle can change in either
        // order. Only the last owner to release the pause can wake the reader.
        synchronized boolean setActive(boolean value) {
            hostActive=value;
            return reconcile();
        }
        synchronized boolean setSearching(boolean value) {
            searching=value;
            return reconcile();
        }
        private boolean reconcile() {
            boolean next=hostActive && !searching && !closed;
            if(active==next) return false;
            active=next;
            scheduled=false;
            if(next) notifyAll();
            else invalidateLayout();
            return true;
        }
        synchronized void close() {
            closed=true;
            active=false;
            notifyAll();
        }
        // Keep at most one update in flight. Throttle requests, not rendering
        // of received pixels or input. Static desktops block in the socket.
        synchronized boolean awaitNext(boolean incremental) throws InterruptedIOException {
            try {
                while(!closed) {
                    if(!active) { wait(); continue; }
                    long now=System.nanoTime();
                    long delay=incremental ? delayNs(now) : 0;
                    if(delay<=0) {
                        lastRequestNs=now;
                        scheduled=true;
                        return true;
                    }
                    wait(delay/1_000_000L,(int)(delay%1_000_000L));
                }
                return false;
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
    }
    private final FrameGate frames;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Screen screen;
    private volatile int width, height;
    private volatile boolean canResize;
    private int screenId;
    private int wantedW, wantedH, wantedRevision;
    private int sentW, sentH;
    private static void dimensions(int w,int h) throws IOException {
        check(w>0 && h>0 && w<=2048 && h<=2048 && w*h<=2097152);
    }

    /** RFB ExtendedDesktopSize. Wait for the server to advertise the extension,
     * and coalesce all resizes while a previous resize is outstanding. */
    void resize(int w,int h) throws IOException {
        resize(w,h,frames.revision());
    }
    synchronized void resize(int w,int h,int revision) throws IOException {
        dimensions(w,h);
        if(!frames.active() || revision!=frames.revision()) return;
        wantedW=w; wantedH=h; wantedRevision=revision;
        sendSize();
    }
    private void sendSize() throws IOException {
        if(!canResize || sentW!=0 || wantedW==0) return;
        // A pending IME resize can outlive the window that requested it.
        // Leave an in-flight reply intact, discard only the superseded request.
        if(!frames.active() || wantedRevision!=frames.revision()) {
            wantedW=wantedH=0;
            return;
        }
        if(wantedW==width && wantedH==height) { wantedW=wantedH=0; return; }
        out.writeByte(251); out.writeByte(0);
        out.writeShort(wantedW); out.writeShort(wantedH);
        out.writeByte(1); out.writeByte(0);
        out.writeInt(screenId); out.writeInt(0);
        out.writeShort(wantedW); out.writeShort(wantedH); out.writeInt(0);
        sentW=wantedW; sentH=wantedH;
        out.flush();
    }
    private boolean layout(int reason,int result,int w,int h,boolean extended) throws IOException {
        int id=0;
        if(extended) {
            int n=in.readUnsignedByte();
            discard(3);
            check(n==1);
            id=in.readInt();
            discard(12);
        }
        synchronized(this) {
            if(extended) {
                canResize=true;
                screenId=id;
                if(reason==1) {
                    // A reply only completes the size actually sent. During rotation
                    // or IME animation there may already be a newer size queued.
                    if(sentW==wantedW && sentH==wantedH) wantedW=wantedH=0;
                    sentW=sentH=0;
                    if(result!=0) return false;
                }
            }
            dimensions(w,h);
            if(width!=w || height!=h) {
                startFrame(w,h);
                return true;
            }
            return false;
        }
    }
    private final int[] firstColours=new int[8];
    private int colourCount;
    private boolean presented;
    private boolean complete,requestedMissing;
    private BitSet coverage;
    private void startFrame(int w,int h) {
        width=w;
        height=h;
        presented=complete=requestedMissing=false;
        coverage=null;
        colourCount=0;
        screen.start(w,h);
    }

    // A resize can be followed by a small, colourful panel update before
    // the full repaint. Do not expose the unpainted black part of the new
    // bitmap. Track the union of split rectangles, including overlaps, only
    // until the first complete frame. A full-size rectangle needs no map.
    private void cover(int x,int y,int w,int h) {
        if(complete) return;
        if(w==width && h==height) {
            complete=true;
            coverage=null;
            return;
        }
        if(coverage==null) coverage=new BitSet(width*height);
        for(int row=y;row<y+h;row++) {
            int offset=row*width+x;
            coverage.set(offset,offset+w);
        }
    }
    // Count distinct wire values before either delivery path. RGB565 expansion
    // is one-to-one, so this preserves the original splash-screen threshold.
    private void noteColours(int count) {
        int last = -1;
        outer: for (int i = 0; i < count && colourCount < firstColours.length; i++) {
            int value = (bytes[2 * i] & 255) | ((bytes[2 * i + 1] & 255) << 8);
            if (value == last) continue; // Long, flat runs on the initial blank screen.
            last = value;
            for (int j = 0; j < colourCount; j++) {
                if (firstColours[j] == value) continue outer;
            }
            firstColours[colourCount++] = value;
        }
    }
    private final byte[] bytes = new byte[BLOCK_PIXELS * 2];
    private final ByteBuffer packed = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
    private final int[] pixels = new int[BLOCK_PIXELS];

    /** Limit memory and time spent under the view's lock to one block of whole rows. */
    private void readRectangle(int x, int y, int width, int height) throws IOException {
        int rowsPerBlock = BLOCK_PIXELS / width;
        for (int row = 0; row < height; row += rowsPerBlock) {
            int rows = Math.min(height - row, rowsPerBlock);
            int count = width * rows;
            in.readFully(bytes, 0, count * 2);
            packed.clear();
            packed.limit(count * 2);
            if (!presented && colourCount < firstColours.length) noteColours(count);
            if (screen.pixels565(x, y + row, width, rows, packed)) continue;

            for (int i = 0; i < count; i++) {
                pixels[i] = LOW[bytes[2 * i] & 255] | HIGH[bytes[2 * i + 1] & 255];
            }
            screen.pixels(x, y + row, width, rows, pixels);
        }
    }

    private static final int CURSOR=-314;
    private static final int POINTER_POSITION=0x574d5666;
    private static final int MAX_CURSOR=128;
    private void readCursor(int hotX,int hotY,int w,int h) throws IOException {
        check(w<=MAX_CURSOR && h<=MAX_CURSOR && in.readInt()==0);
        int count=w*h;
        int[] argb=new int[count];
        if(count>0) {
            in.readFully(bytes,0,count*4);
            for(int i=0;i<count;i++) {
                argb[i]=(bytes[4*i+3]&255)<<24 | (bytes[4*i]&255)<<16
                    | (bytes[4*i+1]&255)<<8 | (bytes[4*i+2]&255);
            }
        }
        screen.cursor(count==0 ? 0 : w,count==0 ? 0 : h,
            Math.max(0,Math.min(hotX,Math.max(0,w-1))),Math.max(0,Math.min(hotY,Math.max(0,h-1))),argb);
    }

    /** Explicit text exchange with the guest. Copying in Xfce only tells the
     * viewer that some text exists. It is transferred when the viewer asks.
     * Likewise {@link #offer} announces text and the guest fetches it on paste. */
    static final class Clipboard {
        static final int ENCODING=0xC0A1E5CE;
        static final int MAX_CHARS=200_000;
        private static final int TEXT=1, CAPS=1<<24, REQUEST=1<<25, PEEK=1<<26, NOTIFY=1<<27, PROVIDE=1<<28;
        interface Source { String text(); }
        interface Listener {
            void available();
            void received(String text);
        }
        private Clipboard() {}

        static byte[] pack(String text) throws IOException {
            if(text.length()>MAX_CHARS) text=text.substring(0,Character.isHighSurrogate(text.charAt(MAX_CHARS-1))
                ? MAX_CHARS-1 : MAX_CHARS);
            byte[] utf8=text.replace("\0","").replace("\r\n","\n").replace('\r','\n').replace("\n","\r\n").getBytes("UTF-8");
            ByteArrayOutputStream packed=new ByteArrayOutputStream(utf8.length/2+64);
            DataOutputStream d=new DataOutputStream(new java.util.zip.DeflaterOutputStream(packed));
            d.writeInt(utf8.length+1);
            d.write(utf8);
            d.writeByte(0);
            d.close();
            return packed.toByteArray();
        }
        static String unpack(byte[] packed) throws IOException {
            DataInputStream d=new DataInputStream(new java.util.zip.InflaterInputStream(new ByteArrayInputStream(packed)));
            int length=d.readInt();
            check(length>=0 && length<=MAX_CHARS*8);
            byte[] utf8=new byte[length];
            d.readFully(utf8);
            while(length>0 && utf8[length-1]==0) length--;
            return new String(utf8,0,length,"UTF-8").replace("\r\n","\n");
        }
    }
    private Clipboard.Source offered;
    private volatile Clipboard.Listener clipboard;
    private boolean clipboardReady, wanted;
    void setClipboard(Clipboard.Listener listener) { clipboard=listener; }
    private void clipMessage(int flags,byte[] body) throws IOException {
        out.writeByte(6); out.writeByte(0); out.writeShort(0);
        out.writeInt(-(4+body.length));
        out.writeInt(flags);
        out.write(body);
        out.flush();
    }
    /** Announce text without reading it. The source runs on the reader thread when an application pastes. */
    synchronized boolean offer(Clipboard.Source source) throws IOException {
        if(!clipboardReady) return false;
        offered=source;
        clipMessage(Clipboard.NOTIFY | (source==null ? 0 : Clipboard.TEXT),new byte[0]);
        return true;
    }
    synchronized boolean requestText() throws IOException {
        if(!clipboardReady) return false;
        wanted=true;
        clipMessage(Clipboard.REQUEST|Clipboard.TEXT,new byte[0]);
        return true;
    }
    private void readClipboard() throws IOException {
        discard(3);
        int length=in.readInt();
        // Plain Latin-1 is never requested. Skip it in bounded steps.
        if(length>=0) { skip(length); return; }
        length=-length;
        check(length>=4);
        int flags=in.readInt();
        length-=4;
        if((flags&Clipboard.CAPS)!=0) {
            skip(length);
            synchronized(this) {
                clipboardReady=true;
                // A zero size asks the guest to announce text, never to push it.
                clipMessage(Clipboard.CAPS|Clipboard.REQUEST|Clipboard.PEEK|Clipboard.NOTIFY|Clipboard.PROVIDE|Clipboard.TEXT,
                    new byte[4]);
            }
            return;
        }
        Clipboard.Listener listener=clipboard;
        if((flags&Clipboard.PROVIDE)!=0) {
            boolean expected;
            synchronized(this) { expected=wanted; wanted=false; }
            if(!expected) { skip(length); return; }
            String text="";
            if((flags&Clipboard.TEXT)==0 || length>4*1024*1024) skip(length);
            else {
                byte[] packed=new byte[length];
                in.readFully(packed);
                // A huge or damaged copy is not worth losing the desktop for.
                try { text=Clipboard.unpack(packed); } catch(IOException unusable) { text=""; }
            }
            if(listener!=null) listener.received(text);
            return;
        }
        skip(length);
        if((flags&Clipboard.NOTIFY)!=0) {
            if((flags&Clipboard.TEXT)!=0 && listener!=null) listener.available();
        } else if((flags&Clipboard.REQUEST)!=0 && (flags&Clipboard.TEXT)!=0) {
            Clipboard.Source source;
            synchronized(this) { source=offered; }
            // Never hold the writer lock while Android reads its clipboard.
            String text=source==null ? null : source.text();
            byte[] body=Clipboard.pack(text==null ? "" : text);
            synchronized(this) { clipMessage(Clipboard.PROVIDE|Clipboard.TEXT,body); }
        } else if((flags&Clipboard.PEEK)!=0) {
            synchronized(this) {
                clipMessage(Clipboard.NOTIFY|(offered==null ? 0 : Clipboard.TEXT),new byte[0]);
            }
        }
    }
    private void skip(int length) throws IOException {
        while(length>0) {
            int n=Math.min(length,bytes.length);
            in.readFully(bytes,0,n);
            length-=n;
        }
    }

    DesktopWire(InputStream input, OutputStream output, Screen screen) {
        this(input,output,screen,new FrameGate());
    }
    DesktopWire(InputStream input, OutputStream output, Screen screen, FrameGate frames) {
        this.frames = frames;
        this.in = new DataInputStream(new BufferedInputStream(input,65536));
        this.out = new DataOutputStream(new BufferedOutputStream(output,1024));
        this.screen = screen;
    }
    private static void check(boolean ok) throws IOException {
        if (!ok) throw new IOException("Unexpected desktop protocol");
    }
    private void discard(int length) throws IOException {
        check(length >= 0 && length <= 65536);
        in.readFully(bytes,0,length);
    }
    void open(byte[] secret) throws Exception {
        try {
            check(secret.length == 8);
            byte[] hello = new byte[12];
            in.readFully(hello);
            check(Arrays.equals(hello, "RFB 003.008\n".getBytes("US-ASCII")));
            out.write(hello);
            out.flush();
            check(in.readUnsignedByte() == 1 && in.readUnsignedByte() == 2);
            out.writeByte(2);
            out.flush();
            byte[] challenge = new byte[16];
            in.readFully(challenge);
            // VncAuth requires DES with bit-reversed key bytes. Never send the key itself.
            for (int i=0; i<8; i++) secret[i] = (byte)(Integer.reverse(secret[i] & 255) >>> 24);
            Cipher cipher = Cipher.getInstance("DES/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(secret,"DES"));
            out.write(cipher.doFinal(challenge));
            out.flush();
            check(in.readInt()==0);
        } finally { Arrays.fill(secret,(byte)0); }
        out.writeByte(1);
        out.flush();
        width = in.readUnsignedShort();
        height = in.readUnsignedShort();
        dimensions(width,height);
        discard(16);
        discard(in.readInt());
        // True colour, little endian RGB565, raw dirty rectangles, no compression on loopback.
        out.write(new byte[]{0,0,0,0,16,16,0,1,0,31,0,63,0,31,11,5,0,0,0,0});
        // CopyRect turns a window drag into 16 bytes instead of all its pixels.
        // The pointer image lets the viewer move it at the panel's own rate.
        int[] encodings={0,1,-308,-223,CURSOR,POINTER_POSITION,Clipboard.ENCODING};
        out.write(new byte[]{2,0,0,(byte)encodings.length});
        for(int encoding:encodings) out.writeInt(encoding);
        startFrame(width,height);
        update(false);
    }
    synchronized void update(boolean incremental) throws IOException {
        out.writeByte(3);
        out.writeBoolean(incremental);
        out.writeInt(0);
        out.writeShort(width);
        out.writeShort(height);
        out.flush();
    }
    void frame() throws IOException {
        while (true) {
            int type = in.readUnsignedByte();
            if (type == 0) break;
            if (type == 2) continue;
            check(type == 3);
            readClipboard();
        }
        in.readUnsignedByte();
        int n = in.readUnsignedShort();
        check(n<=16384);
        int layouts=0; int budget = width*height*4; boolean refresh=false; boolean dirty=false;
        for(int rect=0; rect<n; rect++) {
            int x=in.readUnsignedShort(), y=in.readUnsignedShort();
            int w=in.readUnsignedShort(), h=in.readUnsignedShort();
            int encoding=in.readInt();
            if(encoding==-308 || encoding==-223) {
                if(++layouts>128) throw new IOException("Too many size events");
                if(layout(x,y,w,h,encoding==-308)) {
                    refresh=true;
                    dirty=false; // Previous rectangles belong to the old bitmap.
                    budget=width*height*4;
                }
                continue;
            }
            if(encoding==CURSOR) {
                if(++layouts>128) throw new IOException("Too many cursor events");
                readCursor(x,y,w,h);
                continue;
            }
            if(encoding==POINTER_POSITION) {
                if(++layouts>128) throw new IOException("Too many cursor events");
                screen.pointerMoved(Math.min(x,width-1),Math.min(y,height-1));
                continue;
            }
            // The splash timeout can expose a terminal with fewer than eight
            // colours. Continue repainting that terminal after the timeout.
            if(!dirty && !presented && screen.acceptsMonochrome()) presented=true;
            dirty=true;
            check((encoding==0 || encoding==1) && w>0 && h>0 && x+w<=width && y+h<=height);
            budget -= w*h;
            check(budget>=0);
            if(encoding==1) {
                int fromX=in.readUnsignedShort(), fromY=in.readUnsignedShort();
                check(fromX+w<=width && fromY+h<=height);
                // Copied pixels are only as good as their source. They never
                // complete the first frame after a change of resolution.
                screen.copy(x,y,w,h,fromX,fromY);
                continue;
            }
            readRectangle(x, y, w, h);
            cover(x,y,w,h);
        }
        if(coverage!=null && coverage.nextClearBit(0)>=width*height) {
            complete=true;
            coverage=null;
        }
        if (dirty && !complete) {
            // Ask once in case the rest of the desktop is stationary.
            if(!requestedMissing) refresh=true;
            requestedMissing=true;
        } else if (dirty && (presented || colourCount==firstColours.length)) {
            presented=true;
            screen.present();
        } else if (dirty) {
            screen.monochromeFrame();
        }
        if (!frames.awaitNext(!refresh && dirty && presented)) return;
        synchronized (this) { sendSize(); }
        update(!refresh);
    }
    private void writePointer(int mask,int x,int y) throws IOException {
        out.writeByte(5);
        out.writeByte(mask);
        out.writeShort(Math.max(0,Math.min(x,width-1)));
        out.writeShort(Math.max(0,Math.min(y,height-1)));
    }
    synchronized void pointer(int mask,int x,int y) throws IOException {
        writePointer(mask,x,y);
        out.flush();
    }
    synchronized void click(int button,int x,int y) throws IOException {
        writePointer(button,x,y);
        writePointer(0,x,y);
        out.flush();
    }
    // Preserve held mouse buttons during every wheel pulse, including drag-and-scroll.
    synchronized void wheel(int mask,int x,int y,int dx,int dy) throws IOException {
        for(int i=0;i<Math.min(8,Math.abs(dy));i++) {
            writePointer(mask|(dy>0?8:16),x,y);
            writePointer(mask,x,y);
        }
        for(int i=0;i<Math.min(8,Math.abs(dx));i++) {
            writePointer(mask|(dx>0?64:32),x,y);
            writePointer(mask,x,y);
        }
        out.flush();
    }
    private void writeKey(int symbol,boolean down) throws IOException {
        out.writeByte(4);
        out.writeBoolean(down);
        out.writeShort(0);
        out.writeInt(symbol);
    }
    synchronized void key(int symbol,boolean down) throws IOException {
        writeKey(symbol,down);
        out.flush();
    }
    synchronized void chord(int modifier,int second,int sym) throws IOException {
        if(modifier!=0) writeKey(modifier,true);
        if(second!=0) writeKey(second,true);
        if(modifier==0xffe1 || second==0xffe1) sym=DesktopInput.shifted(sym);
        writeKey(sym,true); writeKey(sym,false);
        if(second!=0) writeKey(second,false);
        if(modifier!=0) writeKey(modifier,false);
        out.flush();
    }
    private void writeStroke(int mask,int sym) throws IOException {
        boolean ctrl=(mask&DesktopInput.CTRL)!=0;
        boolean alt=(mask&DesktopInput.ALT)!=0;
        boolean shift=(mask&DesktopInput.SHIFT)!=0;
        if(ctrl) writeKey(0xffe3,true);
        if(alt) writeKey(0xffe9,true);
        if(shift) {
            writeKey(0xffe1,true);
            sym=DesktopInput.shifted(sym);
        }
        writeKey(sym,true);
        writeKey(sym,false);
        if(shift) writeKey(0xffe1,false);
        if(alt) writeKey(0xffe9,false);
        if(ctrl) writeKey(0xffe3,false);
    }

    synchronized void modifiedKey(int mask,int sym) throws IOException {
        writeStroke(mask,sym);
        out.flush();
    }

    // Avoid hundreds of single-key writes on a long Android selection delete.
    void delete(int back,int forward,int mask) throws IOException {
        for(int i=0;i<back+forward;) {
            synchronized(this) {
                for(int n=0;n<32 && i<back+forward;n++,i++)
                    writeStroke(i==0 ? mask : 0,i<back ? 0xff08 : 0xffff);
                out.flush();
            }
        }
    }

    // Flush text in small blocks instead of one socket write per key edge.
    void text(String text,int mask) throws IOException {
        for(int i=0;i<text.length();) {
            synchronized(this) {
                for(int n=0;n<32 && i<text.length();n++) {
                    int cp=text.codePointAt(i);
                    i+=Character.charCount(cp);
                    if(cp=='\r' && i<text.length() && text.charAt(i)=='\n') i++;
                    int sym=DesktopInput.symbol(cp);
                    if(sym!=0) { writeStroke(mask,sym); mask=0; }
                }
                out.flush();
            }
        }
    }
}
