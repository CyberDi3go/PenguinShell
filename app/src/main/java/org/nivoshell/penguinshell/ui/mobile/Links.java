// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/**
 * The looks of a connection between two icons. One draw call for the plain line and at
 * most a dozen for the others. Nothing is allocated while drawing.
 */
public final class Links {
    public static final int LINE = 0, ELASTIC = 1, ENERGY = 2, DOTS = 3, STARS = 4;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp;
    private int style = LINE, tint = 0xffffffff, pale = 0xffffffff;

    public Links(float density) {
        dp = density;
        ink.setStrokeCap(Paint.Cap.ROUND);
    }

    public static int of(String token) {
        switch (token) {
            case "elastic": return ELASTIC;
            case "energy": return ENERGY;
            case "dots": return DOTS;
            case "stars": return STARS;
            default: return LINE;
        }
    }

    public void setStyle(int style) { this.style = style; }

    public void tint(int color) {
        tint = color | 0xff000000;
        pale = mix(tint, 0xffffffff, .62f);
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int l = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xff000000 | r << 16 | g << 8 | l;
    }

    private void color(int color, float alpha) {
        ink.setColor(color);
        ink.setAlpha(Math.round(255 * Math.max(0, Math.min(1, alpha))));
    }

    /**
     * Everything in pixels. [near] fades a connection that is about to break, [flash] is the last
     * blow on either end and [seed] keeps neighbours out of step. A still scene passes a fixed time.
     */
    public void draw(Canvas canvas, float x0, float y0, float x1, float y1, float near, float flash, double time, int seed) {
        float dx = x1 - x0, dy = y1 - y0, length = (float) Math.sqrt(dx*dx + dy*dy);
        if (near <= .02f || length < 2 * dp) return;
        float phase = seed * .37f % 1;
        switch (style) {
            case ELASTIC: elastic(canvas, x0, y0, x1, y1, length, near, flash, time, phase); break;
            case ENERGY: energy(canvas, x0, y0, dx, dy, near, flash, time, phase, seed); break;
            case DOTS: dots(canvas, x0, y0, dx, dy, length, near, flash, time, phase); break;
            case STARS: stars(canvas, x0, y0, dx, dy, near, flash, time, phase); break;
            default:
                ink.setStyle(Paint.Style.STROKE);
                ink.setStrokeWidth((1.1f + 1.2f * flash) * dp);
                color(tint, near * (.34f + .5f * flash));
                canvas.drawLine(x0, y0, x1, y1, ink);
        }
    }

    /** A rubber thread. It hangs while the icons are close, tightens as they part and rings after a blow. */
    private void elastic(Canvas canvas, float x0, float y0, float x1, float y1, float length,
                         float near, float flash, double time, float phase) {
        float slack = near * Math.min(34 * dp, length * .5f);
        float ring = (float) Math.sin(time * 34 + phase * 6.28) * flash * 16 * dp;
        float breathe = (float) Math.sin(time * 1.3 + phase * 6.28) * 2.4f * dp;
        float nx = -(y1 - y0) / length, ny = (x1 - x0) / length;
        float cx = (x0 + x1) * .5f + nx * (ring + breathe), cy = (y0 + y1) * .5f + ny * (ring + breathe) + slack;
        path.rewind();
        path.moveTo(x0, y0);
        path.quadTo(cx, cy, x1, y1);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth((1.2f + 1.7f * near) * dp);
        color(tint, .30f + .42f * near);
        canvas.drawPath(path, ink);
        ink.setStyle(Paint.Style.FILL);
        canvas.drawCircle(x0, y0, 2.3f * dp, ink);
        canvas.drawCircle(x1, y1, 2.3f * dp, ink);
    }

    /** A beam with a soft halo and a pulse that runs along it. */
    private void energy(Canvas canvas, float x0, float y0, float dx, float dy, float near, float flash,
                        double time, float phase, int seed) {
        float x1 = x0 + dx, y1 = y0 + dy;
        float beat = .82f + .18f * (float) Math.sin(time * 2.1 + phase * 6.28) + flash;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(8 * dp);
        color(tint, .09f * near * beat);
        canvas.drawLine(x0, y0, x1, y1, ink);
        ink.setStrokeWidth(3.6f * dp);
        color(tint, .20f * near * beat);
        canvas.drawLine(x0, y0, x1, y1, ink);
        ink.setStrokeWidth(1.1f * dp);
        color(pale, .72f * near * beat);
        canvas.drawLine(x0, y0, x1, y1, ink);
        float t = (float) ((time * (.36 + .05 * (seed % 4)) + phase) % 1);
        if ((seed & 1) != 0) t = 1 - t;
        float side = (seed & 1) != 0 ? 1 : -1, ends = Math.min(1, 7 * t * (1 - t));
        for (int i = 0; i < 4; i++) {
            float at = t + side * i * .045f;
            if (at < 0 || at > 1) continue;
            ink.setStrokeWidth((4.2f - .85f * i) * dp);
            color(i == 0 ? 0xffffffff : pale, near * ends * (.95f - .24f * i));
            canvas.drawPoint(x0 + dx * at, y0 + dy * at, ink);
        }
    }

    /** Beads that walk from one icon to the other and grow in the middle. */
    private void dots(Canvas canvas, float x0, float y0, float dx, float dy, float length,
                      float near, float flash, double time, float phase) {
        int count = Math.max(3, Math.min(9, Math.round(length / (11 * dp))));
        float walk = (float) ((time * .5 + phase) % 1);
        ink.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < count; i++) {
            float t = (i + walk) / count, middle = Math.min(1, 5 * t * (1 - t));
            ink.setStrokeWidth((2.1f + 1.9f * middle + 2.4f * flash) * dp);
            color(tint, near * middle * (.72f + .28f * flash));
            canvas.drawPoint(x0 + dx * t, y0 + dy * t, ink);
        }
    }

    /** The map of a constellation: a faint line and small stars that twinkle at their own pace. */
    private void stars(Canvas canvas, float x0, float y0, float dx, float dy, float near, float flash,
                       double time, float phase) {
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(.8f * dp);
        color(pale, near * (.26f + .5f * flash));
        canvas.drawLine(x0, y0, x0 + dx, y0 + dy, ink);
        for (int i = 0; i < 3; i++) {
            float t = .18f + .32f * i + .10f * (float) Math.sin(phase * 40 + i * 2.1);
            float light = .45f + .55f * (float) Math.pow(.5 + .5 * Math.sin(time * (1.1 + .4 * i) + phase * 19 + i * 2.4), 2);
            float x = x0 + dx * t, y = y0 + dy * t, r = (i == 1 ? 5.4f : 3.4f) * dp * (.6f + .4f * light + .7f * flash);
            ink.setStyle(Paint.Style.FILL);
            color(pale, near * light);
            // Four points with thin waists.
            float w = r * .17f;
            path.rewind();
            path.moveTo(x, y - r);
            path.quadTo(x + w, y - w, x + r, y);
            path.quadTo(x + w, y + w, x, y + r);
            path.quadTo(x - w, y + w, x - r, y);
            path.quadTo(x - w, y - w, x, y - r);
            canvas.drawPath(path, ink);
        }
    }
}
