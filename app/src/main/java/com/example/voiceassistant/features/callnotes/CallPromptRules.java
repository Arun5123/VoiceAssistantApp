package com.example.voiceassistant.features.callnotes;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** When to ask after a call, and the lines Jarvis says. Pure Java. */
final class CallPromptRules {
    private CallPromptRules() {}

    /** Shorter calls ("I'll call you back") have nothing to remember. */
    static final long MIN_SECONDS = 20;
    /** Two calls ending close together get one question. */
    static final long MIN_GAP_MS = 60_000L;

    /**
     * Whether to ask "Anything to remember from that call?".
     *
     * @param seconds talk time; 0 for missed/declined calls
     * @param quiet   driving, busy mode or Do Not Disturb is on
     */
    static boolean shouldAsk(long seconds, boolean enabled, boolean quiet, String number, String name, long msSinceLastAsk) {
        if (!enabled || quiet || seconds < MIN_SECONDS || msSinceLastAsk < MIN_GAP_MS) return false;
        boolean named = name != null && !name.trim().isEmpty();
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        // Short codes (bank IVR, "121") and unsaved service lines are not conversations worth a note.
        return named || digits.length() >= 7;
    }

    /**
     * Whether the comms driving/busy mode stored as {@code ModeState.encode()} ("mode\tdriving\n
     * until\t1700000000000\n...") is on at {@code now}.
     */
    static boolean commsModeOn(String encoded, long now) {
        if (encoded == null || encoded.isEmpty()) return false;
        String mode = "";
        long until = 0;
        for (String line : encoded.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2) continue;
            if ("mode".equals(f[0])) mode = f[1].trim();
            else if ("until".equals(f[0])) {
                try {
                    until = Long.parseLong(f[1].trim());
                } catch (NumberFormatException ignored) {
                    until = 0;
                }
            }
        }
        return !mode.isEmpty() && now < until;
    }

    // ------------------------------------------------------------------ lines

    static String question(String who, boolean tamil) {
        return tamil ? who + " உடனான அழைப்பில் நினைவில் வைக்க வேண்டியது ஏதாவது இருக்கிறதா?"
                : "Anything to remember from that call with " + who + "?";
    }

    /** "Got it, saved with your call with Ravi. I'll remind you to send the papers tomorrow at 10 AM." */
    static String saved(String who, List<CallNoteParser.Reminder> reminders, long now, TimeZone tz, boolean tamil) {
        StringBuilder sb = new StringBuilder(tamil ? "சரி, " + who + " உடனான அழைப்புக் குறிப்பாகச் சேமித்தேன்."
                : "Got it. I've saved that with your call with " + who + ".");
        for (CallNoteParser.Reminder r : reminders) {
            String at = spokenTime(r.at, now, tz, tamil);
            sb.append(' ').append(tamil ? at + " \"" + r.task + "\" என்று நினைவூட்டுவேன்."
                    : "I'll remind you to " + r.task + " " + at + ".");
        }
        boolean anyDefault = false;
        for (CallNoteParser.Reminder r : reminders) anyDefault |= !r.timeSpoken;
        if (anyDefault) {
            sb.append(tamil ? " நேரம் மாற்ற வேண்டுமானால் 'என் நினைவூட்டல்கள்' என்று சொல்லுங்கள்."
                    : " Say \"my reminders\" if you want a different time.");
        }
        return sb.toString();
    }

    /** "today at 5:30 PM", "tomorrow at 9 AM", "on Friday at 10 AM". */
    static String spokenTime(long at, long now, TimeZone tz, boolean tamil) {
        Calendar c = Calendar.getInstance(tz, Locale.ENGLISH);
        c.setTimeInMillis(at);
        int h = c.get(Calendar.HOUR_OF_DAY), m = c.get(Calendar.MINUTE);
        String clock = (h % 12 == 0 ? 12 : h % 12) + (m == 0 ? "" : String.format(Locale.ROOT, ":%02d", m)) + (h < 12 ? " AM" : " PM");
        long days = Math.floorDiv(at + tz.getOffset(at), 86_400_000L) - Math.floorDiv(now + tz.getOffset(now), 86_400_000L);
        if (tamil) {
            String day = days <= 0 ? "இன்று" : days == 1 ? "நாளை" : CallNoteBook.when(at, now, tz, true);
            if (days >= 2 && days < 7) day = weekdayTa(c);
            return day + " " + clock + " மணிக்கு";
        }
        if (days <= 0) return "today at " + clock;
        if (days == 1) return "tomorrow at " + clock;
        if (days < 7) {
            String[] en = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
            return "on " + en[c.get(Calendar.DAY_OF_WEEK) - 1] + " at " + clock;
        }
        String[] months = {"January", "February", "March", "April", "May", "June", "July", "August", "September",
                "October", "November", "December"};
        return "on " + c.get(Calendar.DAY_OF_MONTH) + " " + months[c.get(Calendar.MONTH)] + " at " + clock;
    }

    private static String weekdayTa(Calendar c) {
        String[] ta = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};
        return ta[c.get(Calendar.DAY_OF_WEEK) - 1] + "க்கிழமை";
    }

    /** The reminder's own text: "Send the papers (from your call with Ravi)". */
    static String reminderText(String task, String who, boolean tamil) {
        String t = CallNoteBook.cap(task);
        return tamil ? t + " (" + who + " உடனான அழைப்பிலிருந்து)" : t + " (from your call with " + who + ")";
    }
}
