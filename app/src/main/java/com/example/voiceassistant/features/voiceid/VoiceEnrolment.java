package com.example.voiceassistant.features.voiceid;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Learn my voice": after a beep, the owner reads four short sentences (each starts with "Hey
 * Jarvis", so the wake word is in the profile). A voice print of each is kept on the phone, with
 * their average and an accept level picked from how alike they are. Jarvis's own listening is off
 * meanwhile (progress), so only the microphone recording here hears the owner.
 */
final class VoiceEnrolment {
    private static final String TAG = "VoiceLock";
    static final int PHRASES = 4;
    private static final long RECORD_MS = 4500;
    /** The beep has finished (and its echo died down) before recording starts. */
    private static final long AFTER_BEEP_MS = 300;
    /** A phrase needs at least this much speech to make a good voice print. */
    static final float MIN_SPEECH_SECONDS = 1.2f;
    private static final int RETRIES = 2;

    private static final String[] EN = {
            "Hey Jarvis, what's the weather like today?",
            "Hey Jarvis, remind me to call my mother this evening.",
            "Hey Jarvis, play some music and turn up the volume.",
            "Hey Jarvis, read my messages and tell me the news.",
    };
    private static final String[] TA = {
            "ஹே ஜார்விஸ், இன்னைக்கு வானிலை எப்படி இருக்கு?",
            "ஹே ஜார்விஸ், சாயங்காலம் அம்மாவுக்கு போன் பண்ண நினைவூட்டு.",
            "ஹே ஜார்விஸ், கொஞ்சம் பாட்டு போடு, சத்தத்தை கூட்டு.",
            "ஹே ஜார்விஸ், என் மெசேஜ்களைப் படி, செய்திகளைச் சொல்லு.",
    };

    private final Conversation c;
    private final Context context;
    private final List<float[]> prints = new ArrayList<>();
    private int retries;
    /** The phrase being said again after the agreement check, or -1. */
    private int redo = -1;
    private boolean redone;

    private VoiceEnrolment(Conversation c) {
        this.c = c;
        this.context = c.context().getApplicationContext();
    }

    /** Explains, asks whether the owner is ready, then records the phrases. The model must be ready. */
    static void start(Conversation c) {
        boolean again = VoiceLock.isEnrolled(c.context());
        c.ask(c.t((again ? "உங்கள் குரலை மீண்டும் கற்றுக்கொள்கிறேன். " : "உங்கள் குரலைக் கற்றுக்கொள்கிறேன், அப்போது உங்களுக்கு மட்டும் பதில் சொல்வேன். ")
                        + "ஒவ்வொரு பீப் ஒலிக்குப் பிறகும் நான் சொல்லும் வாக்கியத்தைச் சொல்லுங்கள், நான்கு முறை. அமைதியான இடத்தில் இருக்கிறீர்களா? தயாரா?",
                (again ? "Let's learn your voice again. " : "I'll learn your voice, so I can respond only to you. ")
                        + "After each beep, say the sentence I give you, in your normal voice. "
                        + "There are four, about twenty seconds in all. Somewhere quiet is best. Ready?"), reply -> {
            if (c.isNo(reply) || reply.toLowerCase(Locale.ROOT).contains("later")) {
                c.reply(c.t("சரி, பிறகு 'என் குரலைக் கற்றுக்கொள்' என்று சொல்லுங்கள்.",
                        "Okay. Say \"learn my voice\" whenever you're ready."));
                return true;
            }
            if (!c.isYes(reply) && !reply.toLowerCase(Locale.ROOT).matches(".*\\b(?:ready|go|start|let's go|lets go|do it)\\b.*")) {
                return false;
            }
            new VoiceEnrolment(c).next("");
            return true;
        });
    }

    private void next(String preface) {
        int i = redo >= 0 ? redo : prints.size();
        String first = i == 0 && retries == 0 && redo < 0 ? c.t("முதல் வாக்கியம். ", "Here's the first one. ") : "";
        String phrase = c.tamil() ? TA[i] : EN[i];
        c.progress(preface + first + c.t("பீப் ஒலிக்குப் பிறகு சொல்லுங்கள்: ", "After the beep, say: ") + phrase, () -> record(i));
    }

