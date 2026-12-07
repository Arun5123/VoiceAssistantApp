package com.example.voiceassistant.features.splitbill;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Who owes whom from split bills: each entry is money a person owes the user (positive) or the
 * user owes them (negative), with what it was for. Stored as plain lines so it needs no JSON
 * library. Pure Java.
 */
public final class SplitLedger {
    private SplitLedger() {}

    public static final class Entry {
        public final String who;
        public final double amount;
        public final String label;
        public final long at;

        public Entry(String who, double amount, String label, long at) {
            this.who = who;
            this.amount = amount;
            this.label = label == null ? "" : label;
            this.at = at;
        }

        @Override
        public String toString() {
            return who + " " + amount + (label.isEmpty() ? "" : " (" + label + ")");
        }
    }

    /** "Ravi" and "ravi kumar" are the same person; "Ravi" and "Ravindra" are not. */
    public static boolean same(String a, String b) {
        if (a == null || b == null) return false;
        String x = a.trim().toLowerCase(Locale.ROOT), y = b.trim().toLowerCase(Locale.ROOT);
        if (x.isEmpty() || y.isEmpty()) return false;
        if (x.equals(y)) return true;
        String fx = x.split("\\s+")[0], fy = y.split("\\s+")[0];
        return fx.equals(fy) && (x.equals(fx) || y.equals(fy));
    }

    /** The split as ledger entries: with the user paying, everyone else owes the user; else the user owes the payer. */
    public static List<Entry> fromSplit(List<SplitMath.Share> shares, String payer, String label, long at) {
        List<Entry> out = new ArrayList<>();
        if (payer == null) {
            for (SplitMath.Share s : shares) if (!s.me && s.amount > 0) out.add(new Entry(s.name, s.amount, label, at));
        } else {
            for (SplitMath.Share s : shares) if (s.me && s.amount > 0) out.add(new Entry(payer, -s.amount, label, at));
        }
        return out;
    }

    /** Net per person, in the order first seen; people who are square are left out. */
    public static Map<String, Double> balances(List<Entry> entries) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (Entry e : entries) {
            String key = keyFor(out, e.who);
            out.merge(key, e.amount, Double::sum);
        }
        out.entrySet().removeIf(en -> Math.abs(en.getValue()) < 0.5);
        return out;
    }

    /** What one person owes the user (negative: the user owes them). */
    public static double balance(List<Entry> entries, String who) {
        double t = 0;
        for (Entry e : entries) if (same(e.who, who)) t += e.amount;
        return t;
    }

    /** What the person's open entries were for: "dinner and the trip". */
    public static List<String> labels(List<Entry> entries, String who) {
        List<String> out = new ArrayList<>();
        for (Entry e : entries) {
            if (same(e.who, who) && e.amount > 0 && !e.label.isEmpty() && !out.contains(e.label)) out.add(e.label);
        }
        return out;
    }

    /**
     * The person paid (positive {@code amount}) or the user paid them back: {@code amount} NaN means
     * all of it, which clears that person. Returns the new list.
     */
    public static List<Entry> settle(List<Entry> entries, String who, double amount, boolean userPaid, long at) {
        List<Entry> out = new ArrayList<>(entries);
        if (Double.isNaN(amount)) {
            for (Iterator<Entry> it = out.iterator(); it.hasNext(); ) {
                Entry e = it.next();
                if (same(e.who, who)) it.remove();
            }
            return out;
        }
        String name = who;
        for (Entry e : entries) if (same(e.who, who)) name = e.who;
        out.add(new Entry(name, userPaid ? amount : -amount, "", at));
        if (Math.abs(balance(out, who)) < 0.5) return settle(out, who, Double.NaN, userPaid, at);
        return out;
    }

    /** The name as first written in the ledger ("Ravi Kumar" for "ravi"), or the name itself. */
    public static String known(List<Entry> entries, String who) {
        for (Entry e : entries) if (same(e.who, who)) return e.who;
        return who;
    }

    private static String keyFor(Map<String, Double> map, String who) {
        for (String k : map.keySet()) if (same(k, who)) return k;
        return who;
    }

    // ------------------------------------------------------------------ storage

    public static String encode(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        for (Entry e : entries) {
            sb.append(clean(e.who)).append('\t').append(e.amount).append('\t').append(clean(e.label)).append('\t').append(e.at).append('\n');
        }
        return sb.toString();
    }

    public static List<Entry> decode(String text) {
        List<Entry> out = new ArrayList<>();
        if (text == null) return out;
        for (String line : text.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 4) continue;
            try {
                out.add(new Entry(f[0], Double.parseDouble(f[1]), f[2], Long.parseLong(f[3])));
            } catch (NumberFormatException ignored) {
                // skip a damaged line
            }
        }
        return out;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ');
    }
}
