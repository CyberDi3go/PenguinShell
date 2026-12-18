// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/**
 * Short, time-based velocity history in dp. Android's estimator is good on
 * ordinary strokes but can report zero on a two-event flick, or carry the
 * earlier direction through a reversal. Keep the final segment as evidence.
 * This instance belongs to the view and never allocates during a gesture.
 */
final class ThrowVelocity {
    private static final int CAP = 24;
    private static final int WINDOW = 76;
    private final long[] times = new long[CAP];
    private final float[] xs = new float[CAP], ys = new float[CAP];
    private int count, head;
    float vx, vy;

    void start(long t, float x, float y) {
        count = head = 0;
        vx = vy = 0;
        add(t,x,y);
    }

    void add(long t, float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) return;
        if (count != 0) {
            if (t < times[head]) return;
            if (t != times[head]) head = (head + 1) % CAP;
            else count--;
        }
        times[head] = t;
        xs[head] = x;
        ys[head] = y;
        count = Math.min(count + 1, CAP);
    }

    void finish(float androidX, float androidY) {
        vx = vy = 0;
        if (count < 2) return;
        long now = times[head];
        float x = xs[head], y = ys[head];
        float sum = 1, st = 0, stt = 0, sx = 0, sy = 0, stx = 0, sty = 0;
        float lastDx = 0, lastDy = 0;
        long span = 0, idle = 0;
        boolean moved = false;
        int n = 1;
        for (int j = 1; j < count; ++j) {
            int k = (head + CAP - j) % CAP;
            long dt = now - times[k];
            if (dt > WINDOW && (j != 1 || dt > 120)) break;
            float dx = x - xs[k], dy = y - ys[k];
            float distance2 = dx*dx + dy*dy;
            // Do not average across a deliberate last-moment change of direction.
            if (lastDx*lastDx + lastDy*lastDy >= 16 &&
                    (dx - lastDx)*lastDx + (dy - lastDy)*lastDy < -5f) break;
            if (!moved && distance2 > 1.44f) {
                idle = span;
                moved = true;
            }
            lastDx = dx;
            lastDy = dy;
            span = dt;
            // Weighted least squares over irregularly spaced events.
            float w = 1 / (1 + dt*dt / 900f);
            sum += w;
            st += w*dt;
            stt += w*dt*dt;
            sx += w*dx;
            sy += w*dy;
            stx += w*dt*dx;
            sty += w*dt*dy;
            n++;
        }
        float det = sum*stt - st*st;
        if (!moved || idle >= 56 || span < 4 || det <= 0) return;
        float xRate = (sum*stx - st*sx)*1000/det;
        float yRate = (sum*sty - st*sy)*1000/det;
        float speed2 = xRate*xRate + yRate*yRate;
        if (!Float.isFinite(speed2) || speed2 < 45*45) return;
        float system2 = androidX*androidX + androidY*androidY;
        float agreement = androidX*xRate + androidY*yRate;
        if (n >= 3 && system2 > .24f*speed2 && system2 < 3.25f*speed2
                && agreement > 0 && agreement*agreement > .64f*speed2*system2) {
            xRate += .36f*(androidX-xRate);
            yRate += .36f*(androidY-yRate);
        }
        float speed = (float) Math.hypot(xRate, yRate);
        float brake = 1 - MobilePacing.ease((idle - 14) / 42f);
        float gain = Math.min(1,2600f/speed) * brake * MobilePacing.ease((speed-45)/65);
        vx = xRate*gain;
        vy = yRate*gain;
    }
}