    private void record(int i) {
        beep();
        Log.i(TAG, "Enrolment phrase " + (i + 1) + ": beep, recording " + RECORD_MS + " ms");
        new Thread(() -> {
            try {
                Thread.sleep(AFTER_BEEP_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            short[] pcm = VoiceRecorder.record(context, RECORD_MS);
            float seconds = 0;
            float[] print = null;
            if (pcm != null) {
                short[] speech = SpeechFrames.speech(pcm, pcm.length);
                seconds = SpeechFrames.seconds(speech.length);
                if (seconds >= MIN_SPEECH_SECONDS) print = SpeakerModel.embed(context, speech);
            }
            Log.i(TAG, String.format(Locale.ROOT, "Enrolment phrase %d: %.1f s of speech%s", i + 1, seconds,
                    pcm == null ? " (microphone failed)" : print == null ? " (not usable)" : ""));
            boolean micFailed = pcm == null;
            float[] result = print;
            float heard = seconds;
            MainThread.get().post(() -> recorded(i, result, heard, micFailed));
        }, "voice-enrol").start();
    }

    private void recorded(int i, float[] print, float seconds, boolean micFailed) {
        if (micFailed) {
            c.reply(c.t("மன்னிக்கவும், மைக்ரோஃபோனைத் திறக்க முடியவில்லை.", "Sorry, I couldn't open the microphone."));
            return;
        }
        if (print == null) {
            if (retries++ < RETRIES) {
                next(seconds < 0.3f
                        ? c.t("எதுவும் கேட்கவில்லை. ", "I didn't hear anything. ")
                        : c.t("தெளிவாகக் கேட்கவில்லை, கொஞ்சம் அருகில் வந்து மீண்டும் சொல்லுங்கள். ",
                        "That was a bit short or quiet. Let's do it again, a little closer to the phone. "));
            } else {
                c.reply(c.t("உங்கள் குரல் தெளிவாகக் கேட்கவில்லை. அமைதியான இடத்தில் பிறகு முயற்சிப்போம்.",
                        "I couldn't hear you clearly enough. Let's try again later, somewhere quieter."));
            }
            return;
        }
        retries = 0;
        if (redo >= 0) {
            prints.set(redo, print);
            redo = -1;
        } else {
            prints.add(print);
        }
        if (prints.size() < PHRASES) {
            next(c.t("நன்று. ", i == 0 ? "Good. " : i == 1 ? "Great. " : "Nice. "));
            return;
        }
        float[] agreement = VoiceMath.agreement(prints);
        Log.i(TAG, "Enrolment agreement " + java.util.Arrays.toString(agreement));
        int odd = VoiceMath.outlier(prints);
        if (odd >= 0) {
            if (!redone) {
                redone = true;
                redo = odd;
                next(c.t("அந்த வாக்கியங்களில் ஒன்று மற்றவற்றைப் போல இல்லை. அதை மீண்டும் சொல்லுங்கள். ",
                        "One of those didn't sound like the others. Let's say it once more. "));
                return;
            }
            c.reply(c.t("அந்தப் பதிவுகள் ஒரே குரல் போல இல்லை. நீங்கள் மட்டும் பேசும் அமைதியான இடத்தில் பிறகு முயற்சிப்போம்.",
                    "Those recordings didn't sound like one voice. Let's try again later, somewhere quiet with only you talking."));
            return;
        }
        VoiceProfile profile = VoiceProfile.of(prints, System.currentTimeMillis());
        Log.i(TAG, "Voice learned: " + profile);
        if (!VoiceProfile.save(context, profile)) {
            c.reply(c.t("மன்னிக்கவும், உங்கள் குரலைச் சேமிக்க முடியவில்லை.", "Sorry, I couldn't save your voice on the phone."));
            return;
        }
        VoiceLock.preloadIfActive(context);
        if (ConfigManager.isVoiceLock(context)) {
            c.reply(c.t("முடிந்தது! உங்கள் குரலைக் கற்றுக்கொண்டேன். வாய்ஸ் லாக் ஆன்.",
                    "Done! I know your voice now, and voice lock is on."));
            return;
        }
        c.ask(c.t("முடிந்தது, இப்போது உங்கள் குரல் எனக்குத் தெரியும். உங்கள் குரலுக்கு மட்டும் பதில் சொல்ல வாய்ஸ் லாக்கை ஆன் செய்யட்டுமா?",
                "Done, I know your voice now. Shall I turn on voice lock, so I respond only to you?"), reply -> {
            if (c.isYes(reply)) {
                ConfigManager.setVoiceLock(context, true);
                VoiceLock.preloadIfActive(context);
                c.reply(VoiceIdFeature.lockOnText(c));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி. வேண்டும்போது 'வாய்ஸ் லாக்கை ஆன் செய்' என்று சொல்லுங்கள்.",
                        "Okay. Say \"turn on voice lock\" whenever you want it."));
                return true;
            }
            return false;
        });
    }

    private static void beep() {
        try {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 200);
            MainThread.get().postDelayed(tone::release, 400);
        } catch (RuntimeException ignored) {
            // no beep: the prompt already said what to do
        }
    }
}
