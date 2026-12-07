package com.example.voiceassistant.features.voiceid;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.ConfigManager;

import java.util.Locale;
import java.util.function.Consumer;

/**
 * "Respond only to my voice": checks a clip of audio against the owner's learned voice. Used by the
 * wake word (services/WakeWordEngine) and, where the speech recogniser takes Jarvis's own audio,
 * by everything said in a conversation (services/VoiceAssistantService with {@link AudioTap}).
 *
 * <p>Safety first: voice lock behaves as off unless it's switched on, the voice has been learned and
 * the model is on the phone; if a clip can't be checked it's allowed. Typed commands and the Talk
 * button never go through it, and every decision is logged with its score (tag "VoiceLock").
 */
public final class VoiceLock {
    private VoiceLock() {}

    private static final String TAG = "VoiceLock";
    /** Less speech than this can't be checked (a voice print of room noise says nothing about who spoke). */
    static final float MIN_SPEECH_SECONDS = 0.3f;
    /** Only the latest seconds of speech are compared (long dictation adds nothing). */
    static final int MAX_SPEECH_SAMPLES = 8 * SpeechFrames.RATE;

    private static volatile String lastDecision = "none yet";

    public static boolean isEnrolled(Context context) {
        return VoiceProfile.load(context) != null;
    }

    /** Switched on, voice learned and model present. Otherwise it behaves as off. */
    public static boolean isActive(Context context) {
        return ConfigManager.isVoiceLock(context) && isEnrolled(context) && SpeakerModel.isReady(context);
    }

    /** Loads the model in the background when voice lock is in use, so the first check is quick. */
    public static void preloadIfActive(Context context) {
        if (isActive(context)) SpeakerModel.preload(context);
    }

    /** A clip compared with the owner's voice. */
    public static final class Check {
        /** Cosine similarity with the owner's average voice print (what is decided on). */
        public final float score;
        /** Similarity with the closest single enrolment phrase (logged only). */
        public final float closest;
        public final float required;
        public final float speechSeconds;
        public final boolean owner;

