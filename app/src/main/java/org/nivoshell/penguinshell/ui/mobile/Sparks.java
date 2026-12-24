// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** A fixed pool of short-lived particles for hard impacts. Lengths are dp. No allocation per frame. */
final class Sparks {
    static final int CAP = 48;
    private static final float LIFE = .46f;
    private final float[] x = new float[CAP], y = new float[CAP];
    private final float[] vx = new float[CAP], vy = new float[CAP], age = new float[CAP];
    private int count, seed = 0x2f6e2b1;

    private float random() {
        seed ^= seed << 13;
        seed ^= seed >>> 17;
        seed ^= seed << 5;
        return (seed >>> 8) * (1f / (1 << 24));
    }

    /** Faster impacts throw more particles, further away. */
    void burst(float px, float py, float speed) {
        int amount = Math.min(14, 3 + (int) (speed / 190));
        float reach = Math.min(420, 90 + speed * .17f);
        for (int i = 0; i < amount; i++) {
            // Replace the oldest slot once the pool is full.
            int k = count < CAP ? count++ : oldest();
            double angle = 2 * Math.PI * random();
            float power = reach * (.35f + .65f * random());
            x[k] = px;
            y[k] = py;
            vx[k] = power * (float) Math.cos(angle);
            vy[k] = power * (float) Math.sin(angle);
            age[k] = .16f * random();
        }
    }

    private int oldest() {
        int k = 0;
        for (int i = 1; i < count; i++) if (age[i] > age[k]) k = i;
        return k;
    }

    void advance(float dt) {
        float keep = (float) Math.exp(-4.2f * dt);
        for (int i = 0; i < count; ) {
            age[i] += dt;
            if (age[i] >= LIFE) {
                int last = --count;
                x[i] = x[last]; y[i] = y[last];
                vx[i] = vx[last]; vy[i] = vy[last];
                age[i] = age[last];
                continue;
            }
            vx[i] *= keep;
            vy[i] *= keep;
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            i++;
        }
    }

    void clear() { count = 0; }
    int count() { return count; }
    float x(int i) { return x[i]; }
    float y(int i) { return y[i]; }
    /** 1 when it appears, 0 when it goes out. */
    float heat(int i) { return 1 - age[i] / LIFE; }
}
