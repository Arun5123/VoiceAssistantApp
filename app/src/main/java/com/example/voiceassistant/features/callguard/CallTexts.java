package com.example.voiceassistant.features.callguard;

import java.util.Locale;

/**
 * R7 (D7): every text Jarvis sends for someone else's call says an automated assistant is writing, so the person reading it knows
 * a hand didn't type the owner's words. The owner's words stay as they are; one short note goes after them.
 */
public final class CallTexts {
    /** The note after every call text, and the whole text when the owner set no words. */
    public static final String NOTE = "(Sent by Jarvis, my automated assistant.)";

    private CallTexts() {
    }

    /** {@code body} with the note after it, or the note alone; never the note twice. */
    public static String withNote(String body) {
        String b = body == null ? "" : body.trim();
        if (b.toLowerCase(Locale.ROOT).contains("automated assistant")) return b;
        return b.isEmpty() ? NOTE : b + " " + NOTE;
    }
}
