// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.net.*;
import java.nio.channels.*;
import java.nio.file.*;

public final class Smoke implements DesktopWire.Screen {
    BufferedImage image;
    int frames;
    public void start(int w,int h) { image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB); }
    public void pixels(int x,int y,int w,int h,int[] argb) { image.setRGB(x,y,w,h,argb,0,w); }
    public void present() { frames++; }
    public void copy(int x,int y,int w,int h,int fromX,int fromY) {
        image.setRGB(x,y,w,h,image.getRGB(fromX,fromY,w,h,null,0,w),0,w);
    }

    private enum Scene { APP, ORIGINAL, INSET, TIDE, RIGHT, RESTORED }
    // Both bundled test backgrounds are square, with a warm sun over blue
    // water. Use wide RGB565 tolerances. An icon or pointer may cover some
    // samples, but a letterbox, black edge or stale scaled frame must fail.
    private boolean background(int x,int y) {
        int rgb=image.getRGB(x,y);
        int r=(rgb>>16)&255, g=(rgb>>8)&255, b=rgb&255;
        return b>=24 && Math.max(g,b)>=r+12;
    }
    private String coverage(Scene scene) {
        int w=image.getWidth(), h=image.getHeight(), side=Math.max(w,h);
        for(int y:new int[]{54,h/3,h*3/4,h-2}) {
            int painted=0;
            for(int i=0;i<80;i++) if(background((2*i+1)*w/160,y)) painted++;
            if(painted<48) return "row "+y+" covered "+painted+"/80";
        }
        for(int x:new int[]{1,w-2}) {
            int painted=0;
            for(int i=0;i<80;i++) if(background(x,54+(2*i+1)*(h-54)/160)) painted++;
            if(painted<48) return "column "+x+" covered "+painted+"/80";
        }
        // Check the crop, not just its palette. Both axes must use the
        // longer dimension; a stretched or fitted image moves the sun.
        int cx=w/2+side*(scene==Scene.TIDE ? 50 : 115)/1920;
        int cy=h/2-side*(scene==Scene.TIDE ? 15 : 50)/1920;
        int d=side*76/1920;
        for(int[] point:new int[][]{{cx,cy},{cx-d,cy},{cx+d,cy},{cx,cy-d},{cx,cy+d}}) {
            int x=point[0], y=point[1];
            if(y<54) continue;
            int rgb=image.getRGB(x,y);
            int r=(rgb>>16)&255, g=(rgb>>8)&255, b=rgb&255;
            if(r<245 || g<200 || b<145 || b>230)
                return "missing sun "+x+","+y+" rgb="+Integer.toHexString(rgb);
        }
        if(scene==Scene.INSET || scene==Scene.RIGHT || scene==Scene.RESTORED) {
            boolean left=background(8,15),right=background(w-9,15);
            if(left!=(scene==Scene.INSET) || right!=(scene==Scene.RIGHT))
                return "unexpected panel edges in "+scene+" left="+left+" right="+right;
        }
        return null;
    }
    private static void action(Path dir,String command) throws IOException {
        try(OutputStream out=Files.newOutputStream(dir.resolve("in"),StandardOpenOption.WRITE)) {
            out.write((command+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
    }
    private void capture(DesktopWire c,String name) throws Exception {
        capture(c,name,Scene.APP);
    }
    private void capture(DesktopWire c,String name,Scene scene) throws Exception {
        // A geometry acknowledgement can precede xfdesktop's wallpaper paint.
        // Require two complete painted samples, with a bounded wait on slower ARM runners.
        Thread.sleep(1050);
        java.util.HashSet<Integer> colours=new java.util.HashSet<>();
        int consecutive=0;
        String problem=null;
        for(int i=0;i<24;i++) {
            Thread.sleep(115);
            c.update(false);
            c.frame();
            colours.clear();
            for(int y=0;y<image.getHeight();y+=13) for(int x=0;x<image.getWidth();x+=13) colours.add(image.getRGB(x,y));
            problem=scene==Scene.APP ? null : coverage(scene);
            consecutive=colours.size()>=12 && problem==null ? consecutive+1 : 0;
            if(i>=6 && consecutive>=2) break;
        }
        ImageIO.write(image,"png",new File("test-"+name+".png"));
        if(consecutive<2) throw new IOException("Unpainted framebuffer "+name+" "+problem);
        System.out.println("Painted "+name+" "+colours.size()+" colours, verified "+scene);
    }
    public static void main(String[] args) throws Exception {
        Path dir=Path.of(args[0]);
        try (SocketChannel s=SocketChannel.open(StandardProtocolFamily.UNIX)) {
            s.connect(UnixDomainSocketAddress.of(dir.resolve("display.sock")));
            Smoke sink=new Smoke();
            DesktopWire c=new DesktopWire(Channels.newInputStream(s),Channels.newOutputStream(s),sink);
            c.open(Files.readAllBytes(dir.resolve("viewer-key")));
            Scene wallpaper=Scene.ORIGINAL;
            for(int[] size:new int[][]{{720,1320},{720,696},{1280,720},{1368,248},{1280,720},
                    {1024,432},{720,1600},{1600,720},{720,1600},{720,1000}}) {
                int n=sink.frames;
                if(wallpaper==Scene.TIDE && size[1]==1600) {
                    // Coalesce a keyboard transition and rotation while a
                    // resize is in flight, then inspect the final portrait.
                    c.resize(1024,432);
                    c.resize(720,696);
                }
                c.resize(size[0],size[1]);
                do c.frame(); while(sink.image.getWidth()!=size[0] || sink.image.getHeight()!=size[1] || sink.frames==n);
                System.out.println("Desktop frame "+size[0]+" x "+size[1]);
                c.pointer(0,320,170);
                String name=(wallpaper==Scene.TIDE ? "tide-" : "")+size[0]+"x"+size[1];
                sink.capture(c,name,wallpaper);
                if(size[1]==1320) {
                    action(dir,"panel-inset-8-0");
                    sink.capture(c,"camera",Scene.INSET);
                    action(dir,"panel-inset-0-8");
                    sink.capture(c,"camera-right",Scene.RIGHT);
                    action(dir,"panel-inset-0-0");
                    sink.capture(c,"restored",Scene.RESTORED);
                }
                if(size[1]==1600 && wallpaper==Scene.ORIGINAL) {
                    action(dir,"wall-tide");
                    sink.capture(c,"tide",Scene.TIDE);
                    wallpaper=Scene.TIDE;
                } else if(size[1]==1600) {
                    action(dir,"wall-wallpaper");
                    wallpaper=Scene.ORIGINAL;
                }
            }
            c.pointer(1,30,22); c.pointer(0,30,22);
            sink.capture(c,"menu");
            c.key(0xff1b,true); c.key(0xff1b,false);
            Thread.sleep(500);
            c.pointer(1,201,23); c.pointer(0,201,23);
            Thread.sleep(2000);
            for(char k:"PenguinShell 42".toCharArray()) { c.key(k,true); c.key(k,false); }
            sink.capture(c,"editor");
            // Exercise the file manager and terminal in landscape, via the actual panel.
            c.resize(1280,720);
            do c.frame(); while(sink.image.getWidth()!=1280 || sink.image.getHeight()!=720);
            Thread.sleep(800);
            c.pointer(1,151,23); c.pointer(0,151,23);
            Thread.sleep(1800);
            sink.capture(c,"files");
            c.pointer(1,102,23); c.pointer(0,102,23);
            Thread.sleep(3500);
            for(char k:"id -u > xfce-probe".toCharArray()) { c.key(k,true); c.key(k,false); }
            c.key(0xff0d,true); c.key(0xff0d,false);
            sink.capture(c,"terminal");
            // Reach Readline through TigerVNC, Xfce Terminal and the real interactive
            // shell. Turn the completed line into echo before pressing Enter.
            for(char k:"sudo apt install libreoffice-wri".toCharArray()) { c.key(k,true); c.key(k,false); }
            c.key(0xff09,true); c.key(0xff09,false);
            Thread.sleep(950);
            sink.capture(c,"tab");
            c.key(0xffe3,true); c.key('a',true); c.key('a',false); c.key(0xffe3,false);
            for(char k:"echo ".toCharArray()) { c.key(k,true); c.key(k,false); }
            c.key(0xffe3,true); c.key('e',true); c.key('e',false); c.key(0xffe3,false);
            for(char k:"> xfce-completion".toCharArray()) { c.key(k,true); c.key(k,false); }
            c.key(0xff0d,true); c.key(0xff0d,false);
            Thread.sleep(900);
        }
    }
}
