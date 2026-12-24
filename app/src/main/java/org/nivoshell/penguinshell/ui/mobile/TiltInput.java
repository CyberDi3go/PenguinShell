// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

/** One accelerometer, with screen axes pointing right and down. No polling or integration drift. */
final class TiltInput {
    private static final float G = 9.81f;
    private static final long GAP_NS = 300_000_000L;
    private static final long REFRACTORY_NS = 60_000_000L;
    private static final long TURN_NS = 90_000_000L;
    private static final long STROKE_NS = 290_000_000L;
    private static final long REVERSAL_NS = 465_000_000L;
    private static final float GRAVITY_BAND = .95f;

    float tx, ty;                    // Gravity projected onto the display, in g.
    float kickX, kickY, kickNormal;   // One-shot planar or radial velocity change in dp/s.
    float pushX, pushY;              // What the icons leave behind while the phone moves, in dp/s for this sample.
    boolean active;                  // Wake a sleeping scene or temporarily raise its frame rate.
    boolean rebased;                 // Adopt this orientation without transferring momentum.

    private long previous = -1, lastHit = -REFRACTORY_NS, pending = -1;
    private long turn = -TURN_NS, lastWake;
    private int orientation = -1;
    private float gx, gy, gz, wakeX, wakeY;
    // Keep a separate origin for the short excursion of a shake. Filtering
    // gravity into that origin while the force rises weakens a slower stroke.
    private float baseX, baseY, baseZ, priorDistance2;
    private long anchorTime;
    private float priorX, priorY, priorZ, hitX, hitY, hitZ;
    private long knockAt = -1;
    private float knockX, knockY, knockZ;
    private boolean flat, hit, coherent;
    // The motor of the phone also reaches the accelerometer.
    private long echoUntil = Long.MIN_VALUE;
    private static final float ECHO_STROKE2 = 9 * 9;
    // Below half a m/s² there is only noise and a steady hand.
    private static final float STILL = .5f, INERTIA = 62;

    // The top setting retains the previous response. At the default, walking
    // and picking up the phone should not trigger the shake or knock paths.
    // Configure once, rather than recalculating the curve per sensor sample.
    private int sensitivity = -1;
    private float strokeFloor2, knockFloor2, knockWeight, restraint, gain;

    TiltInput() { setSensitivity(100); }

    void setSensitivity(int percent) {
        int value = Math.max(0, Math.min(percent, 150));
        if (value == sensitivity) return;
        sensitivity = value;
        restraint = (150 - value) / 50f;
        strokeFloor2 = sq(4.5f + 2.5f * restraint);
        knockFloor2 = sq(2.9f + 1.35f * restraint);
        knockWeight = Math.min(1f, restraint);
        gain = (1f - .20f * restraint) * Math.min(1f, value / 50f);
        knockAt = -1;
        kickX = kickY = kickNormal = 0;
    }

    void reset() {
        previous = pending = knockAt = -1;
        orientation = -1;
        lastHit = -REFRACTORY_NS;
        turn = -TURN_NS;
        tx = ty = kickX = kickY = kickNormal = pushX = pushY = 0;
        active = rebased = false;
        echoUntil = Long.MIN_VALUE;
    }

    /** Our own vibration must not count as a knock until this time, or each pulse would cause the next one. */
    void expectEcho(long untilNs) { echoUntil = Math.max(echoUntil, untilNs); }

    /** Android TYPE_ACCELEROMETER in m/s², including gravity. Rotation is Surface.ROTATION_*. */
    void sample(long timestampNs, int rotation, float x, float y, float z) {
        kickX = kickY = kickNormal = pushX = pushY = 0;
        active = rebased = false;
        if (timestampNs <= previous || !(Math.abs(x) <= 256 && Math.abs(y) <= 256 && Math.abs(z) <= 256)) return;

        // Native sensor axes stay fixed to the device. Apply display rotation,
        // oppose phone acceleration and account for screen Y pointing down.
        float u = x;
        switch (rotation) {
            case 0: x = -u; break;
            case 1: x = y; y = u; break;
            case 2: y = -y; break;
            case 3: x = -y; y = -u; break;
            default: return;
        }

        float magnitude = (float) Math.sqrt(x*x + y*y + z*z);
        if (magnitude < 1f) return; // Sensor disabled, dropped readings or free fall.
        float dt = (timestampNs - previous) * 1e-9f;
        boolean fresh = orientation != rotation || timestampNs - previous > GAP_NS;
        previous = timestampNs;
        float error = Math.abs(magnitude - G);
        if (fresh && error > GRAVITY_BAND) {
            // Wait for a credible baseline, even if the next sample arrives soon.
            orientation = -1;
            return;
        }

        float dx = x - priorX, dy = y - priorY, dz = z - priorZ;
        float change2 = sq(dx) + sq(dy) + sq(dz);
        priorX = x; priorY = y; priorZ = z;
        if (!fresh && timestampNs >= echoUntil) carry(dt, x - gx * G, y - gy * G);
        if (fresh) {
            orientation = rotation;
            lastHit = -REFRACTORY_NS;
            turn = -TURN_NS;
            coherent = false;
            anchor(timestampNs, x, y, z);
        } else if (stroke(timestampNs, dt, x, y, z, dx, dy, dz, change2, magnitude, error)) {
            return;
        }

        float inverse = 1 / magnitude;
        x *= inverse; y *= inverse; z *= inverse;
        if (fresh) {
            gx = x; gy = y; gz = z;
            active = rebased = true;
        } else {
            // A turn opens the filter immediately. A small change must agree
            // across consecutive readings, so random jitter stays inexpensive.
            float distance2 = sq(x - gx) + sq(y - gy) + sq(z - gz);
            if (distance2 > sq(.065f)) turn = timestampNs;
            boolean agrees = change2 < sq(.039f) + .24f * G*G * distance2;
            boolean tracking = timestampNs - turn < TURN_NS || (agrees && coherent && distance2 > sq(.0005f));
            coherent = agrees;
            float exponent = tracking ? 22 * dt : Math.min(.15f, 3.8f * dt);
            float mix = 1 - (float) Math.exp(-exponent);
            gx += (x - gx) * mix;
            gy += (y - gy) * mix;
            gz += (z - gz) * mix;
        }
        project(timestampNs);
    }

