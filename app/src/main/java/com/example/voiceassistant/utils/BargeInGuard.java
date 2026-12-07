package com.example.voiceassistant.utils;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Rules for interrupting Jarvis while it speaks ("Hey Jarvis" over a long answer), so it doesn't
 * wake itself up: no barge-in while the reply itself says the wake word, and a higher wake-word
 * score is needed while the speaker is playing.
 */
public final class BargeInGuard {
    private BargeInGuard() {}

    /** Added to the wake-word threshold while Jarvis speaks (its own voice leaks into the microphone). */
    static final float SPEAKING_MARGIN = 0.15f;
    static final float MAX_THRESHOLD = 0.9f;

    /** "stop", "be quiet", "enough", "நிறுத்து": said right after an interruption, Jarvis just goes quiet. */
    private static final Pattern STOP_REQUEST = Pattern.compile("^(?:(?:ok|okay|please|jarvis|hey jarvis|just)\\s+)*"
            + "(?:stop|stop it|stop talking|stop that|quiet|be quiet|keep quiet|shut up|enough|that's enough|thats enough|"
            + "cancel|never ?mind|nothing|silence|நிறுத்து|போதும்|சும்மா இரு|nirutthu|niruthu|podhum|pothum)"
            + "(?:\\s+(?:please|jarvis|now|it))*$");

    /** The wake-word score needed while Jarvis is speaking. */
    public static float speakingThreshold(float base) {
        return Math.max(base, Math.min(MAX_THRESHOLD, base + SPEAKING_MARGIN));
    }

    /** The reply mentions the wake word, so listening for it over the reply would wake Jarvis itself. */
    public static boolean mentionsWakeWord(String reply, List<String> wakeWords) {
        if (reply == null) return false;
        String r = reply.toLowerCase(Locale.ROOT);
        if (r.contains("jarvis") || r.contains("ஜார்விஸ்") || r.contains("ஜார்வீஸ்")) return true;
        if (wakeWords != null) {
            for (String w : wakeWords) {
                if (w != null && !w.trim().isEmpty() && r.contains(w.trim().toLowerCase(Locale.ROOT))) return true;
            }
        }
        return false;
    }

    /** The whole utterance asks Jarvis to be quiet. */
    public static boolean isStopRequest(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase(Locale.ROOT).replaceAll("[.,!?]", "").replaceAll("\\s+", " ");
        return STOP_REQUEST.matcher(t).matches();
    }
}
