// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.*;
import java.util.concurrent.*;
import java.time.Instant;
import java.util.Random;

/** JVM endurance test for the production viewer. All events are local, synthetic
 * and deterministic. No network, Android device, or desktop login needed. */
public final class DisplayEndurance implements DesktopWire.Screen {
    private final DesktopWire.FrameGate gate = new DesktopWire.FrameGate();
    private final DisplaySize.Viewport viewport = new DisplaySize.Viewport();
    private final DisplaySize.Projection projection = new DisplaySize.Projection();
    private final DesktopInput.PointerSamples pointer = new DesktopInput.PointerSamples();
    private final ExecutorService reader = Executors.newSingleThreadExecutor();
    private final Random rng = new Random(32);
    private final byte[] packet = new byte[3200000];
    private final java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(packet);
    private final ByteArrayOutputStream writes = new ByteArrayOutputStream();
    private final DesktopWire wire;
    private int available, offset, w, h, expected, first;
    private long frames, changes, paused, area, inputs, checked;
    private final long began=System.nanoTime();

    DisplayEndurance() {
        wire = new DesktopWire(new InputStream(){
            @Override public int read() {
                if(offset>=available) return -1;
                return packet[offset++]&255;
            }
            @Override public int read(byte[] b,int off,int len) {
                if(offset>=available) return -1;
                int n=Math.min(available-offset,len);
                System.arraycopy(packet,offset,b,off,n);
                offset+=n;
                return n;
            }
        },writes,this,gate);
    }

    private static void require(boolean ok) {
        if(!ok) throw new AssertionError("Viewer invariant failed");
    }
    @Override public void start(int width,int height) { w=width; h=height; changes++; }
    @Override public void pixels(int x,int y,int width,int height,int[] values) {
        require(x>=0 && y>=0 && x+width<=w && y+height<=h);
        if(first==0) first=values[0];
        require((values[width*height-1]>>>24)==255);
        area+=(long)width*height;
    }
    @Override public void present() { require(first==expected); frames++; }

