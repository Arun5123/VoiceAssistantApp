package com.example.voiceassistant.features.expenses;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Spending that looks unusual: one payment far above the usual size, a category running over its
 * 3-month average this month, or many small payments in one day. Pure Java; the alarm decides how
 * often to say it (at most once a day).
 */
public final class SpendWarnings {
    private SpendWarnings() {}

    public enum Kind { BIG_PAYMENT, CATEGORY_HIGH, MANY_SMALL }

    /** Smallest payment that can count as unusually big. */
    static final double BIG_MIN = 3000;
    /** How many times the usual (median) payment a big one is. */
    static final double BIG_TIMES = 5;
    /** Payments needed in the last 90 days before "usual" means anything. */
    static final int HISTORY_MIN = 10;
    /** A category this much over its average, and by at least {@link #CATEGORY_MIN_EXTRA} rupees. */
    static final double CATEGORY_TIMES = 1.3;
    static final double CATEGORY_MIN_EXTRA = 1000;
    /** "Small" payments, and how many in a day is a lot. */
    static final double SMALL_MAX = 200;
    static final int SMALL_COUNT = 6;

    public static final class Warning {
        public final Kind kind;
        /** Remembered so the same warning is never given twice. */
        public final String key;
        /** BIG_PAYMENT: the payment. */
        public final Txn txn;
        /** CATEGORY_HIGH: the category. */
        public final String category;
        /** BIG_PAYMENT: its amount; CATEGORY_HIGH: spent this month; MANY_SMALL: their total. */
        public final double amount;
        /** BIG_PAYMENT: the usual payment; CATEGORY_HIGH: the 3-month average. */
        public final double usual;
        /** MANY_SMALL: how many. */
        public final int count;

        Warning(Kind kind, String key, Txn txn, String category, double amount, double usual, int count) {
            this.kind = kind;
            this.key = key;
            this.txn = txn;
            this.category = category;
            this.amount = amount;
            this.usual = usual;
            this.count = count;
        }
    }

    /**
     * Warnings about payments made on {@code day} (and this month so far, for categories), leaving
     * out the ones in {@code given}. {@code txns} should reach back at least four months.
     */
    public static List<Warning> find(List<Txn> txns, LocalDate day, ZoneId zone, Collection<String> given) {
        long dayStart = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long dayEnd = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Warning> out = new ArrayList<>();
        out.addAll(bigPayments(txns, dayStart, dayEnd));
        out.addAll(categoriesHigh(txns, day, zone));
        Warning small = manySmall(txns, day, dayStart, dayEnd);
        if (small != null) out.add(small);
        List<Warning> fresh = new ArrayList<>();
        for (Warning w : out) if (!given.contains(w.key)) fresh.add(w);
        return fresh;
    }

    static List<Warning> bigPayments(List<Txn> txns, long from, long to) {
        List<Txn> history = new ArrayList<>();
        long since = from - 90L * 86_400_000L;
        for (Txn t : txns) if (t.isDebit() && t.at >= since && t.at < from) history.add(t);
        List<Warning> out = new ArrayList<>();
        if (history.size() < HISTORY_MIN) return out;
        double median = median(history);
        for (Txn t : txns) {
            if (!t.isDebit() || t.at < from || t.at >= to) continue;
            if (t.amount < BIG_MIN || t.amount < BIG_TIMES * median) continue;
            if (recurring(t, history)) continue; // rent, EMI, school fees: big but expected
            out.add(new Warning(Kind.BIG_PAYMENT, "big|" + t.at + "|" + Math.round(t.amount), t, t.category,
                    t.amount, median, 1));
        }
        return out;
    }

    /** An earlier payment to the same payee of a similar size. */
    private static boolean recurring(Txn t, List<Txn> history) {
        if (t.merchant.isEmpty()) return false;
        for (Txn h : history) {
            if (h.merchant.equalsIgnoreCase(t.merchant) && h.amount >= 0.7 * t.amount) return true;
        }
        return false;
    }