    /** Everything that is not gravity moves the phone under the icons. No threshold to reach, just more or less. */
    private void carry(float dt, float ax, float ay) {
        float a = (float) Math.sqrt(ax*ax + ay*ay);
        if (a <= STILL || gain == 0) return;
        float share = gain * INERTIA * dt * Math.min(a - STILL, 11) / a;
        pushX = ax * share;
        pushY = ay * share;
    }

    private void anchor(long now, float x, float y, float z) {
        baseX = x; baseY = y; baseZ = z;
        anchorTime = now;
        knockAt = -1;
        priorDistance2 = 0;
        hit = false;
    }

    /** Return true when this sample must be excluded from the tilt estimate. */
    private boolean stroke(long now, float dt, float x, float y, float z,
                           float dx, float dy, float dz, float change2, float magnitude, float error) {
        float ax = x - baseX, ay = y - baseY, az = z - baseZ;
        float distance2 = sq(ax) + sq(ay) + sq(az);
        // A large reorientation at 1g is a change of reference, including
        // a complete flip between readings. Measure the next knock from it.
        if (error < .20f && change2 > sq(.8f * G) && !hit) {
            anchor(now, x, y, z);
            return false;
        }
        boolean echo = now < echoUntil;
        if (echo) knockAt = -1;
        // An isolated knock may be briefer and weaker than a full shake.
        // Confirm it with a return to the same pose on the next sample.
        // Walking, slowly tilting and holding a new angle do not qualify.
        if (knockAt >= 0) {
            boolean returned = now - knockAt <= 75_000_000L && distance2 < sq(.75f);
            knockAt = -1;
            if (returned) {
                float weighted = weighted2(knockX, knockY, knockZ);
                // Reject weak face-on bumps too. Still consume the spike and
                // its return so they cannot pollute the gravity estimate.
                float raw = sq(knockX) + sq(knockY) + sq(knockZ);
                if (raw + (weighted - raw) * knockWeight >= knockFloor2) {
                    float strength = (float) Math.sqrt(weighted);
                    emit(now, knockX, knockY, knockZ, 125f * (strength - 1.6f - 1.35f * restraint));
                }
                anchor(now, x, y, z);
                return true;
            }
        }
        if (!echo && !hit && now - lastHit >= REFRACTORY_NS && priorDistance2 < sq(.45f)
                && error > .25f && distance2 >= sq(2.9f) && change2 >= sq(78f * dt)
                && weighted2(ax, ay, az) < strokeFloor2) {
            // The first sample of a real stroke can also look like a tap.
            // If the phone keeps accelerating, do not lose its rising edge.
            if (sensitivity < 150) priorDistance2 = distance2;
            knockAt = now;
            knockX = ax; knockY = ay; knockZ = az;
            return true;
        }

        boolean series = lastHit >= 0 && now - lastHit < REVERSAL_NS;
        boolean moving = change2 > sq(3f * dt) && distance2 > sq(.23f);
        if (!series && (now - anchorTime >= STROKE_NS || (!moving && priorDistance2 <= sq(3f)))) {
            if (error > GRAVITY_BAND) return hit || error >= 4.55f;
            anchor(now, x, y, z);
            return false;
        }

        // A wrist turn traces an arc and can add centripetal acceleration.
        // Compare the last increment with the full excursion. A straight
        // stroke keeps them nearly collinear, accounting for sensor noise.
        float dot = ax*dx + ay*dy + az*dz;
        boolean straight = sq(dot) >= distance2 * (.982f * change2 - sq(.15f));
        float axial = ax*baseX + ay*baseY + az*baseZ;
        float direction = ax*hitX + ay*hitY + az*hitZ;
        boolean sameAxis = series && sq(direction) > .975f * distance2 *
                (sq(hitX) + sq(hitY) + sq(hitZ));
        boolean reversal = sameAxis && direction < 0 && straight && change2 > sq(8f * dt);
        boolean abrupt = change2 > sq(96f * dt + 4.4f) || error > 4.55f;
        boolean outward = axial > 0 && (change2 > sq(82 * dt) ||
                (priorDistance2 > sq(1f) && magnitude > G + 1.6f && dot > 0));
        boolean impulse = (reversal && error > .13f) ||
                (error > GRAVITY_BAND && (abrupt || straight && (Math.abs(axial) < .30f * G || sameAxis || outward)));

        // A reversal can skip the neutral reading at the battery-saver rate.
        // A sustained force, on the other hand, is just one throw.
        // At long intervals a wrist turn can complete a substantial arc in
        // just one sample. Confirm a moderate first excursion on the next.
        boolean confirmed = series || priorDistance2 > 0 || change2 > sq(106f * dt);
        if (impulse && confirmed && (!echo || distance2 > ECHO_STROKE2) && now - lastHit >= REFRACTORY_NS &&
                (hit ? direction < 0 : distance2 > priorDistance2)) {
            impact(now, ax, ay, az, dt, change2, series);
        }
        priorDistance2 = distance2;
        if (distance2 < sq(1f)) hit = false;
        if (impulse || error > GRAVITY_BAND && (hit || error >= 4.55f)) return true;
        return moving && straight && distance2 > sq(.65f) && error < GRAVITY_BAND &&
                (sameAxis || error > .2f && axial > -.09f * G);
    }

