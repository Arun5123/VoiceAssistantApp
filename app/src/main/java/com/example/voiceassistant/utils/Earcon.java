package com.example.voiceassistant.utils;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Jarvis's short sounds: a double beep when it starts listening, a soft low beep when it stops.
 * Played by Jarvis itself (not a tone generator) with the same audio attributes as its voice, so
 * they reach a Bluetooth headset too, and so Android counts Jarvis as the app that last played
 * audio, which sends headset button presses to it during a conversation.
 */
public final class Earcon {
    private static final String TAG = "Earcon";
    private static final int RATE = 16_000;
    private static final short[] START = concat(tone(1200, 90), silence(50), tone(1200, 90));
    private static final short[] END = tone(700, 140);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private AudioTrack track;

    public void start(AudioAttributes attributes) {
        play(START, attributes);
    }

    public void end(AudioAttributes attributes) {
        play(END, attributes);
    }

    public void release() {
        handler.removeCallbacksAndMessages(null);
        if (track != null) {
            try {
                track.release();
            } catch (RuntimeException ignored) {
            }
            track = null;
        }
    }

    private void play(short[] pcm, AudioAttributes attributes) {
        release();
        try {
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(pcm.length * 2)
                    .build();
            t.write(pcm, 0, pcm.length);
            t.play();
            track = t;
            handler.postDelayed(this::release, pcm.length * 1000L / RATE + 300);
        } catch (RuntimeException e) {
            // The sound is optional.
            Log.w(TAG, "Couldn't play: " + e.getMessage());
        }
    }

    /** A sine tone with 10 ms fades, at about a third of full scale. */
    static short[] tone(int hz, int millis) {
        int n = RATE * millis / 1000;
        int fade = RATE / 100;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            double envelope = Math.min(1.0, Math.min(i, n - 1 - i) / (double) fade);
            out[i] = (short) (Math.sin(2 * Math.PI * hz * i / RATE) * 11000 * envelope);
        }
        return out;
    }

    static short[] silence(int millis) {
        return new short[RATE * millis / 1000];
    }

    static short[] concat(short[]... parts) {
        int n = 0;
        for (short[] p : parts) n += p.length;
        short[] out = new short[n];
        int at = 0;
        for (short[] p : parts) {
            System.arraycopy(p, 0, out, at, p.length);
            at += p.length;
        }
        return out;
    }
}
