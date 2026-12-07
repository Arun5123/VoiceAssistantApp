package com.example.voiceassistant.features.friend;

/** One thing Jarvis can say, in Tamil and in English. */
final class Line {
    final String ta;
    final String en;

    Line(String ta, String en) {
        this.ta = ta;
        this.en = en;
    }

    String in(boolean tamil) {
        return tamil ? ta : en;
    }

    static Line of(String ta, String en) {
        return new Line(ta, en);
    }
}
