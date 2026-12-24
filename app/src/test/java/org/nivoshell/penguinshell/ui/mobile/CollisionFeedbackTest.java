// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CollisionFeedbackTest {
    @Test public void tinyOrNonphysicalContactsDoNotBuzz() {
        CollisionFeedback h = new CollisionFeedback();
        for (float v : new float[]{0, -70, 90, 104, Float.NaN, Float.POSITIVE_INFINITY})
            assertEquals(0, h.sample(v, 1200, false), 0);
        assertTrue(h.sample(180, 1200, false) > 0);
        assertEquals("too close", 0, h.sample(980, 1216, false), 0);
        assertTrue("a harder blow", h.sample(980, 1270, false) > .6f);
        assertEquals("a lighter one right after", 0, h.sample(130, 1340, false), 0);
        assertTrue(h.sample(130, 1700, false) > 0);
        h.reset();
        assertTrue(h.sample(1200, 1710, false) > .7f);
    }

    @Test public void harderBlowsFeelStronger() {
        float before = 0;
        for (float v = 110; v < 1300; v += 60) {
            float now = new CollisionFeedback().sample(v, 5000, false);
            assertTrue(now >= before && now <= 1);
            before = now;
        }
        assertTrue(before > .9f);
        assertEquals(0, new CollisionFeedback().sample(200, 5000, true), 0);
    }

    @Test public void aLongRattleIsPacedButNeverMuted() {
        for (boolean saving : new boolean[]{true, false}) {
            CollisionFeedback h = new CollisionFeedback();
            int pulses = 0, second = 0;
            for (int ms = 0; ms < 20_000; ms += 8) {
                if (h.sample(1500, ms, saving) > 0) { pulses++; second++; }
                if (ms % 1000 == 992) {
                    assertTrue(ms + " ms: " + second, second >= (saving ? 2 : 4) && second <= (saving ? 4 : 11));
                    second = 0;
                }
            }
            assertTrue("pulses " + pulses, pulses > (saving ? 40 : 90));
        }
    }

    @Test public void aShakeWithoutContactsIsAnsweredOnce() {
        CollisionFeedback h = new CollisionFeedback();
        h.shaken(1000);
        int pulses = 0;
        for (int ms = 1000; ms < 3000; ms += 8) if (h.sample(0, ms, false) > 0) {
            assertTrue(ms >= 1120 && ms < 1140);
            pulses++;
        }
        assertEquals(1, pulses);
        h.shaken(4000);
        assertTrue(h.sample(150, 4040, false) >= .6f);
        for (int ms = 4040; ms < 5000; ms += 8) assertEquals(0, h.sample(0, ms, false), 0);
    }

    /** Sensor, scene and vibration together, as the view joins them. */
    private static final class Phone {
        final Flow flow = new Flow();
        final TiltInput tilt = new TiltInput();
        final CollisionFeedback contacts = new CollisionFeedback();
        final List<Integer> pulses = new ArrayList<>();
        final Random noise = new Random(7);
        int kicks;
        float motor;
        long echo;

        Phone(boolean river, boolean gravity) {
            flow.resize(384, 780);
            flow.setCalm(true);
            flow.setSoftness(.5f);
            flow.setGravity(gravity);
            flow.setSize(river ? 60 : 80);
            flow.setRiver(river);
            List<String> ids = new ArrayList<>();
            for (int i = 0; i < (river ? 90 : 14); i++) ids.add("app-" + i);
            flow.sync(ids);
            tilt.setSensitivity(100);
        }

        void run(int from, int to, float strength, float hz, float dirX, float dirY) {
            for (int ms = from; ms < to; ms += 4) {
                if (ms % 20 == 0) {
                    float a = strength * (float) Math.sin(2 * Math.PI * hz * (ms - from) / 1000);
                    float shake = ms < echo ? motor : 0;
                    tilt.sample(ms * 1_000_000L, 0, a * dirX + jitter(.12f + shake),
                            5.2f + a * dirY + jitter(.12f + shake), 8.3f + jitter(.12f + shake));
                    if (tilt.rebased) flow.rebaseTilt(tilt.tx, tilt.ty);
                    if (tilt.kickNormal > 0) flow.kickNormal(tilt.kickNormal);
                    else if (tilt.kickX != 0 || tilt.kickY != 0) flow.kick(tilt.kickX, tilt.kickY);
                    else continue;
                    kicks++;
                    contacts.shaken(ms);
                }
                if (ms % 16 == 0) {
                    flow.step(.016f, ms * .001f, tilt.tx, tilt.ty, false);
                    float s = contacts.sample(flow.consumeImpact(), ms, false);
                    if (s > 0) {
                        pulses.add(ms);
                        echo = ms + ImpactBuzz.length(s) + 40;
                        tilt.expectEcho((ms + ImpactBuzz.echo(s)) * 1_000_000L);
                    }
                }
            }
        }

        private float jitter(float amount) { return amount * (2 * noise.nextFloat() - 1); }

        int during(int from, int to) {
            int n = 0;
            for (int ms : pulses) if (ms >= from && ms < to) n++;
            return n;
        }
    }

    @Test public void everySecondOfAShakeIsFelt() {
        for (boolean river : new boolean[]{false, true}) for (boolean gravity : new boolean[]{false, true}) {
            if (river && gravity) continue;
            for (float hz : new float[]{2.5f, 3.5f, 5}) for (float strength : new float[]{13, 20, 30})
                for (float[] dir : new float[][]{{1, 0}, {0, 1}, {.7f, -.7f}}) {
                    Phone phone = new Phone(river, gravity);
                    phone.run(0, 1000, 0, 1, 0, 0);
                    phone.run(1000, 13_000, strength, hz, dir[0], dir[1]);
                    String how = "river " + river + " gravity " + gravity + " " + hz + " Hz " + strength + " " + dir[0] + "," + dir[1];
                    for (int s = 1; s < 12; s++) {
                        int felt = phone.during(1000 * s + 200, 1000 * s + 1200);
                        assertTrue(how + ", second " + s + ": " + felt + " of " + phone.kicks, felt >= 3);
                        assertTrue(how + ", second " + s + ": " + felt, felt <= 13);
                    }
                }
        }
    }

    @Test public void aPhoneAtRestAndAVibrationNeverFeedEachOther() {
        for (boolean river : new boolean[]{false, true}) {
            Phone phone = new Phone(river, false);
            phone.motor = 6;
            phone.run(0, 3000, 0, 1, 0, 0);
            phone.kicks = 0;
            phone.pulses.clear();
            phone.run(3000, 3400, 20, 3.5f, 1, 0);
            assertTrue(phone.kicks > 0);
            phone.run(3400, 12_000, 0, 1, 0, 0);
            assertEquals("still buzzing", 0, phone.during(5500, 12_000));
        }
    }
}
