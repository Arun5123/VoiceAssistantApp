package com.example.voiceassistant.features.missed;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Today's missed calls that still matter: grouped by caller, newest caller first, and without the
 * ones the user has already talked to since (a later answered or outgoing call to the same number).
 */
final class CallDigest {
    private CallDigest() {}

    static final class Caller {
        final String name;   // "" for an unknown number
        final String number; // "" when hidden
        int count;
        final long latest;

        Caller(String name, String number, long latest) {
            this.name = name;
            this.number = number;
            this.latest = latest;
        }

        /** A real number that can be called back (not private / withheld). */
        boolean callable() {
            return PhoneKey.of(number).length() >= 5;
        }
    }

    static List<Caller> missedSince(List<Report.Call> calls, long since) {
        List<Report.Call> sorted = new ArrayList<>(calls);
        sorted.sort((a, b) -> Long.compare(b.at, a.at)); // newest first
        Map<String, Long> talkedAt = new HashMap<>();
        for (Report.Call c : sorted) {
            if (c.type != Report.Call.INCOMING && c.type != Report.Call.OUTGOING) continue;
            String key = key(c);
            if (!key.isEmpty() && !talkedAt.containsKey(key)) talkedAt.put(key, c.at);
        }
        Map<String, Caller> byKey = new LinkedHashMap<>();
        for (Report.Call c : sorted) {
            if (c.type != Report.Call.MISSED || c.at < since) continue;
            String key = key(c);
            Long talked = key.isEmpty() ? null : talkedAt.get(key);
            if (talked != null && talked > c.at) continue; // already called back or picked up later
            String k = key.isEmpty() ? "hidden" : key;
            Caller caller = byKey.get(k);
            if (caller == null) {
                caller = new Caller(c.name, c.number, c.at);
                byKey.put(k, caller);
            }
            caller.count++;
        }
        return new ArrayList<>(byKey.values());
    }

    static int total(List<Caller> callers) {
        int n = 0;
        for (Caller c : callers) n += c.count;
        return n;
    }

    private static String key(Report.Call c) {
        String digits = PhoneKey.of(c.number);
        if (digits.length() >= 5) return digits;
        return c.name.isEmpty() ? "" : "name:" + c.name.toLowerCase(java.util.Locale.ROOT);
    }

    /** The last ten digits of a number, so "+91 98765 43210" and "098765-43210" are the same person. */
    static final class PhoneKey {
        private PhoneKey() {}

        static String of(String number) {
            if (number == null) return "";
            String d = number.replaceAll("[^0-9]", "");
            return d.length() > 10 ? d.substring(d.length() - 10) : d;
        }
    }
}