    private void update(int newW,int newH,boolean switchApp) throws Exception {
        writes.reset();
        buf.clear();
        boolean changing=w!=newW || h!=newH;
        buf.putInt(changing ? 2 : 1);
        if(changing) {
            if(w>0) {
                wire.resize(newW,newH);
                require(writes.size()==24 && (writes.toByteArray()[0]&255)==251);
            }
            buf.putShort((short)(w==0 ? 0 : 1)).putShort((short)0)
               .putShort((short)newW).putShort((short)newH).putInt(-308);
            buf.putInt(1<<24).putInt(1).putInt(0)
               .putShort((short)newW).putShort((short)newH).putInt(0);
        }
        int rw=changing?newW:Math.min(newW,16+rng.nextInt(300));
        int rh=changing?newH:Math.min(newH,8+rng.nextInt(160));
        buf.putShort((short)rng.nextInt(newW-rw+1)).putShort((short)rng.nextInt(newH-rh+1));
        buf.putShort((short)rw).putShort((short)rh).putInt(0);
        int color=(int)frames&65535;
        int red=color>>11,green=(color>>5)&63,blue=color&31;
        expected=0xff000000|((red<<3|red>>2)<<16)|((green<<2|green>>4)<<8)|(blue<<3|blue>>2);
        first=0;
        for(int i=0;i<rw*rh;i++){
            int c=i+color;
            buf.put((byte)c).put((byte)(c>>8));
        }
        available=buf.position();offset=0;
        long before=frames;
        if(switchApp) {
            int beforePause=gate.revision();
            gate.setSearching(true);
            gate.setActive(false);
            viewport.pauseForSearch();
            Future<Void> next=reader.submit(()->{wire.frame();return null;});
            boolean reversed=rng.nextBoolean();
            if(reversed) gate.setSearching(false); else gate.setActive(true);
            Thread.sleep(25+rng.nextInt(110));
            require(!gate.active() && !next.isDone());
            int n=writes.size();
            wire.resize(640, 480,beforePause);
            require(writes.size()==n);
            if(reversed) gate.setActive(true); else gate.setSearching(false);
            next.get(3,TimeUnit.SECONDS);
            require(gate.active());
            viewport.resume(System.nanoTime()/1000000);
            require(viewport.hold(viewport.width(),Math.max(1,viewport.height()/3)));
            viewport.settle(viewport.width(),viewport.height());
            paused++;
        } else wire.frame();
        require(frames==before+1 && offset==available && w==newW && h==newH);
        require(writes.size()==(changing && before>0?34:10));
    }
    private void input() throws IOException {
        int x=rng.nextInt(w), y=rng.nextInt(h);
        pointer.reset();
        require(pointer.changed(0,x,y) && !pointer.changed(0,x,y));
        writes.reset();
        wire.pointer(0,x,y);
        wire.click(1,x,y);
        wire.wheel(1,x,y,0,1);
        byte[] sent=writes.toByteArray();
        require(sent.length==30 && sent[1]==0 && sent[7]==1 && sent[13]==0 && sent[19]==9 && sent[25]==1);
        inputs++;
    }
    private void report(String phase) {
        Runtime rt=Runtime.getRuntime();
        System.out.printf("%s %s seconds=%d frames=%d resizes=%d pixels=%d pauses=%d input_sequences=%d geometries=%d heapKiB=%d%n",
                Instant.now(),phase,(System.nanoTime()-began)/1_000_000_000L,frames,changes,area,paused,inputs,checked,(rt.totalMemory()-rt.freeMemory())/1024);
    }
    private void exercise(long seconds,int period) throws Exception {
        int[][] screens={{1080,2340},{1440,3088},{1080,2400},{720,1600},{2560,1440},{1856,2160},{1440,900},{1080,2520},{360,640},{1840,2208}};
        long end=began+seconds*1000000000L, reportAt=began;
        try {
            do {
                int[] phone=screens[rng.nextInt(screens.length)];
                int pw=phone[0], ph=phone[1];
                if(rng.nextBoolean()){int t=pw;pw=ph;ph=t;}
                int mode=rng.nextInt(3)-1;
                float density=1f+rng.nextInt(13)*.25f;
                for(int half=0;half<3 && System.nanoTime()<end;half++) {
                    int height=half==1 ? Math.max(ph/3,(int)(ph*.46)-rng.nextInt(50)) : ph;
                    int[] size=DisplaySize.fit(pw,height,density,mode);
                    int cw=size[0],ch=size[1];
                    require(cw>=8 && ch>=8 && cw<=1800 && ch<=1800 && cw%8==0 && ch%8==0);
                    require(cw*ch<=(mode<0?980000:mode>0?1580000:1330000));
                    projection.reset();
                    projection.place(pw,height,cw,ch,1f);
                    if(pw*4>=height && pw<=12*height && !projection.fills)
                        throw new AssertionError("Gap: "+pw+"x"+height+" -> "+cw+"x"+ch+" d="+density+" m="+mode);
                    require(Math.abs(projection.left*2+projection.width-pw)<.01f);
                    viewport.settle(pw,height);
                    checked++;
                    for(int i=0;i<40 && System.nanoTime()<end;i++){
                        update(cw,ch,half==2 && i==12);
                        if((i%3)==0)input();
                        if(period>0)Thread.sleep(period);
                    }
                    if(System.nanoTime()>=reportAt) {
                        report("running");reportAt=System.nanoTime()+300_000_000_000L;
                    }
                }
            } while(System.nanoTime()<end);
        } finally {
            gate.close();
            reader.shutdownNow();
            require(reader.awaitTermination(3,TimeUnit.SECONDS));
        }
        report("PASS");
    }
    public static void main(String[] args) throws Exception {
        long seconds=args.length==0?60:Long.parseLong(args[0]);
        int period=args.length<2?48:Integer.parseInt(args[1]);
        if(seconds<1 || seconds>86400 || period<0 || period>1000) throw new IllegalArgumentException();
        new DisplayEndurance().exercise(seconds,period);
    }
}
