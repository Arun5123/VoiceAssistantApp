package com.example.voiceassistant.features.dayplan;

/** One thing in the user's day, from any source. {@code minute} is minutes after midnight, or -1 for "sometime". Pure Java. */
public final class Slot {
    public enum Kind { EVENT, REMINDER, MED, TASK, BILL, CELEBRATION }

    public final Kind kind;
    public final int minute;
    public final String en;
    public final String ta;
    /** A taken medicine; a finished task. */
    public final boolean done;
    /** Tasks: high priority or past due; bills: due today. Spoken first among the untimed ones. */
    public final boolean urgent;

    public Slot(Kind kind, int minute, String en, String ta, boolean done, boolean urgent) {
        this.kind = kind;
        this.minute = minute;
        this.en = en == null ? "" : en.trim();
        this.ta = ta == null || ta.trim().isEmpty() ? this.en : ta.trim();
        this.done = done;
        this.urgent = urgent;
    }

    public static Slot at(Kind kind, int minute, String text) {
        return new Slot(kind, minute, text, text, false, false);
    }

    public static Slot anytime(Kind kind, String en, String ta, boolean urgent) {
        return new Slot(kind, -1, en, ta, false, urgent);
    }

    public boolean timed() {
        return minute >= 0;
    }

    public String text(boolean tamil) {
        return tamil ? ta : en;
    }
}
