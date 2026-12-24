// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * The background lights up around the finger and goes out little by little. One soft spot without
 * an edge, lines or rings. It follows the finger and stays behind for a moment when it leaves.
 * Positions are dp. Nothing is allocated while drawing.
 */
final class TouchLight {
    /** A touch can begin while the light of the previous ones is still going out. */
    static final int CAP = 3;
    private static final float RADIUS = 236, RISE = 7.5f, FALL = 3.6f, FOLLOW = 22, GONE = .004f;
    private static final int STEPS = 12;
    private final float[] x = new float[CAP], y = new float[CAP], level = new float[CAP], goal = new float[CAP];
    private final float[] left = new float[CAP];
    // Ready once it has a color. The motion of the light needs nothing from Android.
    private Paint paint;
    private final float dp;
    private int held = -1, accent;
    private float towardsX, towardsY;

    TouchLight(float density) { dp = density; }

    void tint(int color) {
        if (accent == color && paint != null) return;
        accent = color;
        int[] colors = new int[STEPS + 1];
        float[] stops = new float[STEPS + 1];
        for (int i = 0; i <= STEPS; i++) {
            float r = i / (float) STEPS;
            stops[i] = r;
            colors[i] = Math.round(255 * falloff(r)) << 24 | pale(color, .5f * (1 - r));
        }
        if (paint == null) paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        paint.setShader(new RadialGradient(0, 0, 1, colors, stops, Shader.TileMode.CLAMP));
    }

    /** Bright in the middle and flat where it ends, so that the eye finds no border. */
    static float falloff(float r) {
        float in = Math.max(0, 1 - r * r);
        return in * in * in * (float) Math.exp(-.7f * r * r);
    }

    private static int pale(int color, float white) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int c = color >> shift & 255;
            out |= Math.round(c + (255 - c) * white) << shift;
        }
        return out;
    }

    private int slot() {
        int k = -1;
        for (int i = 0; i < CAP; i++) if (i != held && (k < 0 || level[i] < level[k])) k = i;
        return k;
    }

    private int light(float px, float py, float strength, float seconds) {
        int k = slot();
        x[k] = px;
        y[k] = py;
        level[k] = 0;
        goal[k] = strength;
        left[k] = seconds;
        return k;
    }

    /** A short touch. */
    void tap(float px, float py) { light(px, py, .7f, .2f); }

    /** The finger stays. */
    void hold(float px, float py) {
        letGo();
        held = light(px, py, 1, Float.MAX_VALUE);
        towardsX = px;
        towardsY = py;
    }

    void follow(float px, float py) {
        towardsX = px;
        towardsY = py;
    }

    void letGo() {
        if (held >= 0) left[held] = 0;
        held = -1;
    }

    void clear() {
        held = -1;
        for (int i = 0; i < CAP; i++) level[i] = left[i] = goal[i] = 0;
    }

    void advance(float dt) {
        if (held >= 0) {
            float near = 1 - (float) Math.exp(-FOLLOW * dt);
            x[held] += (towardsX - x[held]) * near;
            y[held] += (towardsY - y[held]) * near;
        }
        for (int i = 0; i < CAP; i++) {
            if (left[i] > 0) {
                level[i] += (goal[i] - level[i]) * (1 - (float) Math.exp(-RISE * dt));
                left[i] -= dt;
            } else if (level[i] > 0) {
                level[i] *= (float) Math.exp(-FALL * dt);
                if (level[i] < GONE) level[i] = 0;
            }
        }
    }

    boolean isLit() {
        for (int i = 0; i < CAP; i++) if (left[i] > 0 || level[i] > 0) return true;
        return false;
    }

    float level(int i) { return level[i]; }
    float x(int i) { return x[i]; }

    /** [strength] is 1 behind the icons and less for the part that falls on them. */
    void draw(Canvas canvas, float strength) {
        if (paint == null) return;
        for (int i = 0; i < CAP; i++) {
            int alpha = Math.round(255 * strength * level[i]);
            if (alpha <= 0) continue;
            canvas.save();
            canvas.translate(x[i] * dp, y[i] * dp);
            float radius = RADIUS * dp * (.72f + .28f * level[i]);
            canvas.scale(radius, radius);
            paint.setAlpha(alpha);
            canvas.drawCircle(0, 0, 1, paint);
            canvas.restore();
        }
    }
}
