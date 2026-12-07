package com.example.voiceassistant.features.understand;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.speech.tts.TextToSpeech;

/**
 * Is a Tamil text-to-speech voice installed? Without one, every Tamil reply is spoken by an English voice and cannot be understood.
 * Batch 12, decision 14(5): check once the voice engine is ready; when Tamil replies are on and no Tamil voice exists, say so ONCE
 * (in English: that is the only voice there is), with the exact Settings route, and never nag again. Pure decision + one small
 * Android part (a shared-preferences flag, the install-voice-data intent).
 */
public final class TamilVoiceCheck {
    private TamilVoiceCheck() {}

    private static final String PREFS = "tamil_voice_check";
    private static final String KEY_PROMPTED = "prompted";

    /** The one-time notice: only when Tamil replies are wanted, the voice is missing and the user has not been told yet. */
    public static boolean shouldPrompt(boolean tamilVoiceAvailable, boolean tamilRepliesOn, boolean alreadyPrompted) {
        return !tamilVoiceAvailable && tamilRepliesOn && !alreadyPrompted;
    }

    /** English on purpose: with no Tamil voice, the English voice is the only one that can say this. */
    public static String message() {
        return "I could not find a Tamil voice on this phone, so my Tamil answers are shown on the screen and spoken in English. "
                + "To hear me in Tamil, open Settings, General management, Language, Text to speech, and install the Tamil voice data. "
                + "Say, install Tamil voice, and I will open that screen. I will not say this again.";
    }

    /** The command that opens the voice-data installer (the user said yes). */
    public static boolean isInstallCommand(String english) {
        if (english == null) return false;
        String t = english.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z ]", " ").replaceAll("\\s+", " ").trim();
        return t.matches("(?:please )?(?:install|download|get|add) (?:the )?tamil (?:voice|tts|voice data)(?: please)?");
    }

    /** The system screen that installs voice data (may be missing on some phones; the caller catches ActivityNotFoundException). */
    public static Intent installIntent() {
        return new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /**
     * Call once from the TTS init callback (SUCCESS branch). Returns the notice to say, or null. Marks the user as told, so a
     * second call (the service restarts) is silent.
     */
    public static String afterInit(Context context, boolean tamilVoiceAvailable, boolean tamilRepliesOn) {
        try {
            SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (!shouldPrompt(tamilVoiceAvailable, tamilRepliesOn, sp.getBoolean(KEY_PROMPTED, false))) return null;
            sp.edit().putBoolean(KEY_PROMPTED, true).apply();
            return message();
        } catch (RuntimeException e) {
            return null;
        }
    }
}
