package com.example.voiceassistant.features.honesty;

import com.example.voiceassistant.utils.JarvisClock;

/**
 * Remembers, per worker thread, which prices went into the answer being built, so one call at the end can say how old they are
 * and where they came from, or refuse them: {@code begin()}, the adapters {@code note()} each price they hand out,
 * {@code finish(text, tamil)} returns the text with its "as of" sentence, or the "data is delayed" refusal when in market hours every
 * price was too old.
 * Outside a session {@code note} does nothing.
 */
public final class Served {
    private Served() {}

    private static final class Session {
        String source = "";
        long oldest = Long.MAX_VALUE;
        boolean refreshFailed;
        int count;
        int stale;
    }

    private static final ThreadLocal<Session> SESSION = new ThreadLocal<>();

    public static void begin() {
        SESSION.set(new Session());
    }

    /** A price was handed out: when it was traded (0: unknown, then the caller passes the time it was read) and where from. */
    public static void note(String source, long asOfMs, boolean refreshFailed) {
        Session s = SESSION.get();
        if (s == null) return;
        long now = JarvisClock.millis();
        if (Freshness.stale(asOfMs, now)) {
            s.stale++; // handed out to nobody: the adapters leave a delayed price out
            return;
        }
        s.count++;
        if (s.source.isEmpty()) s.source = source;
        else if (!s.source.equals(source) && !s.source.contains(source)) s.source = s.source + " and " + source;
        if (asOfMs > 0 && asOfMs < s.oldest) s.oldest = asOfMs;
        if (refreshFailed) s.refreshFailed = true;
    }

    /** Ends the session: the text with its age and source, or the refusal; the text itself when no price was noted. */
    public static String finish(String text, boolean ta) {
        Session s = SESSION.get();
        SESSION.remove();
        if (s == null) return text;
        if (s.count == 0) return s.stale > 0 ? Freshness.delayed(ta) : text;
        String omitted = s.stale == 0 ? "" : ta ? " சில விலைகள் தாமதமாக இருந்ததால் விட்டுவிட்டேன்." : " Some prices were delayed, so I left them out.";
        return text + omitted + " " + sentence(s.oldest == Long.MAX_VALUE ? 0 : s.oldest, JarvisClock.millis(), s.source, s.refreshFailed, ta);
    }

    /** The "as of" sentence of the prices noted so far, without ending the session ("" when none or no session): for a pop-up card built before the reply. */
    public static String peek(boolean ta) {
        Session s = SESSION.get();
        if (s == null || s.count == 0) return "";
        return sentence(s.oldest == Long.MAX_VALUE ? 0 : s.oldest, JarvisClock.millis(), s.source, s.refreshFailed, ta);
    }

    /** Like {@link #finish} for an answer that is mainly something else (a watchlist add that says the price): never refuses, only stamps. */
    public static String finishSoft(String text, boolean ta) {
        String stamp = stamp(ta);
        return stamp.isEmpty() ? text : text + " " + stamp;
    }

    /**
     * Ends the session and gives only the "as of" sentence ("" when no price was noted). For a notification that was built from
     * the usable prices already (an alert that fired, the opening note): stale ones were left out before, so nothing is refused here.
     */
    public static String stamp(boolean ta) {
        Session s = SESSION.get();
        SESSION.remove();
        if (s == null || s.count == 0) return "";
        return sentence(s.oldest == Long.MAX_VALUE ? 0 : s.oldest, JarvisClock.millis(), s.source, s.refreshFailed, ta);
    }

    /** Drops the session without a sentence. */
    public static void end() {
        SESSION.remove();
    }

    /** "Prices as of 11:42 am, from Yahoo Finance." (plus the stale-copy warning when the refresh failed). */
    public static String sentence(long asOfMs, long nowMs, String source, boolean refreshFailed, boolean ta) {
        String when = asOfMs <= 0 ? (ta ? "நேரம் தெரியவில்லை" : "at an unknown time") : Freshness.asOf(asOfMs, nowMs, ta);
        if (ta) {
            return "விலை: " + when + " (" + source + ")." + (refreshFailed ? " புதுப்பிக்க முடியவில்லை, கடைசியாகக் கிடைத்த விலை இது." : "");
        }
        return "Prices " + when + ", from " + source + "." + (refreshFailed ? " I couldn't refresh them, so this is the last good copy." : "");
    }

    /** Pop-up row: label and value ("Data", "as of 11:42 am, from Yahoo Finance"). */
    public static String[] cardRow(long asOfMs, String source, boolean ta) {
        return new String[] {ta ? "தகவல்" : "Data", Freshness.asOfFrom(asOfMs, JarvisClock.millis(), source, ta)};
    }
}