        Check(float score, float closest, float required, float speechSeconds) {
            this.score = score;
            this.closest = closest;
            this.required = required;
            this.speechSeconds = speechSeconds;
            this.owner = score >= required;
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "score %.3f (closest phrase %.3f, needs %.3f, %.1f s of speech)",
                    score, closest, required, speechSeconds);
        }
    }

    /**
     * Compares 16 kHz mono audio with the owner's voice. Null when it can't be checked (nothing
     * learned, no speech in the clip, or the model can't run). Blocking: background thread only.
     */
    public static Check check(Context context, short[] pcm) {
        VoiceProfile profile = VoiceProfile.load(context);
        if (profile == null || pcm == null || pcm.length == 0) return null;
        short[] speech = SpeechFrames.tail(SpeechFrames.speech(pcm, pcm.length), MAX_SPEECH_SAMPLES);
        float seconds = SpeechFrames.seconds(speech.length);
        if (seconds < MIN_SPEECH_SECONDS) {
            Log.i(TAG, String.format(Locale.ROOT, "Only %.1f s of speech stands out from the noise: not checked", seconds));
            return null;
        }
        float[] print = SpeakerModel.embed(context, speech);
        if (print == null) return null;
        return new Check(VoiceMath.cosine(print, profile.average), VoiceMath.best(print, profile.prints),
                VoiceMath.required(profile.threshold, seconds), seconds);
    }

    /**
     * Whether Jarvis may act on what was said in this clip: true for the owner, and also whenever
     * voice lock isn't active or the clip can't be checked (the owner is never locked out).
     * Logs the decision with its score. Blocking: background thread only.
     *
     * @param what what the clip is, for the log ("Wake word", "Speech")
     */
    public static boolean allows(Context context, short[] pcm, String what) {
        if (!isActive(context)) return true;
        long start = SystemClock.elapsedRealtime();
        Check check;
        try {
            check = check(context, pcm);
        } catch (RuntimeException e) { // never lock the owner out over a failed check
            Log.e(TAG, what + " allowed: the check failed", e);
            return true;
        }
        long ms = SystemClock.elapsedRealtime() - start;
        if (check == null) {
            lastDecision = what + " allowed: couldn't check the voice";
            Log.w(TAG, lastDecision + " (" + ms + " ms)");
            return true;
        }
        lastDecision = what + " " + (check.owner ? "ACCEPTED" : "REJECTED") + ": " + check;
        Log.i(TAG, lastDecision + ", " + ms + " ms");
        return check.owner;
    }

    /** {@link #allows} off the main thread; {@code result} runs on the main thread. */
    public static void allowsAsync(Context context, short[] pcm, String what, Consumer<Boolean> result) {
        Context app = context.getApplicationContext();
        SpeakerModel.WORKER.execute(() -> {
            boolean ok;
            try {
                ok = allows(app, pcm, what);
            } catch (RuntimeException e) {
                Log.e(TAG, what + " allowed: the check failed", e);
                ok = true;
            }
            boolean allowed = ok;
            MainThread.get().post(() -> result.accept(allowed));
        });
    }

    /** At least a second of speech in the clip (Jarvis's microphone heard someone talk). */
    public static boolean hasSpeech(short[] pcm) {
        return pcm != null && SpeechFrames.seconds(SpeechFrames.speech(pcm, pcm.length).length) >= 1.0f;
    }

    /**
     * Digital silence: Android gave Jarvis's microphone nothing because another app (the recogniser
     * with its own microphone) had it. Such a clip says nothing about who spoke.
     */
    public static boolean isMuted(short[] pcm) {
        if (pcm == null) return true;
        for (short s : pcm) if (s > 8 || s < -8) return false;
        return true;
    }

    /**
     * QA (debug hook "voice verify"): records {@code millis} of the microphone, then logs and returns
     * how the speech compares with the owner's voice, whether or not voice lock is on. Blocking:
     * background thread only, with Jarvis's own listening paused.
     */
    public static String verifyFromMic(Context context, long millis) {
        if (!isEnrolled(context)) return "verify: no voice learned";
        if (!SpeakerModel.isReady(context)) return "verify: model missing";
        short[] pcm = VoiceRecorder.record(context, millis);
        if (pcm == null) return "verify: microphone unavailable";
        if (com.example.voiceassistant.BuildConfig.DEBUG) saveForQa(context, pcm);
        Check check = check(context, pcm);
        String line = check == null ? "verify: couldn't check" : "verify " + (check.owner ? "OWNER" : "OTHER") + ": " + check;
        Log.i(TAG, line);
        return line;
    }

    /**
     * QA (debug hook "voice file:A[,B]"): 16 kHz mono 16-bit WAV files in files/voiceid/qa. One file:
     * how it compares with the owner's voice. Two files: how alike their voices are. Blocking.
     */
    public static String qaFiles(Context context, String names) {
        String[] parts = names.split(",");
        short[] a = qaWav(context, parts[0]);
        if (a == null) return "file: can't read " + parts[0];
        if (parts.length == 1) {
            Check check = check(context, a);
            return "file " + parts[0] + ": " + (check == null ? "couldn't check" : (check.owner ? "OWNER " : "OTHER ") + check);
        }
        short[] b = qaWav(context, parts[1]);
        if (b == null) return "file: can't read " + parts[1];
        float[] pa = SpeakerModel.embed(context, SpeechFrames.speech(a, a.length));
        float[] pb = SpeakerModel.embed(context, SpeechFrames.speech(b, b.length));
        if (pa == null || pb == null) return "file: no voice print";
        return String.format(Locale.ROOT, "files %s vs %s: similarity %.3f", parts[0], parts[1], VoiceMath.cosine(pa, pb));
    }

    private static short[] qaWav(Context context, String name) {
        java.io.File f = new java.io.File(SpeakerModel.dir(context), "qa/" + new java.io.File(name.trim()).getName());
        try {
            byte[] bytes = java.nio.file.Files.readAllBytes(f.toPath());
            int data = 12; // find the "data" chunk of the WAV
            while (data + 8 <= bytes.length && !new String(bytes, data, 4, java.nio.charset.StandardCharsets.US_ASCII).equals("data")) {
                int size = (bytes[data + 4] & 0xff) | (bytes[data + 5] & 0xff) << 8 | (bytes[data + 6] & 0xff) << 16 | (bytes[data + 7] & 0xff) << 24;
                data += 8 + size;
            }
            data += 8;
            short[] pcm = new short[Math.max(0, (bytes.length - data) / 2)];
            for (int i = 0; i < pcm.length; i++) pcm[i] = (short) ((bytes[data + 2 * i] & 0xff) | bytes[data + 2 * i + 1] << 8);
            return pcm;
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** Debug builds: keeps the last "voice verify" recording (files/voiceid/verify.pcm, 16 kHz mono) for QA. */
    private static void saveForQa(Context context, short[] pcm) {
        byte[] bytes = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) {
            bytes[2 * i] = (byte) pcm[i];
            bytes[2 * i + 1] = (byte) (pcm[i] >> 8);
        }
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(SpeakerModel.dir(context), "verify.pcm"))) {
            out.write(bytes);
        } catch (java.io.IOException e) {
            Log.w(TAG, "Couldn't keep the QA recording: " + e.getMessage());
        }
    }

    /** One line for Settings and the debug hook. */
    public static String describe(Context context) {
        VoiceProfile p = VoiceProfile.load(context);
        return "voice lock " + (ConfigManager.isVoiceLock(context) ? "ON" : "off")
                + ", active " + isActive(context)
                + ", voice " + (p == null ? "not learned" : "learned (" + p + ")")
                + ", model " + (SpeakerModel.isReady(context) ? "ready" : SpeakerModel.isDownloading() ? "downloading"
                : SpeakerModel.isBroken() ? "FAILED to load" : "missing")
                + ", conversation check " + AudioTap.state(context)
                + ", last decision: " + lastDecision;
    }
}
