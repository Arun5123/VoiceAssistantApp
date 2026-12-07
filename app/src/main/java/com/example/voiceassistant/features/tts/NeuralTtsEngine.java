package com.example.voiceassistant.features.tts;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.example.voiceassistant.utils.AudioFocusHelper;
import com.k2fsa.sherpa.onnx.GeneratedAudio;
import com.k2fsa.sherpa.onnx.OfflineTts;
import com.k2fsa.sherpa.onnx.OfflineTtsConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig;
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Offline neural TTS engine backed by Sherpa-ONNX {@link OfflineTts}. Synthesizes PCM audio on
 * one background executor and streams through {@link AudioTrack} so interruption is immediate.
 */
public final class NeuralTtsEngine {
    private NeuralTtsEngine() {}

    private static final String TAG = "NeuralTtsEngine";
    private static final long IDLE_RELEASE_MS = 2 * 60_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final AtomicInteger GENERATION = new AtomicInteger();

    private static OfflineTts cachedTts;
    private static String cachedVoiceId;
    private static volatile AudioTrack activeTrack;
    private static final Runnable IDLE_CLOSE = NeuralTtsEngine::release;

    static {
        com.example.voiceassistant.features.perf.MemoryGuard.register(level -> release());
    }

    public interface Callback {
        void onStart();
        void onDone();
        void onError();
    }

    public static boolean canSpeak(Context ctx, String langOrTag) {
        try {
            return TtsModelStore.isEnabled(ctx) && TtsModelStore.activeVoiceFor(ctx, langOrTag) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static void speak(Context ctx, String text, String langOrTag, float speed, float volume,
                             AudioAttributes attrs, Callback cb) {
        TtsVoice voice = TtsModelStore.activeVoiceFor(ctx, langOrTag);
        if (voice == null || text == null || text.trim().isEmpty()) {
            if (cb != null) MAIN.post(cb::onError);
            return;
        }
        final int gen = GENERATION.incrementAndGet();
        final Context app = ctx.getApplicationContext();
        final float clampedSpeed = Math.max(0.5f, Math.min(2.0f, speed));
        final float clampedVol = Math.max(0.1f, Math.min(1.0f, volume));
        final AudioAttributes useAttrs = attrs != null ? attrs : AudioFocusHelper.speechAttributes(false);

        EXEC.execute(() -> {
            if (gen != GENERATION.get()) return;
            MAIN.removeCallbacks(IDLE_CLOSE);
            try {
                OfflineTts engine = obtain(app, voice);
                if (engine == null || gen != GENERATION.get()) {
                    if (cb != null) MAIN.post(cb::onError);
                    return;
                }
                GeneratedAudio audio = engine.generate(text, 0, clampedSpeed);
                if (audio == null || audio.getSamples() == null || audio.getSamples().length == 0
                        || gen != GENERATION.get()) {
                    if (cb != null) MAIN.post(gen != GENERATION.get() ? cb::onDone : cb::onError);
                    return;
                }
                if (cb != null) MAIN.post(cb::onStart);
                playSamples(audio.getSamples(), audio.getSampleRate(), clampedVol, useAttrs, gen);
                if (cb != null) MAIN.post(cb::onDone);
            } catch (Throwable t) {
                Log.e(TAG, "Neural TTS speak failed", t);
                release();
                if (cb != null) MAIN.post(cb::onError);
            } finally {
                MAIN.postDelayed(IDLE_CLOSE, IDLE_RELEASE_MS);
            }
        });
    }

    /** Synthesizes straight to a WAV file (for voice notes). Blocking; call off the main thread. */
    public static boolean synthesizeToWav(Context ctx, String text, String langOrTag, float speed, File outWav) {
        TtsVoice voice = TtsModelStore.activeVoiceFor(ctx, langOrTag);
        if (voice == null || text == null || text.trim().isEmpty() || outWav == null) return false;
        try {
            OfflineTts engine = obtain(ctx.getApplicationContext(), voice);
            if (engine == null) return false;
            GeneratedAudio audio = engine.generate(text, 0, Math.max(0.5f, Math.min(2.0f, speed)));
            return audio != null && audio.save(outWav.getAbsolutePath());
        } catch (Throwable t) {
            Log.e(TAG, "synthesizeToWav failed", t);
            return false;
        }
    }

    public static void stop() {
        GENERATION.incrementAndGet();
        AudioTrack track = activeTrack;
        if (track != null) {
            try {
                track.pause();
                track.flush();
                track.stop();
            } catch (IllegalStateException ignored) {
                // already stopped
            }
        }
    }

    public static synchronized void release() {
        MAIN.removeCallbacks(IDLE_CLOSE);
        if (cachedTts != null) {
            try {
                cachedTts.release();
            } catch (Throwable ignored) {
                // already freed
            }
            cachedTts = null;
            cachedVoiceId = null;
        }
    }

    private static synchronized OfflineTts obtain(Context app, TtsVoice voice) {
        if (cachedTts != null && voice.id.equals(cachedVoiceId)) return cachedTts;
        release();
        if (!TtsModelStore.isVoiceReady(app, voice)) return null;
        OfflineTtsVitsModelConfig vits = new OfflineTtsVitsModelConfig();
        vits.setModel(TtsModelStore.modelFile(app, voice).getAbsolutePath());
        vits.setTokens(TtsModelStore.tokensFile(app, voice).getAbsolutePath());
        if (voice.needsEspeak) {
            vits.setDataDir(TtsModelStore.espeakDir(app).getAbsolutePath());
        }
        OfflineTtsModelConfig model = new OfflineTtsModelConfig();
        model.setVits(vits);
        model.setNumThreads(2);
        model.setProvider("cpu");
        OfflineTtsConfig cfg = new OfflineTtsConfig();
        cfg.setModel(model);
        cfg.setMaxNumSentences(1);
        cachedTts = new OfflineTts(null, cfg);
        cachedVoiceId = voice.id;
        return cachedTts;
    }

    private static void playSamples(float[] samples, int sampleRate, float volume,
                                    AudioAttributes attrs, int gen) {
        short[] pcm = new short[samples.length];
        for (int i = 0; i < samples.length; i++) {
            float s = samples[i] * volume * 32767f;
            if (s > 32767f) s = 32767f;
            else if (s < -32768f) s = -32768f;
            pcm[i] = (short) s;
        }
        int minBuf = AudioTrack.getMinBufferSize(sampleRate,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        int bufBytes = Math.max(minBuf, 4096);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(new AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build())
                .setBufferSizeInBytes(bufBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build();
        activeTrack = track;
        try {
            track.play();
            int pos = 0;
            int chunk = Math.max(1024, bufBytes / 4);
            while (pos < pcm.length && gen == GENERATION.get()) {
                int len = Math.min(chunk, pcm.length - pos);
                int wrote = track.write(pcm, pos, len);
                if (wrote <= 0) break;
                pos += wrote;
            }
            if (gen == GENERATION.get()) {
                track.stop();
            }
        } catch (IllegalStateException ignored) {
            // interrupted by stop()
        } finally {
            activeTrack = null;
            try {
                track.release();
            } catch (RuntimeException ignored) {
                // ignore
            }
        }
    }
}
