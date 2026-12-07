package com.example.voiceassistant.features.timetools;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A focus (pomodoro) session laid out from its start time: focus, break, focus, ... with no break
 * after the last round. Everything is derived from the start so the alarm receiver and boot hook
 * can recompute where we are after a missed alarm or a reboot.
 */
public final class FocusPlan {
    public static final int DEFAULT_FOCUS_MIN = 25;
    public static final int DEFAULT_BREAK_MIN = 5;
    public static final int DEFAULT_ROUNDS = 4;

    public final long startMillis;
    public final int focusMin;
    public final int breakMin;
    public final int rounds;

    public FocusPlan(long startMillis, int focusMin, int breakMin, int rounds) {
        this.startMillis = startMillis;
        this.focusMin = focusMin;
        this.breakMin = breakMin;
        this.rounds = rounds;
    }

    public enum PhaseKind { FOCUS, BREAK, DONE }

    /** Where the session is at some instant. round is 1-based; endsAt is when this phase ends. */
    public static final class Phase {
        public final PhaseKind kind;
        public final int round;
        public final long endsAt;

        Phase(PhaseKind kind, int round, long endsAt) {
            this.kind = kind;
            this.round = round;
            this.endsAt = endsAt;
        }
    }

    public long totalMillis() {
        return (long) rounds * focusMin * 60_000L + (long) (rounds - 1) * breakMin * 60_000L;
    }

    public long endMillis() {
        return startMillis + totalMillis();
    }

    public Phase phaseAt(long now) {
        long t = startMillis;
        for (int r = 1; r <= rounds; r++) {
            long focusEnd = t + focusMin * 60_000L;
            if (now < focusEnd) return new Phase(PhaseKind.FOCUS, r, focusEnd);
            if (r == rounds) break;
            long breakEnd = focusEnd + breakMin * 60_000L;
            if (now < breakEnd) return new Phase(PhaseKind.BREAK, r, breakEnd);
            t = breakEnd;
        }
        return new Phase(PhaseKind.DONE, rounds, endMillis());
    }

    /** The next phase boundary after now, or -1 when the session is over. */
    public long nextBoundary(long now) {
        Phase p = phaseAt(now);
        return p.kind == PhaseKind.DONE ? -1 : p.endsAt;
    }

    /** What to announce when a phase has just begun (called with a time just after a boundary). */
    public Phrase announcement(long now) {
        Phase p = phaseAt(now);
        switch (p.kind) {
            case BREAK:
                return new Phrase("" + p.round + "ஆம் சுற்று முடிந்தது. " + breakMin
                        + " நிமிடம் ஓய்வெடுங்கள், எழுந்து கொஞ்சம் தண்ணீர் குடியுங்கள்.",
                        "Round " + p.round + " done. Take a " + breakMin
                                + " minute break: stand up, stretch and drink some water.");
            case FOCUS:
                return new Phrase("ஓய்வு முடிந்தது. " + p.round + "ஆம் சுற்று தொடங்குகிறது, " + focusMin
                        + " நிமிடம் கவனம் செலுத்துங்கள்.",
                        "Break's over. Round " + p.round + " of " + rounds + " starts now: " + focusMin
                                + " minutes of focus.");
            case DONE:
            default:
                return new Phrase("அருமை! " + rounds + " சுற்றுகளும் முடிந்தன. கவன அமர்வு நிறைவடைந்தது.",
                        "Well done! All " + rounds + " rounds are complete. Your focus session is finished.");
        }
    }

