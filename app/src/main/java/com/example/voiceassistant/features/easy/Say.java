package com.example.voiceassistant.features.easy;

/** One reply in both languages (pure Java); the feature picks with {@code c.tamil()}. */
public final class Say {
    public final String en;
    public final String ta;

    public Say(String en, String ta) {
        this.en = en;
        this.ta = ta;
    }

    public String get(boolean tamil) {
        return tamil ? ta : en;
    }

    public Say plus(Say other) {
        return new Say(en + " " + other.en, ta + " " + other.ta);
    }
}
