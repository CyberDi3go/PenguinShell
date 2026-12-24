// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

/** Compute the guest geometry from the measured view, after the IME and controls. */
final class DisplaySize {
    /** Main-thread state. Keep drawing at the last settled scale while Android
     * replays the old IME and system-bar insets on return from another app.
     * The pause affects geometry only, never the first frame or user input. */
    static final class Viewport {
        private int width, height;
        private boolean returning, searchInsets;
        private long readyAt;
        void pause() { returning=true; }
        void pauseForSearch() { returning=true; searchInsets=true; }
        void resume(long now) {
            if (returning) readyAt=now+260;
        }
        long delay(long now) {
            return returning ? Math.max(100,readyAt-now) : 100;
        }
        boolean hold(int w,int h) {
            // The search keyboard alone can turn a portrait viewport into
            // a landscape strip. A rotation changes the width as well.
            return returning && width>0 && height>0 &&
                    ((searchInsets && w<=width && h<=height) || w==width || (w>h)==(width>height));
        }
        // The soft keyboard can uncover a succession of shorter viewports.
        // While it is sliding over the old image, let it cover the bottom of
        // that image naturally instead of repeatedly shrinking the entire UI.
        boolean slidingOver(int w,int h) {
            return w==width && h<height;
        }
        int width() { return width; }
        int height() { return height; }
        void settle(int w,int h) {
            width=w;
            height=h;
            returning=searchInsets=false;
        }
    }

    static int[] fit(int x, int y, float density) { return fit(x,y,density,0); }

    static int[] fit(int x, int y, float density, int mode) {
        // Cover very tall split windows and the shallow landscape region over
        // the keyboard. In degenerate windows prioritise keeping all controls.
        double ratio = Math.min(12, Math.max(.25, x/(double)Math.max(y,1)));
        double units = mode < 0 ? 1.36 : mode > 0 ? 2.05 : 1.65;
        double minWidth = mode < 0 ? 544 : mode > 0 ? 760 : 640;
        double minHeight = Math.min(352, Math.max(216, 1100/ratio));
        double height = Math.max(Math.max(minHeight,minWidth/ratio), y/Math.max(1.0,density/units));
        // An external monitor or a large tablet has pixels to spare. With the
        // most space selected, let it show a real 1920x1080 desktop.
        boolean monitor = mode > 0 && density <= 1.5f;
        int limit = monitor ? 1920 : 1800;
        double budget = mode < 0 ? 980000 : monitor ? 1920*1088 : mode > 0 ? 1580000 : 1330000;
        height = Math.min(height, Math.min(limit, Math.min(limit/ratio, Math.sqrt(budget/ratio))));
        // Round the short dimension first. Rounding both independently can
        // leave dozens of physical pixels uncovered on a wide screen. Look
        // one or two blocks either side for a closer ratio at similar density.
        double aspect = Math.max(ratio,1/ratio);
        int base = block(height*Math.min(1,ratio));
        int shortSide=0, longSide=0;
        double best=Double.POSITIVE_INFINITY;
        for(int s=Math.max(8,base-16);s<=base+16;s+=8) {
            int l=block(s*aspect);
            if(l>limit || s*l>budget) continue;
            double cost=Math.abs(l-s*aspect)+Math.abs(s-base)/16d;
            // Avoid dropping a useful minimum (e.g. 640 logical pixels) to
            // gain a fractional pixel, unless the budget forces a smaller view.
            if((ratio>=1 ? l : s)<minWidth || (ratio>=1 ? s : l)<minHeight) cost+=8;
            if(cost<best) {
                best=cost;
                shortSide=s;
                longSide=l;
            }
        }
        return ratio>=1 ? new int[]{longSide,shortSide} : new int[]{shortSide,longSide};
    }

    private static int block(double v) { return Math.max(8,8*(int)Math.round(v/8)); }

    /** A camera in the middle must not push the whole desktop down. Only
     * protect the end controls of the guest's 48-pixel top panel. Coordinates
     * are local to the AndroidView and measured from the relevant side. */
    static int panelInset(int width,int height,int rows,int near,int far,int top,int bottom) {
        if(width<=0 || height<=0 || rows<=0 || far<=0 || near>=far || bottom<=0 ||
                top>=Math.ceil(48d*height/rows) || far>width*.30) return 0;
        return (int)Math.ceil(far*100d/width);
    }

    /** One uniform transform for drawing, zoom and pointer coordinates.
     * Keep pan as a fraction of the full image so an intermediate layout
     * cannot lose the user's position when the other axis temporarily fits. */
    static final class Projection {
        private float fractionX,fractionY;
        float scale,left,top,width,height;
        private float offsetX,offsetY;
        boolean fills;

        void reset() { fractionX=fractionY=0; }
        void move(float dx,float dy,float factor) {
            if(width<=0 || height<=0 || factor<=0) return;
            fractionX=(offsetX+dx)/(width*factor);
            fractionY=(offsetY+dy)/(height*factor);
        }
        void place(int vw,int vh,int w,int h,float zoom) {
            float fit=Math.min(vw/(float)w,vh/(float)h);
            // Only extend the last texel for the rounding error introduced
            // above, never stretch a stale frame across a rotated viewport.
            fills=vw-w*fit<=4.01f*fit && vh-h*fit<=4.01f*fit;
            scale=zoom*fit;
            width=w*scale;
            height=h*scale;
            offsetX=bound(fractionX*width,Math.max(0,(width-vw)/2));
            offsetY=bound(fractionY*height,Math.max(0,(height-vh)/2));
            left=offsetX+(vw-width)/2;
            top=offsetY+(vh-height)/2;
        }
        private static float bound(float v,float max) {
            return Math.max(-max,Math.min(v,max));
        }
    }
}