    /** Spoken status: "Round 2 of 4, 12 minutes of focus left." */
    public Phrase status(long now) {
        Phase p = phaseAt(now);
        long left = Math.max(0, (p.endsAt - now + 59_999) / 60_000);
        switch (p.kind) {
            case FOCUS:
                return new Phrase(rounds + " சுற்றுகளில் " + p.round + "ஆம் சுற்று, கவன நேரம் இன்னும் " + left
                        + " நிமிடம்.",
                        "Round " + p.round + " of " + rounds + ": " + SpokenDates.plural(left, "minute")
                                + " of focus left.");
            case BREAK:
                return new Phrase(p.round + "ஆம் சுற்றுக்குப் பிறகு ஓய்வு நேரம், இன்னும் " + left + " நிமிடம்.",
                        "You're on a break after round " + p.round + ": " + SpokenDates.plural(left, "minute")
                                + " left.");
            case DONE:
            default:
                return new Phrase("கவன அமர்வு ஏற்கனவே முடிந்துவிட்டது.", "That focus session is already over.");
        }
    }

    // ------------------------------------------------------------------ parsing

    public enum Action { START, STOP, STATUS }

    private static final Pattern FOCUS_WORDS = Pattern.compile("\\b(?:focus session|focus mode|focus time|"
            + "focus sessions|focus timer|pomodoro|pomodoros|pomodoro session|study session|deep work|"
            + "concentration mode|focus)\\b");
    private static final Pattern STOP = Pattern.compile("\\b(?:stop|end|cancel|quit|finish|turn off|switch off|"
            + "disable|exit|abort|i'm done|im done|done with)\\b");
    private static final Pattern START = Pattern.compile("\\b(?:start|begin|turn on|switch on|enable|activate|"
            + "let's|lets|help me|i want to|i need to|new|kick off|launch)\\b");
    private static final Pattern STATUS = Pattern.compile("\\b(?:how long|how much|how many|left|remaining|status|"
            + "which round|what round|time left|when is my break|when does)\\b");

    /** Classifies a focus command, or null. Bare "focus" needs a verb next to it to count. */
    public static Action parse(String command) {
        if (command == null) return null;
        String c = command.toLowerCase().trim();
        if (!FOCUS_WORDS.matcher(c).find()) return null;
        // "timer" is the built-in timer's word; "camera focus" and the like aren't ours.
        if (c.matches(".*\\b(?:camera|lens|photo|picture|window|app)\\b.*")) return null;
        boolean strong = c.matches(".*\\b(?:focus session|focus mode|focus time|pomodoro|pomodoros|study session|"
                + "deep work|concentration mode|focus sessions)\\b.*");
        if (STOP.matcher(c).find()) return strong || c.matches(".*\\b(?:stop|end|cancel) focus(?:ing)?\\b.*")
                ? Action.STOP : null;
        if (STATUS.matcher(c).find() && (strong || c.matches(".*\\bbreak\\b.*"))) return Action.STATUS;
        if (START.matcher(c).find() || c.matches("(?:a |the )?(?:focus session|pomodoro|focus mode)")) {
            return strong || c.matches(".*\\b(?:help me focus|i want to focus|i need to focus|let's focus|lets focus)\\b.*")
                    ? Action.START : null;
        }
        return null;
    }

    /** Optional custom lengths: "start a 50 minute focus session", "pomodoro with 2 rounds", "10 minute break". */
    public static int[] customLengths(String command) {
        String c = NumberWords.toDigits(command.toLowerCase());
        int focus = DEFAULT_FOCUS_MIN, brk = DEFAULT_BREAK_MIN, rounds = DEFAULT_ROUNDS;
        Matcher b = Pattern.compile("\\b(\\d{1,2}) ?(?:minute|min)s? (?:of )?breaks?\\b").matcher(c);
        if (b.find()) brk = clamp(Integer.parseInt(b.group(1)), 1, 30);
        String withoutBreak = b.reset().replaceAll(" ");
        Matcher f = Pattern.compile("\\b(\\d{1,3}) ?(?:minute|min)s?\\b").matcher(withoutBreak);
        if (f.find()) focus = clamp(Integer.parseInt(f.group(1)), 5, 120);
        Matcher r = Pattern.compile("\\b(\\d{1,2}) (?:rounds?|sessions?|pomodoros?|cycles?)\\b").matcher(c);
        if (r.find()) rounds = clamp(Integer.parseInt(r.group(1)), 1, 12);
        return new int[]{focus, brk, rounds};
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
