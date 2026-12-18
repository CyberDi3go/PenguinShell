// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import org.junit.Test;

import static org.junit.Assert.*;

public final class TiltInputTest {
    private static final float G = 9.81f;
    private static final long MS = 1_000_000L;

    private static void noKick(TiltInput input) {
        assertEquals(0f, input.kickX, 0f);
        assertEquals(0f, input.kickY, 0f);
        assertEquals(0f, input.kickNormal, 0f);
    }

    @Test public void rightAndDownFollowTheDisplayInAllFourOrientations() {
        TiltInput input = new TiltInput();
        float[][] raw = {{-3,4}, {4,3}, {3,-4}, {-4,-3}};
        for (int i = 0; i < 4; i++) {
            long now = i * 50 * MS;
            input.sample(now, i, raw[i][0], raw[i][1], (float) Math.sqrt(G*G - 25));
            assertEquals(3 / G, input.tx, .001f);
            assertEquals(4 / G, input.ty, .001f);
            noKick(input);

            input.reset();
            input.sample(now, i, 0, 0, G);
            input.sample(now + 20*MS, i, raw[i][0]*2, raw[i][1]*2, G);
            assertEquals(.75f, input.kickX / input.kickY, .001f);
            assertTrue(input.kickY > 0);
            input.reset();
        }
    }

    @Test public void tiltAndOrientationChangesNeverGenerateKicks() {
        TiltInput input = new TiltInput();
        for (int i = 0; i <= 100; ++i) {
            double angle = .5 * Math.PI * i / 100;
            input.sample(i * 20 * MS, 0, (float) (G * Math.sin(angle)), 0, (float) (G * Math.cos(angle)));
            noKick(input);
        }
        assertTrue(input.tx < -.96f);
        // Even a single-sample quarter turn preserves total gravitational force.
        input.sample(2020 * MS, 0, 0, G, 0);
        noKick(input);
        input.sample(2040 * MS, 1, 0, G, 0);
        noKick(input);
        assertEquals(1f, input.tx, 0f);
        assertEquals(0f, input.ty, 0f);
    }

