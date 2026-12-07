package com.example.voiceassistant.features.flight;

import com.example.voiceassistant.utils.Redactor;
import com.example.voiceassistant.utils.Secrets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The flight recorder's rules: what may be written, hashing, repeats and corrections, the 24 h text switch. Pure. */
public final class FlightRules {
    private FlightRules() {}

    /** A repeat or a correction counts against the command before it only within this window. */
    public static final long REPEAT_WINDOW_MS = 20_000L;
    /** The debug-text switch turns itself off after this, and words older than this are dropped from the log. */
    public static final long DEBUG_TEXT_MS = 24L * 60 * 60 * 1000;
    /** The log is two halves of this size: about 500 KB in all, the oldest half dropped when the newer one fills. */
    public static final long HALF_BYTES = 250L * 1024;
    /** How many events a crash or a user note carries with it. */
    public static final int LAST_EVENTS = 20;
    /** Longest text a record keeps (a note, an error message). */
    static final int MAX_TEXT = 200;
    static final int MAX_STACK = 3000;

    private static final Pattern CORRECTION = Pattern.compile(
            "^(?:no,? |nope,? )?(?:i (?:said|meant|asked(?: for)?)|not that(?: one)?|(?:that's|thats|that is) not what i (?:said|meant|asked))\\b"
                    + "|^இல்லை.*(?:சொன்னேன்|கேட்டேன்)");
    private static final Pattern YES_NO = Pattern.compile(
            "^(?:yes|yeah|yep|ok|okay|no|nope|sure|cancel|stop|done|thanks|thank you|ஆம்|ஆமா|சரி|இல்லை|வேண்டாம்)(?: please)?$");

    /** The words as the hash sees them: lower case, no punctuation, single spaces. */
    static String normalize(String text) {
        if (text == null) return "";
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}&&[^']]", " ").replaceAll("\\s+", " ").trim();
    }

    public static int words(String text) {
        String t = normalize(text);
        return t.isEmpty() ? 0 : t.split(" ").length;
    }

    /**
     * A salted hash of the words (8 hex digits): enough to see the same command said twice, not to read it back.
     * The salt is random per install and never leaves the phone with the log.
     */
    public static String hash(String salt, String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(((salt == null ? "" : salt) + "\u0000" + normalize(text)).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 4; i++) sb.append(String.format(Locale.ROOT, "%02x", d[i] & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return "0";
        }
    }

    /**
     * Text as the log may keep it: a card, PIN, OTP, password or the owner's own number never (only {@link Secrets#HIDDEN}),
     * emails, long numbers and link queries cut out ({@link Redactor#scrub}), and no longer than {@link #MAX_TEXT}.
     * Every free-text field goes through here before it is written.
     */
    public static String safeText(String text) {
        if (text == null) return null;
        String t = text.trim();
        if (t.isEmpty()) return null;
        if (Secrets.isSecret(t) || Secrets.containsPrivate(t)) return Secrets.HIDDEN;
        String s = Redactor.scrub(t);
        if (s == null) return null;
        s = s.replaceAll("[\\t\\r\\n]+", " ");
        return s.length() > MAX_TEXT ? s.substring(0, MAX_TEXT) : s;
    }

    /** Whether the debug-text switch is on at {@code now} ({@code until} = when it turns itself off; 0 = off). */
    public static boolean debugTextOn(long until, long now) {
        return until > now && until - now <= DEBUG_TEXT_MS;
    }

    /** When a switch turned on at {@code now} turns itself off. */
    public static long debugTextUntil(long now) {
        return now + DEBUG_TEXT_MS;
    }

    /** True when a command record's words are older than 24 h and must go. Notes (the user's own log lines) stay. */
    public static boolean textExpired(FlightRecord r, long now) {
        return r != null && r.isCommand() && r.text != null && now - r.at >= DEBUG_TEXT_MS;
    }

    /** The same words said again within 20 s (a yes, no or thanks doesn't count). */
    public static boolean isRepeat(FlightRecord previous, String hash, String text, long now) {
        if (previous == null || hash == null || !previous.isCommand()) return false;
        if (now - previous.at > REPEAT_WINDOW_MS || now < previous.at) return false;
        if (words(text) < 2 || YES_NO.matcher(normalize(text)).matches()) return false;
        return hash.equals(previous.hash);
    }

    /** "no, I said call Ravi", "that's not what I meant": a correction of the command before, when within 20 s. */
    public static boolean isCorrection(FlightRecord previous, String text, long now) {
        if (previous == null || !previous.isCommand() || text == null) return false;
        if (now - previous.at > REPEAT_WINDOW_MS || now < previous.at) return false;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[.!?]", "").trim();
        return CORRECTION.matcher(t).find();
    }

    /** Outcomes that count as a failure in the summaries. */
    public static boolean isProblem(String outcome) {
        if (outcome == null) return false;
        switch (outcome) {
            case FlightRecord.ERROR:
            case FlightRecord.WEB_NONE:
            case FlightRecord.DYM_NO:
            case FlightRecord.REPEAT:
            case FlightRecord.CORRECTION:
            case FlightRecord.WRONG:
            case FlightRecord.ANNOYING:
                return true;
            default:
                return false;
        }
    }

    /** "handler:outcome" of the last events, oldest first, comma separated. */
    public static String context(List<FlightRecord> last) {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(0, last.size() - LAST_EVENTS);
        for (int i = from; i < last.size(); i++) {
            if (sb.length() > 0) sb.append(',');
            sb.append(last.get(i).brief());
        }
        return sb.toString();
    }

    /** A crash as the log keeps it: classes and frames, messages scrubbed (release builds keep no message at all). */
    public static String stack(Throwable error) {
        StringBuilder sb = new StringBuilder();
        Throwable t = error;
        int depth = 0;
        while (t != null && depth < 5 && sb.length() < MAX_STACK) {
            if (depth > 0) sb.append(" | caused by ");
            sb.append(errorLine(t));
            StackTraceElement[] frames = t.getStackTrace();
            for (int i = 0; i < frames.length && i < 15; i++) sb.append(" | at ").append(frames[i]);
            t = t.getCause() == t ? null : t.getCause();
            depth++;
        }
        return sb.length() > MAX_STACK ? sb.substring(0, MAX_STACK) : sb.toString();
    }

    /** "IllegalStateException: scrubbed message". */
    public static String errorLine(Throwable t) {
        if (t == null) return "";
        String name = t.getClass().getName();
        String m = Redactor.error(t);
        if (m == null || m.isEmpty() || m.equals(t.getClass().getSimpleName())) return name;
        String safe = safeText(m);
        return safe == null ? name : name + ": " + safe;
    }
}
