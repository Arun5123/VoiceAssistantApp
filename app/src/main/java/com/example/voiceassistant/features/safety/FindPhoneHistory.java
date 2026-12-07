package com.example.voiceassistant.features.safety;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The owner's local record of find-my-phone use (review S10): the last {@link #MAX} locate / ring requests and blocks,
 * newest first, plus the notification wording. Pure Java. Stored only on this phone (never in a backup).
 */
public final class FindPhoneHistory {
    public static final int MAX = 20;

    public enum Kind { LOCATE, RING, BLOCKED }

    public static final class Entry {
        public final long timeMs;
        public final Kind kind;
        public final String number;
        /** LOCATE: the reply text that was sent; RING and BLOCKED: empty. */
        public final String reply;
        /** LOCATE: whether the reply SMS went out. */
        public final boolean sent;

        public Entry(long timeMs, Kind kind, String number, String reply, boolean sent) {
            this.timeMs = timeMs;
            this.kind = kind;
            this.number = number == null || number.trim().isEmpty() ? "an unknown number" : number.trim();
            this.reply = reply == null ? "" : reply;
            this.sent = sent;
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void add(Entry e) {
        entries.add(0, e);
        while (entries.size() > MAX) entries.remove(entries.size() - 1);
    }

    /** Newest first. */
    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    public void clear() {
        entries.clear();
    }

    // --- storage: one tab-separated line per entry, with \t \n \\ escaped ---

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            sb.append(e.timeMs).append('\t').append(e.kind.name()).append('\t').append(esc(e.number)).append('\t')
                    .append(esc(e.reply)).append('\t').append(e.sent ? '1' : '0').append('\n');
        }
        return sb.toString();
    }

    /** Never throws: damaged lines are skipped. */
    public static FindPhoneHistory parse(String text) {
        FindPhoneHistory h = new FindPhoneHistory();
        if (text == null) return h;
        for (String line : text.split("\n")) {
            try {
                String[] f = line.split("\t", -1);
                if (f.length != 5) continue;
                h.entries.add(new Entry(Long.parseLong(f[0]), Kind.valueOf(f[1]), unesc(f[2]), unesc(f[3]), "1".equals(f[4])));
            } catch (IllegalArgumentException ignored) {
                // damaged line (NumberFormatException is an IllegalArgumentException)
            }
        }
        while (h.entries.size() > MAX) h.entries.remove(h.entries.size() - 1);
        return h;
    }

    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "");
    }

    static String unesc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                sb.append(n == 't' ? '\t' : n == 'n' ? '\n' : n);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    // --- wording (notification and the settings list) ---

    static String time(long ms, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
        f.setTimeZone(zone);
        return f.format(new Date(ms)).toLowerCase(Locale.ROOT);
    }

    static String dayTime(long ms, TimeZone zone) {
        SimpleDateFormat f = new SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH);
        f.setTimeZone(zone);
        return f.format(new Date(ms)).replace("AM", "am").replace("PM", "pm");
    }

    /** Notification title (safe for the lock screen: no number, no location). */
    public static String title(Kind kind, boolean tamil) {
        switch (kind) {
            case LOCATE: return tamil ? "இருப்பிடம் அனுப்பப்பட்டது" : "Find my phone: location request";
            case RING: return tamil ? "ஃபோன் ஒலிக்க வைக்கப்பட்டது" : "Find my phone: ring request";
            default: return tamil ? "ஃபோனைக் கண்டுபிடி: தடுக்கப்பட்டது" : "Find my phone: number blocked";
        }
    }

    /** The full text, shown only on an unlocked phone (private notification version and the settings list). */
    public static String message(Entry e, TimeZone zone, boolean tamil) {
        String at = time(e.timeMs, zone);
        switch (e.kind) {
            case LOCATE:
                if (!e.sent) {
                    return tamil ? e.number + " " + at + " மணிக்கு இருப்பிடம் கேட்டார், ஆனால் பதில் SMS அனுப்ப முடியவில்லை."
                            : e.number + " asked for your location at " + at + " by find-my-phone, but the reply SMS "
                            + "could not be sent.";
                }
                return (tamil ? "உங்கள் இருப்பிடம் " + at + " மணிக்கு " + e.number + " எண்ணுக்கு அனுப்பப்பட்டது."
                        : "Your location was sent to " + e.number + " at " + at + " by find-my-phone.")
                        + (e.reply.isEmpty() ? "" : (tamil ? " அனுப்பியது: " : " Sent: ") + e.reply);
            case RING:
                return tamil ? e.number + " " + at + " மணிக்கு உங்கள் ஃபோனை ஒலிக்க வைத்தார்."
                        : e.number + " made your phone ring at " + at + " by find-my-phone.";
            default:
                return tamil ? e.number + " எண்ணிலிருந்து " + FindPhoneGuard.MAX_WRONG
                        + " தவறான குறியீடுகள். அந்த எண் ஒரு மணி நேரம் தடுக்கப்பட்டது. அவருக்கு எதுவும் சொல்லப்படவில்லை."
                        : FindPhoneGuard.MAX_WRONG + " wrong find-my-phone codes from " + e.number
                        + ", blocked for an hour (at " + at + "). Nothing was sent to them.";
        }
    }

    /** Lock-screen version: says something happened, never who, where or what was sent. */
    public static String lockedText(boolean tamil) {
        return tamil ? "விவரங்களைப் பார்க்க ஃபோனைத் திறக்கவும்." : "Unlock to see the details.";
    }

    /** One line for the settings list. */
    public static String listLine(Entry e, TimeZone zone) {
        String when = dayTime(e.timeMs, zone);
        switch (e.kind) {
            case LOCATE:
                return when + " - location " + (e.sent ? "sent to " : "asked by (reply failed) ") + e.number
                        + (e.reply.isEmpty() ? "" : "\n" + e.reply);
            case RING:
                return when + " - rung by " + e.number;
            default:
                return when + " - " + e.number + " blocked for an hour after " + FindPhoneGuard.MAX_WRONG + " wrong codes";
        }
    }
}