    private static double median(List<Txn> list) {
        double[] a = new double[list.size()];
        for (int i = 0; i < a.length; i++) a[i] = list.get(i).amount;
        java.util.Arrays.sort(a);
        int n = a.length;
        return n % 2 == 1 ? a[n / 2] : (a[n / 2 - 1] + a[n / 2]) / 2;
    }

    static List<Warning> categoriesHigh(List<Txn> txns, LocalDate day, ZoneId zone) {
        List<Warning> out = new ArrayList<>();
        LocalDate monthStart = day.withDayOfMonth(1);
        long thisFrom = millis(monthStart, zone);
        long thisTo = millis(day.plusDays(1), zone);
        long pastFrom = millis(monthStart.minusMonths(3), zone);
        // Only when the messages really go back three months (a new phone has less).
        long earliest = Long.MAX_VALUE;
        for (Txn t : txns) earliest = Math.min(earliest, t.at);
        if (earliest > pastFrom + 7L * 86_400_000L) return out;
        Map<String, Double> now = new LinkedHashMap<>();
        Map<String, Double> past = new LinkedHashMap<>();
        for (Txn t : txns) {
            if (t.category.equals(SpendCategories.TRANSFERS) || t.category.equals(SpendCategories.OTHER)) continue;
            if (t.at >= thisFrom && t.at < thisTo) now.merge(t.category, t.signed(), Double::sum);
            else if (t.at >= pastFrom && t.at < thisFrom) past.merge(t.category, t.signed(), Double::sum);
        }
        for (Map.Entry<String, Double> e : now.entrySet()) {
            double avg = past.getOrDefault(e.getKey(), 0.0) / 3;
            double spent = e.getValue();
            if (avg <= 0 || spent < avg * CATEGORY_TIMES || spent - avg < CATEGORY_MIN_EXTRA) continue;
            out.add(new Warning(Kind.CATEGORY_HIGH, "cat|" + e.getKey() + "|" + monthStart.getYear() + "-"
                    + monthStart.getMonthValue(), null, e.getKey(), spent, avg, 0));
        }
        out.sort((a, b) -> Double.compare(b.amount - b.usual, a.amount - a.usual));
        return out;
    }

    static Warning manySmall(List<Txn> txns, LocalDate day, long from, long to) {
        int count = 0;
        double sum = 0;
        for (Txn t : txns) {
            if (!t.isDebit() || t.at < from || t.at >= to || t.amount > SMALL_MAX) continue;
            count++;
            sum += t.amount;
        }
        if (count < SMALL_COUNT) return null;
        return new Warning(Kind.MANY_SMALL, "small|" + day, null, null, sum, 0, count);
    }

    private static long millis(LocalDate d, ZoneId zone) {
        return d.atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /** The day a payment was made. */
    static LocalDate dayOf(long at, ZoneId zone) {
        return Instant.ofEpochMilli(at).atZone(zone).toLocalDate();
    }

    /** Keys still worth keeping: from the last 70 days (days and months are in the key or the payment time). */
    public static List<String> prune(Collection<String> keys, long now) {
        List<String> out = new ArrayList<>();
        ZonedDateTime cut = Instant.ofEpochMilli(now).atZone(ZoneId.of("UTC")).minusDays(70);
        for (String k : keys) {
            try {
                String[] p = k.split("\\|");
                if (p[0].equals("big") && Long.parseLong(p[1]) >= cut.toInstant().toEpochMilli()) out.add(k);
                else if (p[0].equals("small") && !LocalDate.parse(p[1]).isBefore(cut.toLocalDate())) out.add(k);
                else if (p[0].equals("cat")) {
                    String[] ym = p[2].split("-");
                    if (!LocalDate.of(Integer.parseInt(ym[0]), Integer.parseInt(ym[1]), 1).isBefore(cut.toLocalDate().withDayOfMonth(1))) {
                        out.add(k);
                    }
                }
            } catch (RuntimeException ignored) {
                // garbage: drop it
            }
        }
        return out;
    }
}
