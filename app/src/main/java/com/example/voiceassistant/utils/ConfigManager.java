package com.example.voiceassistant.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.easy.ReplyLanguage;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ConfigManager {
    private static final String PREFS_NAME = "VoiceAssistantPrefs";
    private static final String WAKE_WORD_KEY = "wake_word";
    private static final String ACTIVE_LISTENING_KEY = "active_listening";
    private static final String OFFLINE_WAKE_WORD_KEY = "offline_wake_word";
    private static final String BARGE_IN_KEY = "barge_in";
    private static final String HEADSET_BUTTON_KEY = "headset_button";
    private static final String BLUETOOTH_VOICE_KEY = "bluetooth_voice";
    private static final String VOICE_LOCK_KEY = "voice_lock";
    private static final String ANNOUNCE_CALLS_KEY = "announce_calls";
    private static final String LANGUAGE_KEY = "stt_language";
    private static final String CONFIRM_ACTIONS_KEY = "confirm_actions";
    private static final String CONFIRM_SMART_MATCH_KEY = "confirm_smart_match";
    private static final String MIN_SIMILARITY_KEY = "min_similarity";
    private static final String START_ON_BOOT_KEY = "start_on_boot";
    private static final String FLOATING_WIDGET_KEY = "floating_widget";
    private static final String ASSISTANT_ENABLED_KEY = "assistant_enabled";
    private static final String HOME_CITY_KEY = "home_city";
    private static final String REPLY_LANGUAGE_KEY = "reply_language";
    /** Batch 17: who set the reply language ("owner", "simple" or absent) and what it was before simple mode set it. */
    private static final String REPLY_SOURCE_KEY = "reply_language_source";
    private static final String REPLY_BEFORE_KEY = "reply_language_before_simple";
    private static final String TTS_PITCH_KEY = "tts_pitch";
    private static final String TTS_RATE_KEY = "tts_rate";
    private static final String TTS_VOICE_KEY = "tts_voice";
    private static final String ANNOUNCE_KEY = "announce_notifications";
    private static final String DAILY_GREETINGS_KEY = "daily_greetings";
    private static final String LANGUAGE_MIGRATED_KEY = "language_migrated_v3";
    private static final String OWNER_NAME_KEY = "owner_name";
    private static final String CALL_ASSISTANT_KEY = "call_assistant";
    private static final String CALL_DELAY_KEY = "call_assistant_delay";
    private static final String LAST_OPENED_KEY = "last_opened";
    private static final String DEFAULT_WAKE_WORD = "jarvis|ஜார்விஸ்|KA JIVA|கா ஜீவா|vanakkam|வணக்கம்";
    // Recognise Indian English by default (Tamil is allowed as a second language); Tamil-script
    // results are translated to English before anything else happens.
    private static final String DEFAULT_LANGUAGE = "en-IN";

    public static final String[] SUPPORTED_LANGUAGES = {"ta-IN", "en-IN", "en-US"};

    private static SharedPreferences prefs(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (!p.getBoolean(LANGUAGE_MIGRATED_KEY, false)) {
            // Older versions recognised Tamil only, which turned English speech into Tamil script.
            p.edit().putString(LANGUAGE_KEY, DEFAULT_LANGUAGE).putBoolean(LANGUAGE_MIGRATED_KEY, true).apply();
        }
        return p;
    }

    public static void saveWakeWord(Context context, String wakeWord) {
        prefs(context).edit().putString(WAKE_WORD_KEY, wakeWord).apply();
    }

    public static String getWakeWord(Context context) {
        return prefs(context).getString(WAKE_WORD_KEY, DEFAULT_WAKE_WORD);
    }

    /** Wake words split on "|", trimmed, lower-cased, empty entries dropped. */
    public static List<String> getWakeWords(Context context) {
        List<String> words = new ArrayList<>();
        for (String w : getWakeWord(context).split("\\|")) {
            String trimmed = w.trim().toLowerCase(Locale.ROOT);
            if (!trimmed.isEmpty()) words.add(trimmed);
        }
        return words;
    }

    public static void setActiveListening(Context context, boolean active) {
        prefs(context).edit().putBoolean(ACTIVE_LISTENING_KEY, active).apply();
    }

    public static boolean isActiveListening(Context context) {
        return prefs(context).getBoolean(ACTIVE_LISTENING_KEY, true);
    }

    /** "Ravi is calling. Shall I answer?" while the phone rings. */
    public static boolean isAnnounceCalls(Context context) {
        return prefs(context).getBoolean(ANNOUNCE_CALLS_KEY, true);
    }

    public static void setAnnounceCalls(Context context, boolean on) {
        prefs(context).edit().putBoolean(ANNOUNCE_CALLS_KEY, on).apply();
    }

    /** "Hey Jarvis" heard by the on-phone wake-word model instead of the speech recogniser running nonstop. */
    public static boolean isOfflineWakeWord(Context context) {
        return prefs(context).getBoolean(OFFLINE_WAKE_WORD_KEY, true);
    }

    public static void setOfflineWakeWord(Context context, boolean on) {
        prefs(context).edit().putBoolean(OFFLINE_WAKE_WORD_KEY, on).apply();
    }

    /** "Hey Jarvis" while Jarvis is talking stops it and listens (needs the battery-saving wake word). */
    public static boolean isBargeIn(Context context) {
        return prefs(context).getBoolean(BARGE_IN_KEY, true);
    }

    public static void setBargeIn(Context context, boolean on) {
        prefs(context).edit().putBoolean(BARGE_IN_KEY, on).apply();
    }

    /** A headset/Bluetooth button press stops Jarvis talking, or starts a conversation. */
    public static boolean isHeadsetButton(Context context) {
        return prefs(context).getBoolean(HEADSET_BUTTON_KEY, true);
    }

    public static void setHeadsetButton(Context context, boolean on) {
        prefs(context).edit().putBoolean(HEADSET_BUTTON_KEY, on).apply();
    }

    /** Conversations use a connected Bluetooth headset's microphone and speaker. */
    public static boolean isBluetoothVoice(Context context) {
        return prefs(context).getBoolean(BLUETOOTH_VOICE_KEY, true);
    }

    public static void setBluetoothVoice(Context context, boolean on) {
        prefs(context).edit().putBoolean(BLUETOOTH_VOICE_KEY, on).apply();
    }

    /**
     * "Respond only to my voice": the wake word (and, where the recogniser allows, everything said in
     * a conversation) must match the owner's learned voice. It behaves as off until the voice is learned.
     */
    public static boolean isVoiceLock(Context context) {
        return prefs(context).getBoolean(VOICE_LOCK_KEY, false);
    }

    public static void setVoiceLock(Context context, boolean on) {
        prefs(context).edit().putBoolean(VOICE_LOCK_KEY, on).apply();
    }

    public static void setSttLanguage(Context context, String language) {
        prefs(context).edit().putString(LANGUAGE_KEY, language).apply();
    }

    public static String getSttLanguage(Context context) {
        return prefs(context).getString(LANGUAGE_KEY, DEFAULT_LANGUAGE);
    }

    /** Replies are in English unless the user asked for Tamil ("speak in Tamil"). */
    public static boolean isTamilReplies(Context context) {
        return "ta".equals(prefs(context).getString(REPLY_LANGUAGE_KEY, "en"));
    }

    /**
     * The owner set the reply language from a screen (Settings saves every field on each save): only a real change is
     * recorded as his choice, so a save does not lock in the Tamil that simple mode turned on.
     */
    public static void setTamilReplies(Context context, boolean tamil) {
        setReplyLanguage(context, ReplyLanguage.owner(replyLanguage(context), tamil, false));
    }

    /** The owner said it ("reply in English", "speak in Tamil"): always his choice, kept when simple mode goes on or off. */
    public static void chooseTamilReplies(Context context, boolean tamil) {
        setReplyLanguage(context, ReplyLanguage.owner(replyLanguage(context), tamil, true));
    }

    /** The reply language with who set it (see {@link ReplyLanguage}). */
    public static ReplyLanguage.State replyLanguage(Context context) {
        SharedPreferences p = prefs(context);
        return new ReplyLanguage.State("ta".equals(p.getString(REPLY_LANGUAGE_KEY, "en")),
                ReplyLanguage.Source.of(p.getString(REPLY_SOURCE_KEY, "")), "ta".equals(p.getString(REPLY_BEFORE_KEY, "en")));
    }

    /** Stores a reply-language decision; the home-screen widget follows the reply language. */
    public static void setReplyLanguage(Context context, ReplyLanguage.State s) {
        if (s == null) return;
        boolean changed = s.tamil != isTamilReplies(context);
        SharedPreferences.Editor e = prefs(context).edit().putString(REPLY_LANGUAGE_KEY, s.tamil ? "ta" : "en")
                .putString(REPLY_BEFORE_KEY, s.tamilBefore ? "ta" : "en");
        if (s.source == ReplyLanguage.Source.NONE) e.remove(REPLY_SOURCE_KEY);
        else e.putString(REPLY_SOURCE_KEY, s.source.key());
        e.apply();
        if (!changed) return;
        try {
            com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context);
        } catch (RuntimeException ex) {
            // the widget is secondary; the language is saved
        }
    }

    /** Kept for callers that only need the reply language. */
    public static boolean isTamil(Context context) {
        return isTamilReplies(context);
    }

    public static float getTtsPitch(Context context) {
        return prefs(context).getFloat(TTS_PITCH_KEY, 1.0f);
    }

    public static void setTtsPitch(Context context, float pitch) {
        prefs(context).edit().putFloat(TTS_PITCH_KEY, Math.max(0.5f, Math.min(2.0f, pitch))).apply();
    }

    public static float getTtsRate(Context context) {
        return prefs(context).getFloat(TTS_RATE_KEY, 1.0f);
    }

    public static void setTtsRate(Context context, float rate) {
        prefs(context).edit().putFloat(TTS_RATE_KEY, Math.max(0.5f, Math.min(2.0f, rate))).apply();
    }

    /** Name of the chosen TTS voice, or "" for the engine default. */
    public static String getTtsVoice(Context context) {
        return prefs(context).getString(TTS_VOICE_KEY, "");
    }

    public static void setTtsVoice(Context context, String voiceName) {
        prefs(context).edit().putString(TTS_VOICE_KEY, voiceName == null ? "" : voiceName).apply();
    }

    /** The user's name, used in the call assistant's text-back and on the home screen. */
    public static String getOwnerName(Context context) {
        return prefs(context).getString(OWNER_NAME_KEY, "");
    }

    public static void setOwnerName(Context context, String name) {
        prefs(context).edit().putString(OWNER_NAME_KEY, name == null ? "" : name.trim()).apply();
    }

    public static boolean isCallAssistantEnabled(Context context) {
        return prefs(context).getBoolean(CALL_ASSISTANT_KEY, false);
    }

    public static void setCallAssistantEnabled(Context context, boolean on) {
        prefs(context).edit().putBoolean(CALL_ASSISTANT_KEY, on).apply();
    }

    /** Seconds an unanswered call rings before the assistant declines it and texts the caller. */
    public static int getCallAssistantDelaySeconds(Context context) {
        return prefs(context).getInt(CALL_DELAY_KEY, 25);
    }

    public static void setCallAssistantDelaySeconds(Context context, int seconds) {
        prefs(context).edit().putInt(CALL_DELAY_KEY, Math.max(5, Math.min(120, seconds))).apply();
    }

    public static void markAppOpened(Context context) {
        prefs(context).edit().putLong(LAST_OPENED_KEY, System.currentTimeMillis()).apply();
    }

    public static long getLastOpened(Context context) {
        return prefs(context).getLong(LAST_OPENED_KEY, System.currentTimeMillis());
    }

    public static boolean isAnnounceNotifications(Context context) {
        return prefs(context).getBoolean(ANNOUNCE_KEY, true);
    }

    public static void setAnnounceNotifications(Context context, boolean on) {
        prefs(context).edit().putBoolean(ANNOUNCE_KEY, on).apply();
    }

    public static boolean isDailyGreetings(Context context) {
        return prefs(context).getBoolean(DAILY_GREETINGS_KEY, true);
    }

    public static void setDailyGreetings(Context context, boolean on) {
        prefs(context).edit().putBoolean(DAILY_GREETINGS_KEY, on).apply();
    }

    public static void setConfirmActions(Context context, boolean confirm) {
        prefs(context).edit().putBoolean(CONFIRM_ACTIONS_KEY, confirm).apply();
    }

    public static boolean isConfirmActions(Context context) {
        return prefs(context).getBoolean(CONFIRM_ACTIONS_KEY, true);
    }

    /** Ask "Did you mean ...?" before running smart-word or guessed commands (off = proceed directly). */
    public static void setConfirmSmartMatch(Context context, boolean confirm) {
        if (context != null) prefs(context).edit().putBoolean(CONFIRM_SMART_MATCH_KEY, confirm).apply();
    }

    public static boolean isConfirmSmartMatch(Context context) {
        return context == null || prefs(context).getBoolean(CONFIRM_SMART_MATCH_KEY, true);
    }

    public static float getMinSimilarity(Context context) {
        return prefs(context).getFloat(MIN_SIMILARITY_KEY, 0.65f);
    }

    public static void setStartOnBoot(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(START_ON_BOOT_KEY, enabled).apply();
    }

    public static boolean isStartOnBoot(Context context) {
        return prefs(context).getBoolean(START_ON_BOOT_KEY, false);
    }

    public static void setFloatingWidgetEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(FLOATING_WIDGET_KEY, enabled).apply();
    }

    public static boolean isFloatingWidgetEnabled(Context context) {
        return prefs(context).getBoolean(FLOATING_WIDGET_KEY, true);
    }

    /** False once the user quits the assistant; keeps it from auto-starting on boot. */
    public static void setAssistantEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(ASSISTANT_ENABLED_KEY, enabled).apply();
    }

    public static boolean isAssistantEnabled(Context context) {
        return prefs(context).getBoolean(ASSISTANT_ENABLED_KEY, true);
    }

    /** City used for weather when the phone's location isn't available. */
    public static void setHomeCity(Context context, String city) {
        prefs(context).edit().putString(HOME_CITY_KEY, city == null ? "" : city.trim()).apply();
    }

    public static String getHomeCity(Context context) {
        return prefs(context).getString(HOME_CITY_KEY, "");
    }

    public static boolean isWakeWord(Context context, String text) {
        return findWakeWord(context, text) != null;
    }

    /** The configured wake word contained in the text, or null. */
    public static String findWakeWord(Context context, String text) {
        if (text == null) return null;
        String input = text.toLowerCase(Locale.ROOT);
        for (String word : getWakeWords(context)) {
            if (input.contains(word)) return word;
        }
        return null;
    }
}
