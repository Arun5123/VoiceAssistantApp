package com.example.voiceassistant.features.family;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * "Remind me if I haven't called Amma in 3 days": who, how often, and when Jarvis last nudged.
 * Stored as tab-separated lines (unit-tested without org.json).
 */
final class CheckInRule {
    /** How the user said it, capitalised ("Amma", "Ravi"); also the lookup key. */
    final String alias;
    final String contactName;
    final String contactId;
    final String number;
    final int days;
    /** "haven't called": only calls count. False for "check in with": a sent message counts too. */
    final boolean callsOnly;
    final long created;
    /** Local epoch day of the last nudge (one a day at most). */
    long lastNagDay = -1;
    /** When Jarvis last sent this person a check-in message. */
    long lastMessageAt;

    CheckInRule(String alias, String contactName, String contactId, String number, int days, boolean callsOnly, long created) {
        this.alias = alias == null ? "" : alias.trim();
        this.contactName = contactName == null ? "" : contactName.trim();
        this.contactId = contactId == null ? "" : contactId.trim();
        this.number = number == null ? "" : number.trim();
        this.days = Math.max(1, days);
        this.callsOnly = callsOnly;
        this.created = created;
    }

    String key() {
        return alias.toLowerCase(Locale.ROOT);
    }

    /** True when the user means this rule by {@code spoken} ("amma", "my amma", or the contact's name). */
    boolean isFor(String spoken) {
        if (spoken == null) return false;
        String s = spoken.toLowerCase(Locale.ROOT).replaceAll("^my ", "").trim();
        return !s.isEmpty() && (s.equals(key()) || s.equalsIgnoreCase(contactName)
                || (contactName.toLowerCase(Locale.ROOT) + " ").startsWith(s + " "));
    }

    static String encode(List<CheckInRule> rules) {
        StringBuilder sb = new StringBuilder();
        for (CheckInRule r : rules) {
            sb.append(safe(r.alias)).append('\t').append(safe(r.contactName)).append('\t').append(safe(r.contactId)).append('\t')
                    .append(safe(r.number)).append('\t').append(r.days).append('\t').append(r.callsOnly).append('\t')
                    .append(r.created).append('\t').append(r.lastNagDay).append('\t').append(r.lastMessageAt).append('\n');
        }
        return sb.toString();
    }

    static List<CheckInRule> decode(String text) {
        List<CheckInRule> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 9) continue;
            try {
                CheckInRule r = new CheckInRule(f[0], f[1], f[2], f[3], Integer.parseInt(f[4]), Boolean.parseBoolean(f[5]),
                        Long.parseLong(f[6]));
                r.lastNagDay = Long.parseLong(f[7]);
                r.lastMessageAt = Long.parseLong(f[8]);
                out.add(r);
            } catch (NumberFormatException ignored) {
                // a damaged line is dropped
            }
        }
        return out;
    }

    /** Adds or replaces the rule for the same person. */
    static List<CheckInRule> put(List<CheckInRule> rules, CheckInRule rule) {
        List<CheckInRule> out = new ArrayList<>();
        for (CheckInRule r : rules) if (!r.key().equals(rule.key()) && !sameContact(r, rule)) out.add(r);
        out.add(rule);
        return out;
    }

    static CheckInRule find(List<CheckInRule> rules, String spoken) {
        for (CheckInRule r : rules) if (r.isFor(spoken)) return r;
        return null;
    }

    private static boolean sameContact(CheckInRule a, CheckInRule b) {
        return !a.contactId.isEmpty() && a.contactId.equals(b.contactId);
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
