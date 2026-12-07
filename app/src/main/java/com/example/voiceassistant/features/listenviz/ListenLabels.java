package com.example.voiceassistant.features.listenviz;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/** Words and colours for each state (colour is never the only cue: each state also has its own shape and label). */
public final class ListenLabels {
    private ListenLabels() {}

    public static final int C_LISTEN = 0xFF2196F3;  // blue, circle that pulses
    public static final int C_THINK = 0xFFFF9800;   // orange, spinning arc
    public static final int C_SPEAK = 0xFF4CAF50;   // green, three bars
    public static final int C_STANDBY = 0xFF00BFA5; // teal, hollow ring with a dot
    public static final int C_PAUSED = 0xFF9E9E9E;  // grey, crossed mic
    public static final int C_ERROR = 0xFFE53935;   // red, triangle with !
    public static final int C_IDLE = 0xFF607D8B;    // slate, plain dim circle

    public static String label(S s, String wakeWord, boolean tamil) {
        String w = wakeWord == null || wakeWord.trim().isEmpty() ? "Hey Jarvis" : wakeWord.trim();
        switch (s) {
            case LISTENING: return tamil ? "கேட்கிறேன்…" : "Listening…";
            case THINKING: return tamil ? "யோசிக்கிறேன்…" : "Thinking…";
            case SPEAKING: return tamil ? "பேசுகிறேன்" : "Speaking";
            case WAKE_WORD_STANDBY: return tamil ? "சொல்லுங்கள்: " + w : "Wake word: say " + w;
            case PAUSED: return tamil ? "மைக் நிறுத்தம்" : "Mic paused";
            case ERROR: return tamil ? "மைக் பிழை" : "Mic problem";
            default: return tamil ? "தயார்" : "Ready";
        }
    }

    /** Error text from the machine when there is one, else the plain label. */
    public static String label(S s, String wakeWord, boolean tamil, String errorText) {
        if (s == S.ERROR && errorText != null && !errorText.isEmpty() && !tamil) return errorText;
        return label(s, wakeWord, tamil);
    }

    public static int color(S s) {
        switch (s) {
            case LISTENING: return C_LISTEN;
            case THINKING: return C_THINK;
            case SPEAKING: return C_SPEAK;
            case WAKE_WORD_STANDBY: return C_STANDBY;
            case PAUSED: return C_PAUSED;
            case ERROR: return C_ERROR;
            default: return C_IDLE;
        }
    }

    /** Short text for the ongoing notification and the home-screen widget. */
    public static String shortText(S s, boolean tamil) {
        switch (s) {
            case WAKE_WORD_STANDBY: return tamil ? "காத்திருக்கிறேன்" : "Waiting for wake word";
            default: return label(s, null, tamil);
        }
    }

    /** A thin text mark so the state also reads without colour in places that only show text. */
    public static String glyph(S s) {
        switch (s) {
            case LISTENING: return "●";   // filled circle
            case THINKING: return "◔";    // partial circle
            case SPEAKING: return "≡";    // bars
            case WAKE_WORD_STANDBY: return "◎"; // ring with dot
            case PAUSED: return "⊘";      // crossed circle
            case ERROR: return "▲";       // triangle
            default: return "○";
        }
    }

    /** Only states a widget can usefully show (not the sub-second ones) trigger a widget refresh. */
    public static boolean widgetRelevant(S from, S to) {
        return from != to && (rest(from) || rest(to)) && (rest(to) || to == S.LISTENING);
    }

    private static boolean rest(S s) {
        return s == S.IDLE || s == S.WAKE_WORD_STANDBY || s == S.PAUSED || s == S.ERROR;
    }

    /** The bubble is shown only when switched on and PayGuard is not stepping aside. */
    public static boolean bubbleVisible(boolean bubbleOn, boolean payGuardStepping) {
        return bubbleOn && !payGuardStepping;
    }
}
