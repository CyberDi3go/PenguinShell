// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * Local highlights for a single deliberate gesture. A short history of real
 * centres follows rebounds, with no extrapolation through the walls. No
 * full-screen layer, image filters, per-frame allocations or private timer.
 */
final class MotionLight {
    private static final int CAP = 16;
    static final int LIFETIME_MS = 86;
    private static final int RELEASE_MS = 560;
    private final long[] times = new long[CAP];
    private final float[] xs = new float[CAP], ys = new float[CAP];
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gloss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int accent, head, count;
    private long releaseAt = -1;
    private Flow.Item target;
    private final float dp;

    MotionLight(float density) {
        dp = density;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        gloss.setShader(new RadialGradient(0,0,1, new int[]{0x4effffff, 0x24ffffff, 0x00ffffff},
                new float[]{0f, .45f, 1f}, Shader.TileMode.CLAMP));
    }

    /** A soft reflection on top of the artwork. The caller keeps it inside the disc. */
    void sheen(Canvas canvas, float x, float y, float radiusPx) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(radiusPx, radiusPx);
        canvas.drawCircle(0,0,1,gloss);
        canvas.restore();
    }

    void tint(int color) {
        if (accent == color && halo.getShader() != null) return;
        accent = color;
        stroke.setColor(color);
        int rgb = color & 0x00ffffff;
        halo.setShader(new RadialGradient(0,0,1,
                new int[]{0x94000000 | rgb, 0x57000000 | rgb, 0x17000000 | rgb, rgb},
                new float[]{0f, .46f, .72f, 1f}, Shader.TileMode.CLAMP));
    }

    void clear() {
        target = null;
        head = count = 0;
        releaseAt = -1;
    }

    void start(Flow.Item item, long now) {
        clear();
        target = item;
        sample(now);
    }

    void release(long now) {
        if (target != null) releaseAt = now;
    }

    private void sample(long now) {
        if (count != 0 && times[head] == now) {
            xs[head] = target.x;
            ys[head] = target.y;
            return;
        }
        head = (head + 1) % CAP;
        xs[head] = target.x;
        ys[head] = target.y;
        times[head] = now;
        count = Math.min(CAP, count + 1);
    }

    void draw(Canvas canvas, long now) {
        if (target == null) return;
        if (releaseAt >= 0 && now - releaseAt >= RELEASE_MS) { clear(); return; }
        sample(now);
        float envelope = releaseAt < 0 ? 1f :
                1 - MobilePacing.ease((now - releaseAt - 180) / (RELEASE_MS - 180f));
        float r = target.size * .5f;
        int k = head;
        for (int i = 1; i < count; ++i) {
            int older = (k + CAP - 1) % CAP;
            long age = now - times[older];
            long dt = times[k] - times[older];
            if (age >= LIFETIME_MS || dt > 48 || dt <= 0) break;
            float dx = xs[k] - xs[older], dy = ys[k] - ys[older];
            float speed2 = (dx*dx + dy*dy) / (dt*dt);
            if (speed2 > .0625f) {
                float life = 1 - age / (float)LIFETIME_MS;
                float power = envelope * life * MobilePacing.ease((speed2 - .0625f) * 1.25f);
                if (power > .04f) {
                    stroke.setStrokeWidth(Math.max(dp, r * dp * (.10f + .62f*life)));
                    stroke.setAlpha((int)(76*power));
                    canvas.drawLine(xs[older]*dp,ys[older]*dp,xs[k]*dp,ys[k]*dp,stroke);
                }
            }
            k = older;
        }
    }

    /** The shader is a unit radial gradient, resized in the icon's local space. */
    void glow(Canvas canvas, float radiusPx, float strength) {
        if (strength < .02f) return;
        canvas.save();
        canvas.scale(radiusPx, radiusPx);
        halo.setAlpha((int)(255 * Math.min(strength,1)));
        canvas.drawCircle(0,0,1,halo);
        canvas.restore();
    }

    /** At this point the local X axis is aligned with the actual contact normal. */
    void contact(Canvas canvas, float r, float amplitude) {
        float width = Math.min(2.1f*dp, r*.12f);
        float a = 15 + 22*amplitude;
        float reach = r + width*.45f;
        stroke.setAlpha((int)(200 * amplitude));
        stroke.setStrokeWidth(width);
        canvas.drawArc(-reach,-reach,reach,reach,-a,2*a,false,stroke);
    }
}
