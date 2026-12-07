package com.example.voiceassistant.features.askpop;

import java.util.List;
import java.util.Locale;

/** The pure rules of the tap pop-up: when a tap still counts, and what text it stands for. */
public final class AskRules {
    private AskRules() {}

    /** A tap on an outside-effect confirm counts as the yes only this long after the question was posted. */
    public static final long OUTSIDE_TTL_MS = 10 * 60_000L;
    /** Other questions stay tappable this long. */
    public static final long GENERAL_TTL_MS = 60 * 60_000L;

    /** Why a tap is accepted or refused. */
    public enum Verdict { ALLOW, STALE, REPLACED, ANSWERED, LOCKED, EMPTY, INVALID }

    /** Where a question stands in the book. */
    public enum Status { OPEN, ANSWERED, SUPERSEDED }

    /** The expiry the question really gets: an outside-effect confirm never lives longer than ten minutes. */
    public static long clampExpiry(boolean outsideEffect, long expiresAt, long now) {
        long cap = now + (outsideEffect ? OUTSIDE_TTL_MS : GENERAL_TTL_MS);
        if (expiresAt <= 0) return cap;
        return Math.min(expiresAt, cap);
    }

    /**
     * Whether a tap or typed answer may be delivered now.
     *
     * @param locked whether the phone is locked (a confirm with an outside effect works only while it is unlocked)
     */
    public static Verdict check(AskPop.Question q, Status status, long now, boolean locked, String optionOrText) {
        if (q == null) return Verdict.STALE;
        if (status == Status.ANSWERED) return Verdict.ANSWERED;
        if (now > q.expiresAt) return Verdict.STALE;
        if (status == Status.SUPERSEDED) return Verdict.REPLACED;
        if (q.outsideEffect && locked) return Verdict.LOCKED;
        String a = optionOrText == null ? "" : optionOrText.trim();
        if (a.isEmpty()) return Verdict.EMPTY;
        if (optionIndex(q.options, a) >= 0) return Verdict.ALLOW;
        // Free words only for a free-text question, and never for a confirm with an outside effect.
        if (q.freeText && !q.outsideEffect) return Verdict.ALLOW;
        return Verdict.INVALID;
    }

    /** Index of the option the text names (case-insensitive), or -1. */
    public static int optionIndex(List<String> options, String text) {
        if (options == null || text == null) return -1;
        String t = text.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).trim().toLowerCase(Locale.ROOT).equals(t)) return i;
        }
        return -1;
    }

    /** The words a spoken answer would have been: "Yes" is "yes", "No" is "no", a choice is its label in lower case. */
    public static String spokenForm(String option) {
        if (option == null) return "";
        String o = option.trim();
        String l = o.toLowerCase(Locale.ROOT);
        if (l.startsWith("yes")) return "yes";
        if (l.equals("no") || l.startsWith("no,") || l.startsWith("no ")) return "no";
        return l;
    }

    /** The line shown for a refused tap (English / Tamil). */
    public static String message(Verdict v, boolean tamil) {
        switch (v) {
            case STALE:
                return tamil ? "அந்தக் கேள்வி பழையது. மீண்டும் கேளுங்கள்." : "That question is old — ask me again.";
            case REPLACED:
                return tamil ? "இதற்குப் பதிலாக புதிய கேள்வி வந்துவிட்டது." : "A newer question replaced this one.";
            case ANSWERED:
                return tamil ? "இதற்கு ஏற்கனவே பதில் சொல்லிவிட்டீர்கள்." : "That one is already answered.";
            case LOCKED:
                return tamil ? "முதலில் போனை அன்லாக் செய்யுங்கள்." : "Unlock your phone first.";
            case EMPTY:
                return tamil ? "ஏதாவது எழுதுங்கள்." : "Type an answer first.";
            case INVALID:
                return tamil ? "அந்தத் தேர்வு இல்லை." : "That is not one of the choices.";
            default:
                return "";
        }
    }
}
