package com.example.voiceassistant.features.family;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

/**
 * Whether someone is overdue for a call, from the call log and sent messages, and who the user
 * usually talks to but hasn't lately. Pure Java; the rows come from {@link FamilyPhone}.
 */
final class CheckInLogic {
    private CheckInLogic() {}

    static final long DAY = 86_400_000L;
    // android.provider.CallLog.Calls types
    static final int INCOMING = 1, OUTGOING = 2;

    /** One call-log row. */
    static final class Call {
        final String name;
        final String number;
        final int type;
        final long date;
        final long seconds;

        Call(String name, String number, int type, long date, long seconds) {
            this.name = name == null ? "" : name.trim();
            this.number = number == null ? "" : number.trim();
            this.type = type;
            this.date = date;
            this.seconds = seconds;
        }

        /** The two of them actually spoke (either direction, answered). */
        boolean talked() {
            return (type == INCOMING || type == OUTGOING) && seconds > 0;
        }
    }

    /** One message the user sent (SMS sent box). */
    static final class Sent {
        final String number;
        final long date;

        Sent(String number, long date) {
            this.number = number == null ? "" : number;
            this.date = date;
        }
    }

    /** Last 10 digits, so "+91 98765 43210" and "098765 43210" are the same number. */
    static String numberKey(String number) {
        String d = number == null ? "" : number.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    static boolean sameNumber(String a, String b) {
        String x = numberKey(a), y = numberKey(b);
        return x.length() >= 7 && x.equals(y);
    }

    static boolean isPerson(CheckInRule r, String name, String number) {
        if (sameNumber(r.number, number)) return true;
        return !r.contactName.isEmpty() && name != null && r.contactName.equalsIgnoreCase(name.trim());
    }

    /** When the user last talked to (or, for a check-in, messaged) this person; 0 when not found. */
    static long lastContact(CheckInRule r, List<Call> calls, List<Sent> sent) {
        long last = 0;
        for (Call c : calls) if (c.talked() && c.date > last && isPerson(r, c.name, c.number)) last = c.date;
        if (!r.callsOnly) {
            for (Sent s : sent) if (s.date > last && sameNumber(r.number, s.number)) last = s.date;
            last = Math.max(last, r.lastMessageAt);
        }
        return last;
    }

    static long dayIndex(long ms, TimeZone tz) {
        return Math.floorDiv(ms + tz.getOffset(ms), DAY);
    }

    /** Whole calendar days since {@code last}; -1 when never. */
    static int daysSince(long last, long now, TimeZone tz) {
        if (last <= 0) return -1;
        return (int) Math.max(0, dayIndex(now, tz) - dayIndex(last, tz));
    }

    /**
     * Overdue: {@code days} calendar days or more since the last contact. A rule set today counts
     * from today, so a new rule never nags at once just because the call log is short.
     */
    static boolean overdue(CheckInRule r, long last, long now, TimeZone tz) {
        long base = Math.max(last, r.created);
        return dayIndex(now, tz) - dayIndex(base, tz) >= r.days;
    }

    /** Overdue and not yet nudged today. */
    static boolean due(CheckInRule r, long last, long now, TimeZone tz) {
        return overdue(r, last, now, tz) && r.lastNagDay != dayIndex(now, tz);
    }

    // ------------------------------------------------------------------ "who haven't I called lately"

    /** Someone the user hasn't talked to for a while. */
    static final class Quiet {
        final String name;
        /** -1 when unknown (not in the call log). */
        final int days;
        final CheckInRule rule;

        Quiet(String name, int days, CheckInRule rule) {
            this.name = name;
            this.days = days;
            this.rule = rule;
        }
    }

    /** People the user usually talks to: at least this many calls in {@link #LOOKBACK_DAYS}. */
    static final int REGULAR_CALLS = 3;
    static final int LOOKBACK_DAYS = 180;
    /** A regular is "quiet" after this many days. */
    static final int QUIET_DAYS = 14;
    static final int MAX_REGULARS = 4;

    /**
     * Check-in people who are overdue (most overdue first), then regulars (saved contacts the user
     * talked to at least 3 times in six months) silent for two weeks or more, closest people first.
     */
    static List<Quiet> lately(List<CheckInRule> rules, List<Call> calls, List<Sent> sent, long now, TimeZone tz) {
        List<Quiet> out = new ArrayList<>();
        for (CheckInRule r : rules) {
            long last = lastContact(r, calls, sent);
            if (overdue(r, last, now, tz)) out.add(new Quiet(r.alias, daysSince(last, now, tz), r));
        }
        out.sort((a, b) -> Integer.compare(b.days, a.days));

        Map<String, List<Call>> byPerson = new LinkedHashMap<>();
        long since = now - LOOKBACK_DAYS * DAY;
        for (Call c : calls) {
            if (!c.talked() || c.date < since || c.name.isEmpty() || isBusiness(c.name)) continue;
            String key = numberKey(c.number).length() >= 7 ? numberKey(c.number) : c.name.toLowerCase(Locale.ROOT);
            byPerson.computeIfAbsent(key, k -> new ArrayList<>()).add(c);
        }
        List<Quiet> regulars = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        for (List<Call> list : byPerson.values()) {
            if (list.size() < REGULAR_CALLS) continue;
            Call newest = list.get(0);
            for (Call c : list) if (c.date > newest.date) newest = c;
            int days = daysSince(newest.date, now, tz);
            if (days < QUIET_DAYS || hasRule(rules, newest)) continue;
            int at = 0;
            while (at < counts.size() && counts.get(at) >= list.size()) at++;
            counts.add(at, list.size());
            regulars.add(at, new Quiet(newest.name, days, null));
        }
        for (int i = 0; i < Math.min(MAX_REGULARS, regulars.size()); i++) out.add(regulars.get(i));
        return out;
    }

    /** Banks, shops and services saved as contacts aren't people to check in with. */
    private static final java.util.regex.Pattern BUSINESS = java.util.regex.Pattern.compile("(?i)\\b(?:bank|finance|"
            + "insurance|hospital|clinic|pharmacy|medical|customer|care|support|helpline|service|services|center|centre|"
            + "office|ltd|limited|pvt|private|inc|llp|agency|agencies|travels|tours|motors|enterprises|traders|store|stores|"
            + "shop|mart|bazaar|restaurant|hotel|cafe|courier|delivery|school|college|institute|academy|bus|cab|taxi|"
            + "petrol|gas|electricity|eb|corporation|municipal|police|airtel|jio|vodafone|vi|bsnl|recharge|loan|credit|"
            + "card|emi|reception|admin|hr|enquiry|inquiry|booking|tech|technologies|solutions|systems|labs)\\b");

    static boolean isBusiness(String name) {
        return name != null && BUSINESS.matcher(name).find();
    }

    private static boolean hasRule(List<CheckInRule> rules, Call c) {
        for (CheckInRule r : rules) if (isPerson(r, c.name, c.number)) return true;
        return false;
    }
}
