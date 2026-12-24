// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

/** Translation between Android text/gestures and the X desktop. No Android dependencies. */
final class DesktopInput {
    private DesktopInput() {}

    static int symbol(int code) {
        if(code==10 || code==13) return 0xff0d;
        if(code==9) return 0xff09;
        if(!Character.isValidCodePoint(code) || Character.isISOControl(code)
                || (code>=0xd800 && code<=0xdfff)) return 0;
        return code<=255 ? code : 0x01000000|code;
    }

    static final int CTRL=1, ALT=2, SHIFT=4;
    static final class NextModifiers {
        private int mask;
        private Runnable consumed;

        void set(int mask,Runnable consumed) {
            this.mask=mask & (CTRL|ALT|SHIFT);
            this.consumed=this.mask==0 ? null : consumed;
        }

        int take() {
            int value=mask;
            Runnable notify=consumed;
            set(0,null);
            if(notify!=null) notify.run();
            return value;
        }
    }

    /** The navigation legends on a standard numeric keypad with Num Lock off. */
    static int keypadNavigation(int digit) {
        switch(digit) {
            case 0: return 0xff63; // Insert
            case 1: return 0xff57; // End
            case 2: return 0xff54; // Down
            case 3: return 0xff56; // Page Down
            case 4: return 0xff51; // Left
            case 5: return 0xff58; // Begin
            case 6: return 0xff53; // Right
            case 7: return 0xff50; // Home
            case 8: return 0xff52; // Up
            case 9: return 0xff55; // Page Up
            default: return 0;
        }
    }

    static int shifted(int sym) {
        if(sym<=255) return symbol(Character.toUpperCase(sym));
        if((sym&0xff000000)==0x01000000) return symbol(Character.toUpperCase(sym&0xffffff));
        return sym;
    }

    /** Android's two deletion APIs count either UTF-16 units or Unicode code points. */
    static int keepPrefix(String composing,int count,boolean byCodePoint) {
        int keep=composing.length();
        if(count<=0) return keep;
        if(byCodePoint) {
            int take=Math.min(count,composing.codePointCount(0,keep));
            return composing.offsetByCodePoints(keep,-take);
        }
        keep=Math.max(0,keep-count);
        if(keep>0 && Character.isHighSurrogate(composing.charAt(keep-1))
                && Character.isLowSurrogate(composing.charAt(keep))) keep--;
        return keep;
    }

    /** One UI replaces the standard touch actions with 211 to 214 while the
     * button of the pen is held. Map them back to down, up, move and cancel. */
    static int penAction(int action) {
        switch(action) {
            case 211: return 0; // ACTION_DOWN
            case 212: return 1; // ACTION_UP
            case 213: return 2; // ACTION_MOVE
            case 214: return 3; // ACTION_CANCEL
            default: return action;
        }
    }

    // A rapid touch in a distant part of the trackpad starts fresh motion.
    static boolean startsDrag(long lastTap,long time,int timeout,float dx,float dy,int slop) {
        return lastTap>0 && time>=lastTap && time-lastTap<timeout
                && dx*dx+dy*dy<=(float)slop*slop;
    }

    /** Anchor the acceleration curve to a 16 ms interval. Using distance per
     * MotionEvent alone makes the same swipe much slower at 120 or 240 Hz. */
    static float pointerGain(float dx,float dy,float density,long elapsedMs) {
        long dt=elapsedMs<=0 ? 16 : Math.max(4,Math.min(elapsedMs,64));
        double travel=Math.hypot(dx,dy)*16/(dt*density);
        return (float)(Math.min(3.0,1.05+travel/14)/density);
    }

    /** Pictures that really arrived in the busiest second of the last minute. */
    static final class FrameMeter {
        private static final long SECOND=1_000_000_000L;
        private final int[] counts=new int[60];
        private final long[] ends=new long[60];
        private long start;
        private int count,next;
        synchronized void mark(long now) {
            if(count==0 || now-start>=SECOND) {
                close();
                start=now;
            }
            count++;
        }
        private void close() {
            if(count==0) return;
            counts[next]=count;
            ends[next]=start+SECOND;
            next=(next+1)%counts.length;
            count=0;
        }
        synchronized int peak(long now) {
            if(count>0 && now-start>=SECOND) close();
            int best=0;
            for(int i=0;i<counts.length;i++) if(counts[i]>best && now-ends[i]<60*SECOND) best=counts[i];
            return best;
        }
    }

    /** Zoom at a moment of an animation from 0 to 1. Even steps look faster
     * when small, so advance by ratio and slow down at the end. */
    static float glide(float from,float to,float t) {
        if(t>=1f) return to;
        float eased=1-(1-t)*(1-t)*(1-t);
        return (float)(from*Math.pow(to/from,eased));
    }

    /** A finger moves a relative pointer. Only a hold or a second tap with
     * movement may press its primary button. Keep sub-slop samples so a hold
     * never jumps the pointer away from a narrow window border. */
    static final class PadMotion {
        private float startX,startY,lastX,lastY;
        private long sampleTime;
        private boolean moving,drag;
        float deltaX,deltaY;

