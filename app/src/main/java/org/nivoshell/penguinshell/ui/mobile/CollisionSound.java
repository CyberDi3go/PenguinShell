// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;

/**
 * Optional short sounds for the icons. Each one is computed the first time it plays, so
 * there are no audio files. They follow the system volume, stay silent in silent mode and
 * never interrupt music.
 */
public final class CollisionSound {
    /** Two notes in Hz with their decay, the length in ms and how far the pitch slides in that time. */
    public enum Cue {
        /** A drop of water. */
        TAP(430, 1290, 46, 90, 95, 1.55f),
        GRAB(520, 1040, 40, 70, 90, 1.22f),
        DROP(350, 700, 34, 80, 130, .74f),
        /** Wood on wood. */
        HIT(523, 1318, 48, 95, 110, 1),
        OPEN(392, 784, 20, 30, 220, 1.5f),
        CLOSE(587, 880, 24, 38, 190, .667f);

        final float low, high, fall, highFall, slide;
        final int length;

        Cue(float low, float high, float fall, float highFall, int length, float slide) {
            this.low = low;
            this.high = high;
            this.fall = fall;
            this.highFall = highFall;
            this.length = length;
            this.slide = slide;
        }
    }

    static final int RATE = 22050;
    private static final int VOICES = 3;
    private HandlerThread thread;
    private Handler handler;
    // Only touched on the sound thread.
    private final AudioTrack[] voices = new AudioTrack[Cue.values().length + VOICES - 1];
    private int next;

    static short[] tone(Cue cue) {
        short[] wave = new short[RATE * cue.length / 1000];
        double low = 0, high = 0;
        for (int i = 0; i < wave.length; i++) {
            double t = i / (double) RATE, way = Math.min(1, t / (.55 * cue.length / 1000));
            // The slide is quick at first, like a bubble, and then holds the last note.
            double pitch = 1 + (cue.slide - 1) * way * (2 - way);
            double attack = Math.min(1, t / .002), tail = Math.min(1, (wave.length - 1 - i) / (.012 * RATE));
            double note = Math.sin(low) * Math.exp(-t * cue.fall) + .28 * Math.sin(high) * Math.exp(-t * cue.highFall);
            wave[i] = (short) Math.round(note * attack * tail * .62 * Short.MAX_VALUE);
            low += 2 * Math.PI * cue.low * pitch / RATE;
            high += 2 * Math.PI * cue.high * pitch / RATE;
        }
        return wave;
    }

    /** From a light touch to a firm throw, always quiet. Speed is in dp per second. */
    static float volume(float speed) {
        return .05f + .27f * Math.max(0, Math.min(1, (speed - 105) / 900));
    }

    /** Strength goes from 0 to 1, except for a hit, which takes the result of volume(). */
    public void play(Cue cue, float strength) {
        if (thread == null) {
            thread = new HandlerThread("icon-sound", android.os.Process.THREAD_PRIORITY_AUDIO);
            thread.start();
            handler = new Handler(thread.getLooper());
        }
        float volume = cue == Cue.HIT ? strength : .22f * strength;
        handler.post(() -> strike(cue, volume));
    }

    private void strike(Cue cue, float volume) {
        try {
            // Three close notes for the hits. The same one every time would sound like a machine.
            int turn = cue == Cue.HIT ? next : 0;
            if (cue == Cue.HIT) next = (next + 1) % VOICES;
            int slot = turn == 0 ? cue.ordinal() : Cue.values().length + turn - 1;
            AudioTrack voice = voices[slot];
            if (voice == null) {
                short[] tone = tone(cue);
                voice = voices[slot] = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .setBufferSizeInBytes(tone.length * 2).build();
                voice.write(tone, 0, tone.length);
                voice.setPlaybackRate(RATE * (turn == 0 ? 100 : turn == 1 ? 112 : 89) / 100);
            } else {
                voice.stop();
                voice.reloadStaticData();
            }
            voice.setVolume(volume);
            voice.play();
        } catch (RuntimeException unavailable) {
            // No audio output, or none left. The icons keep moving in silence.
            free();
        }
    }

    private void free() {
        for (int i = 0; i < voices.length; i++) {
            if (voices[i] != null) voices[i].release();
            voices[i] = null;
        }
    }

    public void release() {
        if (thread == null) return;
        handler.removeCallbacksAndMessages(null);
        handler.post(this::free);
        thread.quitSafely();
        thread = null;
        handler = null;
    }
}
