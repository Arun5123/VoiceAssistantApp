package com.example.voiceassistant.features.wakeword;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.WakeWordEngine;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Train my wake word": the owner says "Hey Jarvis" three times and then stays quiet, and the
 * on-phone wake word's trigger level is set between their voice and the room's noise. "Reset my
 * wake word" goes back to the default.
 */
public class WakeTrainingFeature implements Feature {
    private static final Pattern TRAIN = Pattern.compile(
            "\\b(?:train|tune|teach|calibrate|set up)\\b.*\\b(?:wake ?word|hey jarvis|my voice)\\b|\\blearn my voice\\b");
    private static final Pattern RESET = Pattern.compile("\\b(?:reset|default)\\b.*\\bwake ?word\\b");
    private static final int ROUNDS = 3;
    /** The engine needs about 2 s of audio before it scores; the beep comes after that. */
    private static final long WARM_UP_MS = 2200;
    private static final long ROUND_MS = 5500;
    private static final long NOISE_MS = 7000;

    @Override
    public String id() {
        return "wakeword";
    }

    @Override
    public boolean matches(String command) {
        return TRAIN.matcher(command).find() || RESET.matcher(command).find();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        if (RESET.matcher(command).find()) {
            WakeWordEngine.setThreshold(ctx, -1f);
            c.reply(c.t("வேக் வேர்டு இயல்பு நிலைக்குத் திரும்பியது.", "Done, the wake word is back to its default sensitivity."));
            return;
        }
        if (!WakeWordEngine.isAvailable(ctx)) {
            c.reply(c.t("ஆஃப்லைன் வேக் வேர்டு இந்த பதிப்பில் இல்லை.", "The offline wake word isn't available in this version."));
            return;
        }
        c.ask(c.t("சரி! பீப் ஒலி கேட்டதும் 'ஹே ஜார்விஸ்' என்று மூன்று முறை சொல்லுங்கள், வழக்கம் போல. தயாரா?",
                "Let's tune the wake word to your voice. After each beep, say 'Hey Jarvis' the way you normally would. "
                        + "We'll do it three times, then you stay quiet for a few seconds. Ready?"), reply -> {
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, பிறகு செய்யலாம்.", "Okay, we can do it later."));
                return true;
            }
            if (!c.isYes(reply) && !reply.toLowerCase(Locale.ROOT).contains("ready")) return false;
            round(c, ctx, new ArrayList<>());
            return true;
        });
    }

    private void round(Conversation c, Context ctx, List<Float> voice) {
        int n = voice.size() + 1;
        c.progress(c.t(n + " ஆம் முறை...", n == 1 ? "First one, wait for the beep..." : n == 2 ? "Second time..." : "Last time..."), () -> {
            WakeWordEngine engine = new WakeWordEngine(ctx);
            boolean started = engine.measure(ROUND_MS, score -> {
                if (score < 0) {
                    c.reply(c.t("மைக்ரோஃபோனைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open the microphone."));
                    return;
                }
                android.util.Log.i("WakeTraining", "Round " + (voice.size() + 1) + " score " + score);
                voice.add(score);
                if (voice.size() < ROUNDS) round(c, ctx, voice);
                else noise(c, ctx, voice);
            });
            if (!started) {
                c.reply(c.t("மைக்ரோஃபோனைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open the microphone."));
                return;
            }
            MainThread.get().postDelayed(() -> {
                android.util.Log.i("WakeTraining", "Beep");
                beep();
            }, WARM_UP_MS);
        });
    }

    private void noise(Conversation c, Context ctx, List<Float> voice) {
        c.progress(c.t("இப்போது சில வினாடிகள் அமைதியாக இருங்கள்.", "Great. Now please stay quiet for a few seconds."), () -> {
            WakeWordEngine engine = new WakeWordEngine(ctx);
            engine.measure(NOISE_MS, noise -> {
                android.util.Log.i("WakeTraining", "Noise score " + noise);
                float t = WakeTraining.threshold(voice, Math.max(0f, noise));
                if (t < 0) {
                    c.reply(c.t("'ஹே ஜார்விஸ்' தெளிவாகக் கேட்கவில்லை. போனுக்கு அருகில் இருந்து மீண்டும் முயலுங்கள்.",
                            "I couldn't hear 'Hey Jarvis' clearly. Let's try again later, a bit closer to the phone."));
                    return;
                }
                WakeWordEngine.setThreshold(ctx, t);
                c.reply(c.t("முடிந்தது! இனி உங்கள் குரலுக்கு ஏற்ப கேட்பேன்.",
                        "Done! I've tuned the wake word to your voice. 'Reset my wake word' undoes it."));
            });
        });
    }

    private static void beep() {
        try {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 200);
            MainThread.get().postDelayed(tone::release, 400);
        } catch (RuntimeException ignored) {
            // no beep, still works
        }
    }
}