    @Test public void impactsHaveInertiaAndCannotPoisonTheFollowingTilt() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, 0, G);
        input.sample(20 * MS, 0, 6, 8, G);
        assertTrue(input.active);
        assertTrue(input.kickX < -400 && input.kickY > 400);
        double speed = Math.hypot(input.kickX, input.kickY);
        assertTrue(speed >= 500 && speed <= 1800);
        input.sample(40 * MS, 0, -6, -8, G);
        noKick(input);
        input.sample(60 * MS, 0, 0, 0, G);
        noKick(input);
        assertEquals(0f, input.tx, 0f);
        assertEquals(0f, input.ty, 0f);
        input.sample(180 * MS, 0, -70, 0, G);
        assertEquals(1440f, input.kickX, .01f);
        input.sample(200 * MS, 0, 0, 0, G);
        noKick(input);
        input.sample(340 * MS, 0, 0, 0, G+14);
        assertTrue(input.kickNormal > 500f);
        assertEquals(0f, input.kickY, 0f);
        assertEquals(0f, input.kickX, 0f);
    }

    @Test public void noiseStaysIdleWhileGradualTiltEventuallyWakesTheView() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, 0, G);
        for (int i = 1; i < 100; ++i) {
            input.sample(i * 25 * MS, 0, .05f, (i % 2 == 0 ? -.05f : .05f), G);
            assertFalse(input.active);
            noKick(input);
        }
        boolean woken = false;
        for (int i = 0; i < 100; ++i) {
            input.sample((100 + i) * 25 * MS, 0, i * .006f, 0, G);
            woken |= input.active;
            noKick(input);
        }
        assertTrue(woken);
        assertTrue(input.tx < -.05f);
    }

    @Test public void invalidSamplesGapsAndInitialShocksCannotStartAThrow() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, -22, 0, 0);
        noKick(input);
        input.sample(30 * MS, 0, 0, G, 0);
        noKick(input);
        input.sample(50 * MS, 0, -18, G, 0);
        assertTrue(input.kickX > 0);
        input.sample(50 * MS, 0, 21, G, 0);
        noKick(input);
        input.sample(100 * MS, 0, Float.NaN, 0, Float.POSITIVE_INFINITY);
        noKick(input);
        assertEquals(1f, input.ty, 0f);
        input.sample(600 * MS, 0, 50, 0, 0);
        noKick(input);
        input.sample(640 * MS, 0, 0, 0, G);
        noKick(input);
        input.reset();
        assertFalse(input.active);
        noKick(input);
        assertEquals(0f, input.tx, 0f);
        assertEquals(0f, input.ty, 0f);
    }

    @Test public void slowSensorAndFastSensorConvergeAtSimilarTimes() {
        TiltInput fast = new TiltInput(), slow = new TiltInput();
        fast.sample(0, 0, 0, 0, G);
        slow.sample(0, 0, 0, 0, G);
        for (int i = 1; i <= 20; ++i) fast.sample(i*10*MS, 0, -G, 0, 0);
        for (int i = 1; i <= 5; ++i) slow.sample(i*40*MS, 0, -G, 0, 0);
        assertEquals(fast.tx, slow.tx, .05f);
        assertTrue(fast.tx > .7f && fast.tx < 1f);
    }

    @Test public void onlyAdoptANewBaselineOnValidStartupRotationOrResume() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, G, 30);
        assertFalse(input.rebased);
        input.sample(25*MS, 0, 0, G, 0);
        assertTrue(input.rebased);
        input.sample(50*MS, 0, 0, G, 0);
        assertFalse(input.rebased);
        input.sample(75*MS, 1, 0, G, 0);
        assertTrue(input.rebased);
        input.sample(450*MS, 1, 0, 32, 0);
        assertFalse(input.rebased);
        assertEquals(1f, input.tx, 0f);
        input.sample(475*MS, 1, G, 0, 0);
        assertTrue(input.rebased);
        assertEquals(1f, input.ty, 0f);
        noKick(input);
        input.reset();
        assertFalse(input.rebased);
    }

    @Test public void absoluteProjectionPreservesBearingElevationAndBothFaces() {
        TiltInput input = new TiltInput();
        for (int bearing = 0; bearing < 360; bearing += 15) {
            double radians = Math.toRadians(bearing);
            for (int slope : new int[]{1, 5, 15, 30, 45, 70, 90}) {
                double tilt = Math.toRadians(slope);
                float x = (float) (Math.sin(tilt) * Math.cos(radians));
                float y = (float) (Math.sin(tilt) * Math.sin(radians));
                float z = (float) Math.cos(tilt);
                float[] nativeX = {-x, y, x, -y};
                float[] nativeY = {y, x, -y, -x};
                for (int r = 0; r < 4; r++) {
                    // A gain variation on all three axes should not change the angle.
                    for (float g : new float[]{9.20f, 10.35f}) {
                        for (int face : new int[]{-1, 1}) {
                            input.reset();
                            input.sample(0, r, nativeX[r] * g, nativeY[r] * g, face * z * g);
                            assertEquals(x, input.tx, .00001f);
                            assertEquals(y, input.ty, .00001f);
                            noKick(input);
                        }
                    }
                }
            }
        }
    }

    @Test public void inversionRespondsQuicklyAndNeverDriftsBackDown() {
        TiltInput input = new TiltInput();
        for (int interval : new int[]{10, 25, 65}) {
            input.reset();
            input.sample(0, 0, 0, G, 0);
            for (int ms = interval; ms <= 120_000; ms += interval) {
                float noise = (float) (.04 * Math.sin(.035 * ms));
                input.sample(ms * MS, 0, noise, -G + noise, 0);
                noKick(input);
                if (ms >= 240) assertTrue(input.ty < -.90f);
                if (ms >= 2_000) {
                    assertTrue(input.ty < -.999f);
                    assertFalse(input.active);
                }
            }
        }
    }

    @Test public void flatDeadZoneIsRadialAndReturnsExactlyToRest() {
        for (int face : new int[]{-1, 1}) {
            TiltInput input = new TiltInput();
            input.sample(0, 0, 0, 0, face * G);
            for (int i = 1; i <= 100; ++i) {
                // Below the threshold. Neither axis should wake a flat scene.
                input.sample(i * 65 * MS, 0, .09f, .09f, face * G);
                assertFalse(input.active);
                assertEquals(0f, input.tx, 0f);
                assertEquals(0f, input.ty, 0f);
            }
            for (int i = 101; i <= 120; ++i) {
                // Two small axes together exceed the threshold.
                input.sample(i * 65 * MS, 0, .13f, .13f, face * G);
            }
            assertTrue(input.ty > .012f);
            assertEquals(-input.tx, input.ty, .0001f);
            for (int i = 121; i <= 140; ++i) {
                // Inside the hysteresis band. Keep the existing slope.
                input.sample(i * 65 * MS, 0, .09f, .09f, face * G);
                assertTrue(input.ty > 0);
            }
            for (int i = 141; i <= 200; ++i) input.sample(i * 65 * MS, 0, 0, 0, face * G);
            assertEquals(0f, input.tx, 0f);
            assertEquals(0f, input.ty, 0f);
            assertFalse(input.active);
        }
    }

    @Test public void aFaceOnKnockHasNoPreferredLateralDirection() {
        for (int face : new int[]{-1, 1}) {
            TiltInput input = new TiltInput();
            input.sample(0, 0, 0, 0, face * G);
            input.sample(20 * MS, 0, 1.4f, -.6f, face * (G + 18));
            assertTrue(input.kickNormal > 900 && input.kickNormal <= 1800);
            assertEquals(0f, input.kickX, 0f);
            assertEquals(0f, input.kickY, 0f);
            input.sample(90 * MS, 0, 1f, 0, face * (G + 24));
            noKick(input); // Continuing the same stroke should not fire again.
            input.sample(150 * MS, 0, 0, 0, face * G);
            noKick(input);
        }
    }

    @Test public void heldForceFiresOnceButAReversalWorksWithoutAnIntermediateSample() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, -G, 0);
        input.sample(65 * MS, 0, 8, -G, 0);
        assertTrue(input.kickX < -500);
        input.sample(130 * MS, 0, 16, -G, 0);
        noKick(input);
        input.sample(195 * MS, 0, -16, -G, 0);
        assertTrue(input.kickX > 500);
        assertEquals(0f, input.kickY, .01f);
        input.sample(260 * MS, 0, 0, -G, 0);
        noKick(input);
        assertEquals(-1f, input.ty, .0001f);
    }

    @Test public void repeatedShakesHaveOneImpulsePerStrokeAtBothSamplingRates() {
        for (int interval : new int[]{25, 65}) {
            TiltInput input = new TiltInput();
            int pulses = 0;
            input.sample(0, 0, 0, 0, G);
            for (int ms = interval; ms < 4_000; ms += interval) {
                float acceleration = 12f * (float) Math.sin(2 * Math.PI * ms / 400);
                input.sample(ms * MS, 0, acceleration, 0, G);
                if (input.kickX == 0) continue;
                assertTrue(input.kickX * acceleration < 0);
                assertEquals(pulses % 2 == 0, input.kickX < 0);
                assertEquals(0f, input.kickNormal, 0f);
                pulses++;
            }
            assertEquals(20, pulses);
        }
    }

    @Test public void droppedReadingsDoNotCauseAThrowOrRestoreOldAxes() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, -G, 0);
        input.sample(65 * MS, 0, 0, 0, 0);
        noKick(input);
        assertEquals(-1f, input.ty, 0f);
        input.sample(130 * MS, 0, Float.MAX_VALUE, Float.MIN_VALUE, 0);
        noKick(input);
        input.sample(195 * MS, 2, 0, 30, 0);
        noKick(input);
        input.sample(260 * MS, 2, 0, G, 0);
        assertTrue(input.rebased);
        assertEquals(-1f, input.ty, 0f);
        input.sample(240 * MS, 0, 0, G, 0); // Late delivery from the old orientation.
        assertFalse(input.rebased);
        assertEquals(-1f, input.ty, 0f);
        noKick(input);
    }

    @Test public void smallTiltsTrackPromptlyWithoutOvershoot() {
        for (int interval : new int[]{10, 25, 65}) {
            for (int sign : new int[]{-1, 1}) {
                TiltInput input = new TiltInput();
                input.sample(0, 0, 0, 0, G);
                float sine = (float) Math.sin(Math.toRadians(2));
                float z = G * (float) Math.sqrt(1 - sine*sine);
                float previous = 0;
                for (int ms = interval; ms <= 160 + 2 * interval; ms += interval) {
                    input.sample(ms * MS, 0, -sign * G * sine, 0, z);
                    noKick(input);
                    assertTrue(sign * input.tx >= previous);
                    assertTrue(sign * input.tx <= sine + .00001f);
                    previous = sign * input.tx;
                }
                assertTrue(previous >= .9f * sine);
            }
        }
    }

    @Test public void highSensitivityRetainsSlowShakesWithNoise() {
        for (int interval : new int[]{10, 25, 65}) {
            TiltInput input = new TiltInput();
            input.setSensitivity(150);
            input.sample(0, 0, 0, 0, G);
            int pulses = 0;
            for (int ms = interval; ms < 4_000; ms += interval) {
                float x = 6f * (float) Math.sin(3 * Math.PI * ms / 1_000);
                float noise = .04f * (float) Math.cos(.27 * ms);
                input.sample(ms * MS, 0, x + noise, 0, G - noise);
                if (input.kickX == 0) continue;
                assertTrue(input.kickX * x < 0);
                assertEquals(pulses % 2 == 0, input.kickX < 0);
                assertEquals(600f, Math.abs(input.kickX), 150f);
                pulses++;
            }
            assertEquals(12, pulses);
        }
    }

    @Test public void wristRotationTracksAnArcWithoutLaunchingIcons() {
        // Sensor 7 cm from the axis of rotation. The centripetal acceleration
        // changes the measured magnitude, unlike a pure change in orientation.
        double speed = Math.toRadians(300);
        for (int interval : new int[]{10, 25, 65}) {
            for (int start : new int[]{0, 90, 180, 270}) {
                TiltInput input = new TiltInput();
                for (int ms = 0; ms <= 600; ms += interval) {
                    double angle = Math.toRadians(start) + speed * ms / 1_000;
                    double inward = ms == 0 ? 0 : .07 * speed * speed;
                    input.sample(ms * MS, 0, (float) (G * Math.sin(angle) - inward),
                            0, (float) (G * Math.cos(angle)));
                    noKick(input);
                    assertEquals(-Math.sin(angle), input.tx, .46);
                }
            }
        }
    }

    @Test public void knockImmediatelyAfterAFlipUsesTheNewGravityDirection() {
        TiltInput input = new TiltInput();
        input.sample(0, 0, 0, G, 0);
        input.sample(25 * MS, 0, 0, -G, 0);
        noKick(input);
        input.sample(50 * MS, 0, -8, -G, 0);
        assertTrue(input.kickX > 500);
        assertEquals(0f, input.kickY, .01f);
        assertEquals(0f, input.kickNormal, 0f);
    }

    @Test public void strongerShakesStillThrowHarderWhenSampledAtZeroCrossings() {
        for (int interval : new int[]{10, 25, 65}) {
            float previous = 0;
            for (float peak : new float[]{8f, 10f, 16f}) {
                TiltInput input = new TiltInput();
                input.sample(0, 0, 0, 0, G);
                float sum = 0;
                for (int ms = interval; ms < 4_000; ms += interval) {
                    float x = peak * (float) Math.sin(2 * Math.PI * ms / 400);
                    input.sample(ms * MS, 0, x, 0, G);
                    sum += Math.abs(input.kickX);
                }
                assertTrue(sum > previous);
                previous = sum;
            }
        }
    }

    @Test public void ordinaryHandlingAndSoftBumpsCannotStartAThrow() {
        for (int interval : new int[]{10, 20, 33, 65}) {
            TiltInput input = new TiltInput();
            for (int ms = 0; ms < 10_000; ms += interval) {
                double phase = 2 * Math.PI * ms / 510;
                // Walking sway with vertical bounce, then an ordinary light shake.
                float x = (float) Math.sin(phase) * (ms < 5000 ? 1.8f : 5.7f);
                float y = G + (ms < 5000 ? 2.4f * (float) Math.sin(2 * phase) : 0f);
                input.sample(ms * MS, 0, x, y, .5f * (float) Math.sin(phase));
                noKick(input);
            }
            input.reset();
            input.sample(0, 0, 0, G, 0);
            input.sample(interval * MS, 0, 3.8f, G, 0);
            noKick(input);
            input.sample(2 * interval * MS, 0, 0, G, 0);
            noKick(input);
            input.sample(4 * interval * MS, 0, 0, G, 5);
            noKick(input);
            input.sample(5 * interval * MS, 0, 0, G, 0);
            noKick(input);
        }
    }

    @Test public void adjustableThresholdAndGainPreserveDirectionAndTiltAfterReset() {
        TiltInput input = new TiltInput();
        float last = 0;
        for (int setting : new int[]{0, 10, 50, 100, 150}) {
            input.setSensitivity(setting);
            input.reset();
            input.sample(0, 0, 0, G, 0);
            input.sample(20 * MS, 0, -16, G, 0);
            if (setting == 0) noKick(input);
            else assertTrue(input.kickX > last);
            last = input.kickX;
            for (int ms = 40; ms < 200; ms += 20) input.sample(ms * MS, 0, 0, G, 0);
            input.sample(200 * MS, 0, -8, G, 0);
            assertEquals(setting >= 100, input.kickX > 0);
            for (int ms = 220; ms < 360; ms += 20) input.sample(ms * MS, 0, 0, G, 0);
            input.sample(360 * MS, 0, -6, G, 0);
            assertEquals(setting == 150, input.kickX > 0);
            for (int ms = 380; ms < 540; ms += 20) input.sample(ms * MS, 0, 0, G, 0);
            input.sample(540 * MS, 0, 0, G, 20);
            assertEquals(setting != 0, input.kickNormal > 0);
            for (int ms = 580; ms <= 1500; ms += 20) {
                input.sample(ms * MS, 0, -G, 0, 0);
                if (setting == 0) noKick(input);
            }
            assertTrue(input.tx > .98f);
            assertEquals(0f, input.ty, .02f);
        }
        assertEquals(1760f, last, .01f);
    }

    @Test public void noisyRestAfterAHalfTurnNeedsNoMoreFrames() {
        for (int interval : new int[]{25, 65}) {
            TiltInput input = new TiltInput();
            int ms = 0;
            for (; ms < 800; ms += interval) {
                double angle = Math.PI * ms / 800;
                input.sample(ms * MS, 0, (float) (-G * Math.sin(angle)), (float) (G * Math.cos(angle)), 0);
                noKick(input);
            }
            for (; ms < 3_000; ms += interval) input.sample(ms * MS, 0, 0, -G, 0);
            java.util.Random noise = new java.util.Random(39);
            for (int i = 0; i < 120_000; i += interval) {
                input.sample((ms + i) * MS, 0,
                        -G * ((float) noise.nextGaussian() * .003f),
                        G * (-1 + (float) noise.nextGaussian() * .003f),
                        G * ((float) noise.nextGaussian() * .003f));
                assertFalse(input.active);
                assertTrue(input.ty < -.999f);
                noKick(input);
            }
        }
    }
}
