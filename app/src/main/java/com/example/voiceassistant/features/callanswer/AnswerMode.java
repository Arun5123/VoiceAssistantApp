package com.example.voiceassistant.features.callanswer;

/** How Jarvis handles a call it is allowed to take: pick by the situation, or never speak and always text. */
public enum AnswerMode {
    SMART("smart"), ALWAYS_TEXT("text");

    final String key;

    AnswerMode(String key) {
        this.key = key;
    }

    static AnswerMode fromKey(String key) {
        for (AnswerMode m : values()) if (m.key.equals(key)) return m;
        return SMART;
    }
}
