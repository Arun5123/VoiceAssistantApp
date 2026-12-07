package com.example.voiceassistant.features.schedmsg;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * One message the user approved to go out later. Stored one per line, tab separated, so the list
 * survives reboots and is easy to test. Pure Java.
 */
final class ScheduledMessage {
    /** Unique id (the creation time, made unique). */
    long id;
    /** The name to say: "Ravi Kumar", "Amma". */
    String person = "";
    /** Their number as in contacts ("" when unknown). */
    String number = "";
    /** "whatsapp", "telegram", "signal" or "sms". */
    String app = "sms";
    String text = "";
    /** When it should go. */
    long at;
    /** Times it was put off because the phone was locked or busy. */
    int waits;
    /** True once the user was told it's waiting for the phone to be unlocked. */
    boolean toldWaiting;

    static final int MAX_WAITS = 12;
    /** A message missed by more than this (phone off for a long time) isn't sent unasked. */
    static final long STALE_MS = 24 * 3_600_000L;

    String packageName() {
        switch (app) {
            case "whatsapp": return "com.whatsapp";
            case "telegram": return "org.telegram.messenger";
            case "signal": return "org.thoughtcrime.securesms";
            default: return "sms";
        }
    }

    static String appLabel(String app, boolean tamil) {
        switch (app == null ? "" : app) {
            case "whatsapp": return tamil ? "வாட்ஸ்அப்" : "WhatsApp";
            case "telegram": return tamil ? "டெலிகிராம்" : "Telegram";
            case "signal": return tamil ? "சிக்னல்" : "Signal";
            default: return tamil ? "எஸ்எம்எஸ்" : "SMS";
        }
    }

    boolean isFor(String spoken) {
        String want = norm(spoken);
        String me = norm(person);
        if (want.isEmpty() || me.isEmpty()) return false;
        return me.equals(want) || me.startsWith(want + " ") || (" " + me + " ").contains(" " + want + " ");
    }

    static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    // ---------------------------------------------------------------- list helpers

    static List<ScheduledMessage> due(List<ScheduledMessage> all, long now) {
        List<ScheduledMessage> out = new ArrayList<>();
        for (ScheduledMessage m : all) if (m.at <= now + 60_000L) out.add(m);
        out.sort(Comparator.comparingLong(m -> m.at));
        return out;
    }

    /** The earliest send time, or -1 when the list is empty. */
    static long next(List<ScheduledMessage> all) {
        long best = -1;
        for (ScheduledMessage m : all) if (best < 0 || m.at < best) best = m.at;
        return best;
    }

    static List<ScheduledMessage> forPerson(List<ScheduledMessage> all, String spoken) {
        List<ScheduledMessage> out = new ArrayList<>();
        for (ScheduledMessage m : all) if (m.isFor(spoken)) out.add(m);
        out.sort(Comparator.comparingLong(m -> m.at));
        return out;
    }

    static long newId(List<ScheduledMessage> all, long now) {
        long id = now;
        boolean clash = true;
        while (clash) {
            clash = false;
            for (ScheduledMessage m : all) {
                if (m.id == id) {
                    id++;
                    clash = true;
                }
            }
        }
        return id;
    }

    // ---------------------------------------------------------------- storage

    static String encode(List<ScheduledMessage> list) {
        StringBuilder sb = new StringBuilder();
        for (ScheduledMessage m : list) {
            sb.append(m.id).append('\t').append(safe(m.person)).append('\t').append(safe(m.number)).append('\t').append(safe(m.app))
                    .append('\t').append(m.at).append('\t').append(m.waits).append('\t').append(m.toldWaiting).append('\t')
                    .append(safe(m.text)).append('\n');
        }
        return sb.toString();
    }

    static List<ScheduledMessage> decode(String text) {
        List<ScheduledMessage> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", 8);
            if (f.length < 8) continue;
            try {
                ScheduledMessage m = new ScheduledMessage();
                m.id = Long.parseLong(f[0]);
                m.person = f[1];
                m.number = f[2];
                m.app = f[3].isEmpty() ? "sms" : f[3];
                m.at = Long.parseLong(f[4]);
                m.waits = Integer.parseInt(f[5]);
                m.toldWaiting = Boolean.parseBoolean(f[6]);
                m.text = f[7].replace(' ', '\n');
                out.add(m);
            } catch (RuntimeException ignored) {
                // A damaged line only loses that message.
            }
        }
        return out;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
