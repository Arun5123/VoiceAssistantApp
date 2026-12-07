package com.example.voiceassistant.features.hud;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/** The words on the status line above the mic: the real stage Jarvis is in, from the listening state plus an optional hint. */
public final class HudStage {
    private HudStage() {}

    public enum Hint { NONE, ROUTING, WEB }

    private static volatile Hint hint = Hint.NONE;
    private static volatile long hintAt;
    private static final long HINT_MS = 20_000L;

    /** Called where the speech processor starts routing a command and where the web is fetched; cleared when a reply is spoken. */
    public static void hint(Hint h) {
        hint = h == null ? Hint.NONE : h;
        hintAt = System.currentTimeMillis();
    }

    public static Hint currentHint() {
        return System.currentTimeMillis() - hintAt > HINT_MS ? Hint.NONE : hint;
    }

    /** "LISTENING... | say Hey Jarvis": a bright upper-case first part, then a quieter detail. */
    public static String[] lines(S state, Hint h, String wakeWord, boolean tamil) {
        String w = wakeWord == null || wakeWord.trim().isEmpty() ? "Hey Jarvis" : wakeWord.trim();
        if (state == null) state = S.IDLE;
        switch (state) {
            case LISTENING:
                return new String[]{tamil ? "கேட்கிறேன்…" : "LISTENING…", tamil ? "பேசுங்கள்" : "go ahead"};
            case THINKING:
                if (h == Hint.WEB) return new String[]{tamil ? "இணையத்தில் தேடுகிறேன்…" : "FETCHING WEB…", tamil ? "பதில் தேடல்" : "looking up an answer"};
                if (h == Hint.ROUTING) return new String[]{tamil ? "கோரிக்கையை புரிந்துகொள்கிறேன்…" : "PROCESSING INTENT…", tamil ? "வழிசெலுத்தல்" : "routing"};
                return new String[]{tamil ? "யோசிக்கிறேன்…" : "THINKING…", tamil ? "ஒரு நொடி" : "one moment"};
            case SPEAKING:
                return new String[]{tamil ? "பேசுகிறேன்" : "SPEAKING", tamil ? "நிறுத்த தட்டவும்" : "tap to interrupt"};
            case PAUSED:
                return new String[]{tamil ? "மைக் நிறுத்தம்" : "MIC PAUSED", tamil ? "மீண்டும் தொடங்க தட்டவும்" : "tap to resume"};
            case ERROR:
                return new String[]{tamil ? "மைக் பிழை" : "MIC PROBLEM", tamil ? "அமைப்புகளை பாருங்கள்" : "check settings"};
            case WAKE_WORD_STANDBY:
                return new String[]{tamil ? "தயார்" : "STANDBY", (tamil ? "சொல்லுங்கள்: " : "say ") + w};
            default:
                return new String[]{tamil ? "தயார்" : "READY", tamil ? "தட்டி பேசுங்கள்" : "tap the mic to talk"};
        }
    }

    /** VAD: ACTIVE only while listening with the level above the floor. */
    public static boolean vadActive(S state, float level) {
        return state == S.LISTENING && level > 0.05f;
    }

    public static String header(String version, boolean online, long latencyMs, S state, float level) {
        return "JARVIS v" + (version == null || version.isEmpty() ? "?" : version) + " // " + (online ? "ONLINE" : "OFFLINE")
                + "\nLATENCY: " + HudLatency.format(latencyMs)
                + "\nVAD: " + (vadActive(state, level) ? "ACTIVE" : "IDLE");
    }
}
