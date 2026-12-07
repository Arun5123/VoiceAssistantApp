package com.example.voiceassistant.features.voiceid;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.Arrays;

/** Records a few seconds of 16 kHz mono audio from the voice-recognition microphone (enrolment, checks). */
final class VoiceRecorder {
    private VoiceRecorder() {}

    private static final String TAG = "VoiceLock";
    private static final int RATE = SpeechFrames.RATE;

    /**
     * Records {@code millis} of audio, or null when the microphone can't be opened (no permission,
     * or another app has it). Blocking: background thread only, with Jarvis's own listening paused.
     */
    static short[] record(Context context, long millis) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        int samples = (int) (RATE * millis / 1000);
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord record;
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(min, RATE));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't open the microphone: " + e.getMessage());
            return null;
        }
        try {
            if (record.getState() != AudioRecord.STATE_INITIALIZED) return null;
            record.startRecording();
            short[] out = new short[samples];
            int got = 0;
            while (got < samples) {
                int n = record.read(out, got, Math.min(RATE / 10, samples - got));
                if (n <= 0) break;
                got += n;
            }
            return got == samples ? out : Arrays.copyOf(out, got);
        } catch (RuntimeException e) {
            Log.w(TAG, "Recording failed: " + e.getMessage());
            return null;
        } finally {
            try {
                record.stop();
            } catch (IllegalStateException ignored) {
                // never started
            }
            record.release();
        }
    }
}
