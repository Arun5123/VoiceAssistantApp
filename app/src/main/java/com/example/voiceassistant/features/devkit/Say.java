package com.example.voiceassistant.features.devkit;

/** One reply in both languages. Technical words (commands, names) stay in English in the Tamil text. */
public final class Say {
    public final String en;
    public final String ta;

    public Say(String en, String ta) {
        this.en = en;
        this.ta = ta;
    }

    public String pick(boolean tamil) {
        return tamil ? ta : en;
    }

    public Say plus(Say other) {
        return new Say(en + " " + other.en, ta + " " + other.ta);
    }
}
