// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.mobile;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.HandlerThread;

/**
 * An optional soft tap when icons meet. The sound is computed once, so there is
 * no audio file. It follows the system volume, stays silent in silent mode and
 * never interrupts music.
 */
final class CollisionSound {
    static final int RATE = 22050;
    private static final int VOICES = 3;
    private HandlerThread thread;
    private Handler handler;
    // Only touched on the sound thread.
    private AudioTrack[] voices;
    private int next;

    /** A short wooden note that dies away in about a tenth of a second. */
    static short[] tone() {
        short[] wave = new short[RATE * 110 / 1000];
        for (int i = 0; i < wave.length; i++) {
            double t = i / (double) RATE;
            double attack = Math.min(1, t / .002), tail = Math.min(1, (wave.length - 1 - i) / (.012 * RATE));
            double note = Math.sin(2 * Math.PI * 523 * t) * Math.exp(-t * 48)
                    + .28 * Math.sin(2 * Math.PI * 1318 * t) * Math.exp(-t * 95);
            wave[i] = (short) Math.round(note * attack * tail * .62 * Short.MAX_VALUE);
        }
        return wave;
    }

    /** From a light touch to a firm throw, always quiet. Speed is in dp per second. */
    static float volume(float speed) {
        return .05f + .27f * Math.max(0, Math.min(1, (speed - 105) / 900));
    }

    void play(float speed) {
        if (thread == null) {
            thread = new HandlerThread("icon-sound", android.os.Process.THREAD_PRIORITY_AUDIO);
            thread.start();
            handler = new Handler(thread.getLooper());
        }
        handler.post(() -> strike(speed));
    }

    private void strike(float speed) {
        try {
            if (voices == null) {
                short[] tone = tone();
                voices = new AudioTrack[VOICES];
                for (int i = 0; i < VOICES; i++) {
                    voices[i] = new AudioTrack.Builder()
                            .setAudioAttributes(new AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                            .setTransferMode(AudioTrack.MODE_STATIC)
                            .setBufferSizeInBytes(tone.length * 2).build();
                    voices[i].write(tone, 0, tone.length);
                }
            }
            AudioTrack voice = voices[next];
            // Three close notes. The same one every time would sound like a machine.
            voice.setPlaybackRate(RATE * (next == 0 ? 100 : next == 1 ? 112 : 89) / 100);
            next = (next + 1) % VOICES;
            voice.stop();
            voice.reloadStaticData();
            voice.setVolume(volume(speed));
            voice.play();
        } catch (RuntimeException unavailable) {
            // No audio output, or none left. The icons keep moving in silence.
            free();
        }
    }

    private void free() {
        if (voices != null) for (AudioTrack voice : voices) if (voice != null) voice.release();
        voices = null;
    }

    void release() {
        if (thread == null) return;
        handler.removeCallbacksAndMessages(null);
        handler.post(this::free);
        thread.quitSafely();
        thread = null;
        handler = null;
    }
}