    private void project(long now) {
        // A single radial dead zone preserves diagonal slopes. The two thresholds
        // keep either face of a phone resting on a table from continually waking it.
        boolean wasFlat = flat;
        float threshold = rebased || flat ? .015f : .010f;
        flat = gx*gx + gy*gy < sq(threshold);
        tx = flat ? 0 : gx;
        ty = flat ? 0 : gy;

        // Wake immediately on clear motion. Confirm a tiny change over time so
        // a noisy sample costs no frames and a slow, intentional tilt still works.
        float delta2 = sq(tx - wakeX) + sq(ty - wakeY);
        if (delta2 < sq(.012f)) pending = -1;
        else if (pending < 0) pending = now;
        if (rebased || flat != wasFlat || delta2 >= sq(.025f)
                || (pending >= 0 && now - pending >= 80_000_000L)) {
            lastWake = now;
            pending = -1;
            active = true;
        }
        // While frames are already running, let the wake reference settle
        // with the last fraction of a turn. Freeze it before sleep so a
        // gradual tilt still wakes the scene and late sensor noise does not.
        if (now - lastWake < 240_000_000L) {
            wakeX = tx; wakeY = ty;
            pending = -1;
        }
    }

    private void impact(long now, float x, float y, float z, float dt, float change2, boolean series) {
        float strength2 = weighted2(x, y, z);
        if (strength2 < strokeFloor2) return;
        float estimated = (float) Math.sqrt(strength2);
        // A faster sensor sees the rising edge sooner. Estimate a bounded
        // part of the remaining rise without delaying the first frame or
        // exaggerating a sharp, single-sample knock.
        // A repeated shake can cross neutral exactly at the sampling time.
        if (dt < .05f && estimated < 14f && (series || priorDistance2 > sq(.75f))) {
            // Blend the measured peak and the rate of change in quadrature.
            // A strong shake crosses the threshold earlier, while it is
            // still rising fast. Cap the forecast for a single sharp spike.
            float rise2 = change2 / sq(Math.max(dt, .005f));
            float horizon = Math.min(.048f, 2.5f * (.05f - dt));
            estimated = Math.min(14f, (float) Math.sqrt(strength2 + sq(horizon) * rise2));
        }
        emit(now, x, y, z, Math.min(1800f, 110f * (estimated - 2f * restraint)));
    }

    private static float weighted2(float x, float y, float z) {
        return sq(x) + sq(y) + sq(.68f * z);
    }

    private void emit(long now, float x, float y, float z, float speed) {
        if (sensitivity == 0) return;
        speed *= gain;
        float planar2 = x*x + y*y;
        if (planar2 < .12f * weighted2(x, y, z)) {
            // A face-on knock has no reliable lateral sign. Spread radially.
            kickNormal = speed;
        } else {
            float scale = speed / (float) Math.sqrt(planar2);
            kickX = x * scale;
            kickY = y * scale;
        }
        hitX = x; hitY = y; hitZ = z;
        hit = true;
        lastHit = now;
        active = true;
    }

    private static float sq(float n) { return n * n; }
}
