// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.VibrationAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;

import java.util.concurrent.Executor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Pulses for physical contacts, as strong as the blow. View.performHapticFeedback only offers a
 * few fixed effects made for a finger at rest, which a phone in motion hides, and Android
 * silences them along with the vibration of its own buttons.
 */
final class ImpactBuzz {
    private static final int LEVELS = 8;
    // Talking to the vibrator can wait for the system. It never holds up a frame, and a pulse
    // that finds it busy is dropped instead of arriving late.
    private static final Executor WORKER = new ThreadPoolExecutor(0, 1, 5, TimeUnit.SECONDS,
            new SynchronousQueue<>(), task -> new Thread(task, "impact-buzz"), new ThreadPoolExecutor.DiscardPolicy());

    private final Vibrator vibrator;
    private final VibrationEffect[] effects = new VibrationEffect[LEVELS + 1];
    private final boolean scaled, crisp;

    ImpactBuzz(Context context) {
        Vibrator found = context.getSystemService(Vibrator.class);
        vibrator = found != null && found.hasVibrator() ? found : null;
        scaled = vibrator != null && vibrator.hasAmplitudeControl();
        crisp = vibrator != null && Build.VERSION.SDK_INT >= 30 && vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK);
    }

    /** Milliseconds during which the motor may still shake the accelerometer. */
    static int echo(float strength) { return length(strength) + 55; }

    static int length(float strength) { return Math.round(10 + 18 * strength); }
    static int amplitude(float strength) { return Math.round(60 + 195 * strength); }

    void play(float strength) {
        if (vibrator == null || !(strength > 0)) return;
        int level = Math.max(1, Math.min(LEVELS, (int) Math.ceil(strength * LEVELS)));
        if (effects[level] == null) effects[level] = effect(level / (float) LEVELS);
        VibrationEffect effect = effects[level];
        WORKER.execute(() -> {
            try {
                send(effect);
            } catch (RuntimeException refused) {
                // Some systems reject an effect or a usage. The scene goes on without it.
            }
        });
    }

    private VibrationEffect effect(float strength) {
        if (Build.VERSION.SDK_INT >= 30 && crisp && (strength < .5f || !scaled))
            return VibrationEffect.startComposition().addPrimitive(strength < .4f
                ? VibrationEffect.Composition.PRIMITIVE_TICK : VibrationEffect.Composition.PRIMITIVE_CLICK,
                Math.min(1, .35f + .8f * strength)).compose();
        // A longer push also moves the slower motors, which need some time to be felt.
        if (scaled) return VibrationEffect.createOneShot(length(strength), amplitude(strength));
        return VibrationEffect.createPredefined(strength < .4f ? VibrationEffect.EFFECT_TICK
                : strength < .75f ? VibrationEffect.EFFECT_CLICK : VibrationEffect.EFFECT_HEAVY_CLICK);
    }

    /** Contact with a simulated object, not the click of a button. */
    @SuppressWarnings("deprecation")
    private void send(VibrationEffect effect) {
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect,
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_PHYSICAL_EMULATION));
        else vibrator.vibrate(effect, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
    }
}
