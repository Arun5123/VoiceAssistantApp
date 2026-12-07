package com.example.voiceassistant.features.voicenote;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.wishes.People;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Jarvis's own voice, saved to a file: TextToSpeech.synthesizeToFile with a warm, unhurried
 * setting (a Tamil voice for Tamil text, an on-device voice when there is one), then AAC .m4a when
 * the phone can encode it. Files go to cache/voice_messages (the FileProvider's shared folder).
 */
public final class JarvisVoice {
    private JarvisVoice() {}

    private static final String TAG = "JarvisVoice";
    static final String DIR = "voice_messages";
    private static final float RATE = 0.92f;
    private static final float PITCH = 1.0f;
    private static final long TIMEOUT_MS = 45_000;

    /** A finished clip, or null file on failure. */
    public interface Done {
        void onDone(File file, int seconds);
    }

    /** Makes the clip; {@code done} runs once on the main thread. Call on the main thread. */
    public static void synthesize(Context context, String text, boolean tamil, Done done) {
        Context app = context.getApplicationContext();
        String lang = tamil ? "ta" : "en";
        if (com.example.voiceassistant.features.tts.NeuralTtsEngine.canSpeak(app, lang)) {
            People.WORK.execute(() -> {
                File dir = new File(app.getCacheDir(), DIR);
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File wav = new File(dir, "jarvis_note_" + System.currentTimeMillis() + ".wav");
                float rate = com.example.voiceassistant.features.voicetone.VoiceTone.effectiveRate(RATE,
                        com.example.voiceassistant.features.voicetone.VoiceTones.tone(app));
                boolean ok = com.example.voiceassistant.features.tts.NeuralTtsEngine.synthesizeToWav(app, text, lang, rate, wav);
                if (ok) {
                    int seconds = seconds(wav);
                    File m4a = seconds > 0 ? AudioEncoder.toM4a(wav) : null;
                    File result = wav;
                    if (m4a != null) {
                        //noinspection ResultOfMethodCallIgnored
                        wav.delete();
                        result = m4a;
                    }
                    File shared = seconds > 0 ? result : null;
                    if (shared == null) //noinspection ResultOfMethodCallIgnored
                        wav.delete();
                    if (shared != null) {
                        MainThread.get().post(() -> done.onDone(shared, seconds));
                        return;
                    }
                }
                //noinspection ResultOfMethodCallIgnored
                wav.delete();
                MainThread.get().post(() -> synthesizeWithSystemTts(app, text, tamil, done));
            });
            return;
        }
        synthesizeWithSystemTts(app, text, tamil, done);
    }

    private static void synthesizeWithSystemTts(Context app, String text, boolean tamil, Done done) {
        AtomicBoolean finished = new AtomicBoolean();
        TextToSpeech[] holder = new TextToSpeech[1];
        Runnable fail = () -> finish(finished, holder, done, null, 0);
        MainThread.get().postDelayed(fail, TIMEOUT_MS);
        holder[0] = new TextToSpeech(app, status -> {
            if (status != TextToSpeech.SUCCESS) {
                fail.run();
                return;
            }
            TextToSpeech tts = holder[0];
            try {
                setVoice(tts, tamil);
                // Batch 14 voicetone: the owner's tone / male-female choice (offline voices), on top of this warm base.
                com.example.voiceassistant.features.voicetone.VoiceTones.apply(app, tts,
                        tamil ? new Locale("ta", "IN") : new Locale("en", "IN"));
                tts.setSpeechRate(com.example.voiceassistant.features.voicetone.VoiceTone.effectiveRate(RATE,
                        com.example.voiceassistant.features.voicetone.VoiceTones.tone(app)));
                File dir = new File(app.getCacheDir(), DIR);
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File wav = new File(dir, "jarvis_note_" + System.currentTimeMillis() + ".wav");
                String id = "jarvis-note";
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String utteranceId) {}

                    @Override
                    public void onDone(String utteranceId) {
                        People.WORK.execute(() -> {
                            int seconds = seconds(wav);
                            File m4a = seconds > 0 ? AudioEncoder.toM4a(wav) : null;
                            File result = wav;
                            if (m4a != null) {
                                //noinspection ResultOfMethodCallIgnored
                                wav.delete();
                                result = m4a;
                            }
                            File shared = seconds > 0 ? result : null;
                            if (shared == null) {
                                //noinspection ResultOfMethodCallIgnored
                                wav.delete();
                            }
                            MainThread.get().post(() -> finish(finished, holder, done, shared, seconds));
                        });
                    }

                    @Override
                    public void onError(String utteranceId) {
                        //noinspection ResultOfMethodCallIgnored
                        wav.delete();
                        MainThread.get().post(fail);
                    }
                });
                Bundle params = new Bundle();
                params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f);
                if (tts.synthesizeToFile(text, params, wav, id) != TextToSpeech.SUCCESS) fail.run();
            } catch (RuntimeException e) {
                Log.e(TAG, "Synthesis failed", e);
                fail.run();
            }
        });
    }

    private static void finish(AtomicBoolean finished, TextToSpeech[] holder, Done done, File file, int seconds) {
        if (!finished.compareAndSet(false, true)) {
            // Too late (the timeout already answered): don't leave the clip behind.
            if (file != null) //noinspection ResultOfMethodCallIgnored
                file.delete();
            return;
        }
        try {
            if (holder[0] != null) holder[0].shutdown();
        } catch (RuntimeException ignored) {
            // engine already gone
        }
        done.onDone(file, seconds);
    }

    /** A Tamil (or Indian English) voice, preferring on-device, installed and high quality. */
    private static void setVoice(TextToSpeech tts, boolean tamil) {
        Locale want = tamil ? new Locale("ta", "IN") : new Locale("en", "IN");
        Locale fallback = tamil ? new Locale("ta") : Locale.US;
        Locale use = tts.isLanguageAvailable(want) >= TextToSpeech.LANG_AVAILABLE ? want
                : tts.isLanguageAvailable(fallback) >= TextToSpeech.LANG_AVAILABLE ? fallback : Locale.US;
        tts.setLanguage(use);
        Voice best = null;
        try {
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return;
            for (Voice v : voices) {
                if (!v.getLocale().getLanguage().equals(use.getLanguage())) continue;
                if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (best == null || score(v, use) > score(best, use)) best = v;
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Voice list unavailable", e);
        }
        if (best != null) tts.setVoice(best);
    }

    private static int score(Voice v, Locale want) {
        int s = v.getQuality();
        if (!v.isNetworkConnectionRequired()) s += 1000; // on the phone; nothing leaves it
        if (want.getCountry().equals(v.getLocale().getCountry())) s += 200;
        return s;
    }

    private static int seconds(File wav) {
        byte[] head = new byte[4096];
        try (InputStream in = new FileInputStream(wav)) {
            int n = 0;
            while (n < head.length) {
                int r = in.read(head, n, head.length - n);
                if (r < 0) break;
                n += r;
            }
            WavInfo info = WavInfo.parse(head, n, wav.length());
            return info == null ? (wav.length() > 1000 ? 1 : 0) : info.seconds();
        } catch (IOException e) {
            return 0;
        }
    }
}