        void down(float x,float y,long time,boolean secondTap) {
            startX=lastX=x;
            startY=lastY=y;
            moving=false;
            drag=secondTap;
            sampleTime=time;
        }
        boolean moving() { return moving; }
        boolean dragging() { return moving && drag; }
        boolean tap(float x,float y,int slop) {
            return !moving && Math.hypot(x-startX,y-startY)<=slop;
        }
        void hold(long time) {
            moving=drag=true;
            sampleTime=time;
        }
        boolean move(float x,float y,long time,float density,float zoom,int slop) {
            float dx=x-lastX,dy=y-lastY;
            lastX=x;
            lastY=y;
            if(!moving) {
                dx=x-startX;
                dy=y-startY;
                float travel=(float)Math.hypot(dx,dy);
                if(travel<=slop) return false;
                // Consume only the dead zone, not the first precise movement.
                float fraction=(travel-slop)/travel;
                dx*=fraction;
                dy*=fraction;
                moving=true;
            }
            float gain=pointerGain(dx,dy,density,time-sampleTime)/zoom;
            deltaX=dx*gain;
            deltaY=dy*gain;
            sampleTime=time;
            return dx!=0 || dy!=0;
        }
    }

    /** Ignore consecutive samples that hit the same guest pixel. A discrete
     * input event breaks the sequence, even if the pointer has not moved. */
    static final class PointerSamples {
        private int lastMask=-1,lastX,lastY;
        void reset() { lastMask=-1; }
        boolean changed(int mask,int x,int y) {
            if(lastMask==mask && lastX==x && lastY==y) return false;
            lastMask=mask;
            lastX=x;
            lastY=y;
            return true;
        }
    }

    /** Three fingers act on the desktop instead of the window under them. */
    static final class TripleSwipe {
        static final int NONE=0, LEFT=1, RIGHT=2, UP=3, DOWN=4;
        private float startX,startY;
        private boolean active,used;
        void begin(float x,float y) { startX=x; startY=y; active=true; used=false; }
        void end() { active=false; }
        boolean active() { return active; }
        /** One action per gesture. A diagonal without a clear axis does nothing. */
        int update(float x,float y,float threshold) {
            if(!active || used) return NONE;
            float dx=x-startX,dy=y-startY,ax=Math.abs(dx),ay=Math.abs(dy);
            if(Math.max(ax,ay)<threshold || Math.max(ax,ay)<1.5f*Math.min(ax,ay)) return NONE;
            used=true;
            return ax>ay ? (dx<0 ? LEFT : RIGHT) : (dy<0 ? UP : DOWN);
        }
        boolean tap(float x,float y,float slop) {
            return active && !used && Math.hypot(x-startX,y-startY)<=slop;
        }
    }

    /** Keeps a two-finger scroll rolling after the fingers leave. X only
     * accepts whole wheel steps, so carry the remainder between frames. */
    static final class Fling {
        private static final double DECAY_PER_SECOND=3.4;
        private double velocity,remainder;
        /** Velocity in pixels per second, step in pixels per wheel tick. */
        boolean start(float pixels,float step,float minimum) {
            remainder=0;
            velocity=Math.abs(pixels)<minimum || step<=0 ? 0 :
                Math.max(-70,Math.min(70,pixels/step));
            return active();
        }
        void stop() { velocity=remainder=0; }
        boolean active() { return velocity!=0; }
        int advance(long elapsedMs) {
            if(velocity==0) return 0;
            double dt=Math.max(1,Math.min(elapsedMs,50))/1000d;
            double left=Math.exp(-DECAY_PER_SECOND*dt);
            remainder+=velocity*(1-left)/DECAY_PER_SECOND;
            velocity*=left;
            int ticks=(int)remainder;
            remainder-=ticks;
            // Isolated late steps look like a glitch. End while still moving.
            if(Math.abs(velocity)<4) velocity=0;
            return ticks;
        }
    }

    static final class Pinch {
        private float span;
        void begin(float distance) { span=distance; }
        boolean moved(float distance,float slop) { return Math.abs(distance-span)>slop*1.6f; }

        float scale(float zoom,float distance) {
            float next=Math.min(3.5f,zoom*distance/Math.max(1,span));
            if(next<1.035f) next=1f;
            // Keep the original anchor until slow movement clears the snap
            // zone. Resetting it every event makes small steps disappear.
            if(zoom!=1f || next!=1f || distance<=span) span=distance;
            return next;
        }
    }

    /** Keep a zoomed trackpad cursor inside the viewport with a small margin. */
    static float followCursor(float position,float size,float margin) {
        float inset=Math.min(margin,size/2);
        return Math.max(inset,Math.min(position,size-inset))-position;
    }

    /** Convert the visible, possibly zoomed desktop into a valid guest pixel. */
    static int pixel(float location,float start,float length,int pixels) {
        return Math.max(0,Math.min(pixels-1,(int)((location-start)*pixels/length)));
    }

    /** Locks the scroll axis for a gesture, retaining fractional motion between samples.
     * Positive movement means that content follows the fingers right/down. */
    static final class Scroll {
        private float startX,startY;
        private int axis;
        private boolean tap;

        void begin(float x,float y,boolean allowTap) {
            startX=x;
            startY=y;
            axis=0;
            tap=allowTap;
        }

        boolean canTap(float x,float y,float slop) {
            return tap && Math.hypot(x-startX,y-startY)<=slop;
        }

        void cancelTap() { tap=false; }

        int steps(float x,float y,float step,float slop) {
            float dx=x-startX,dy=y-startY;
            if(!canTap(x,y,slop)) tap=false;
            if(axis==0) {
                if(Math.max(Math.abs(dx),Math.abs(dy))<step) return 0;
                axis=Math.abs(dx)>Math.abs(dy)?1:2;
            }
            int ticks=(int)((axis==1 ? dx : dy)/step);
            if(ticks==0) return 0;
            tap=false;
            if(axis==1) startX+=ticks*step;
            else startY+=ticks*step;
            return Math.max(-5,Math.min(5,ticks));
        }

        boolean horizontal() { return axis==1; }
        boolean moving() { return axis!=0; }
    }
}
