package com.example.voiceassistant.features.callanswer;

import android.Manifest;
import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.voiceassistant.services.VoiceAssistantService;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Listens to the room for about a second before answering and says how loud it is (dBFS). Background thread. */
final class NoiseProbe {
    private NoiseProbe() {}

    private static final String TAG = "CallAnswer";

    /** Loudness of the surroundings in dBFS, or NaN when the mic could not be read (no permission, busy, or only zeros came back). */
    @android.annotation.SuppressLint("MissingPermission") // permission checked before the call (or SecurityException caught); lint cannot see the helper
    static double measure(Context c) {
        if (!AnswerPhone.has(c, Manifest.permission.RECORD_AUDIO)) return Double.NaN;
        Handler main = new Handler(Looper.getMainLooper());
        CountDownLatch l = new CountDownLatch(1);
        main.post(() -> {
            try {
                VoiceAssistantService.suspendListening();
            } catch (RuntimeException e) {
                Log.w(TAG, "noise: pause mic " + e.getClass().getSimpleName());
            }
            l.countDown();
        });
        AudioRecord rec = null;
        double db = Double.NaN;
        try {
            l.await(1, TimeUnit.SECONDS);
            Thread.sleep(250);
            int rate = 16000;
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min > 0) {
                rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2);
                if (rec.getState() == AudioRecord.STATE_INITIALIZED) {
                    rec.startRecording();
                    short[] buf = new short[rate / 10];
                    double sumSq = 0;
                    long n = 0;
                    long until = System.currentTimeMillis() + 1_100L;
                    int chunk = 0;
                    while (System.currentTimeMillis() < until) {
                        int got = rec.read(buf, 0, buf.length);
                        if (got <= 0) break;
                        if (++chunk <= 1) continue; // the first tenth of a second is start-up noise
                        double r = Loudness.rms(buf, got);
                        sumSq += r * r * got;
                        n += got;
                    }
                    if (n > 0) db = AnswerRoute.dbfs(Math.sqrt(sumSq / n));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            Log.w(TAG, "noise probe: " + e.getClass().getSimpleName());
        } finally {
            if (rec != null) {
                try {
                    rec.stop();
                } catch (RuntimeException ignored) {
                    // not recording
                }
                rec.release();
            }
            main.post(() -> {
                try {
                    VoiceAssistantService.resumeListening();
                } catch (RuntimeException e) {
                    Log.w(TAG, "noise: resume mic " + e.getClass().getSimpleName());
                }
            });
        }
        Log.i(TAG, "CALLANSWER noise=" + (Double.isNaN(db) ? "unmeasured" : Math.round(db) + "dBFS"));
        return db;
    }
}
