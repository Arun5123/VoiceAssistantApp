package com.example.voiceassistant.features.companion.dues;

import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.billplan.BillPlanner;
import com.example.voiceassistant.features.billplan.PlanItem;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.subscriptions.Subscription;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * The pure part of the dues report: buckets the unpaid items that {@link BillPlanner} already builds from the
 * bill, card and subscription scans into overdue / this week / next week / later, and adds up the known
 * balances. No Android, no clock: the caller passes "today". Pure Java.
 */
public final class DuesCore {
    private DuesCore() {}

    public static final String OVERDUE = "overdue";
    public static final String THIS_WEEK = "this week";
    public static final String NEXT_WEEK = "next week";
    public static final String LATER = "later";

    /** Unpaid bills this many days late are still listed (same rule as the bill planner). */
    static final int OVERDUE_DAYS = 30;
    /** How far ahead "later" reaches. */
    static final int HORIZON_DAYS = 730;

    /** One account's balance as the report needs it. {@code amount} is NaN when no clear figure is known. */
    public static final class Balance {
        public final String name;
        public final double amount;
        /** When the balance message arrived (epoch millis), 0 when unknown. */
        public final long statedAt;
        /** Negative, or a jump the messages don't explain: shown to the user but never added up. */
        public final boolean flagged;

        public Balance(String name, double amount, long statedAt, boolean flagged) {
            this.name = name == null ? "" : name;
            this.amount = amount;
            this.statedAt = statedAt;
            this.flagged = flagged;
        }

        public boolean known() {
            return !flagged && !Double.isNaN(amount);
        }
    }

    /** Every unpaid item, bucketed, in due-date order. */
    public static List<DuesReport.Line> lines(List<DueBill> bills, List<CardBill> cards, List<Subscription> subs,
                                              LocalDate today, ZoneId zone) {
        List<DuesReport.Line> out = new ArrayList<>();
        if (today == null || zone == null) return out;
        BillPlanner.Plan plan = BillPlanner.build(bills, cards, subs, today.minusDays(OVERDUE_DAYS),
                today.plusDays(HORIZON_DAYS), today);
        LocalDate endThisWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        LocalDate endNextWeek = endThisWeek.plusDays(7);
        for (PlanItem i : plan.unpaid()) {
            if (i.due == null) continue;
            String bucket = bucket(i.due, today, endThisWeek, endNextWeek);
            long paise = Math.round(i.amount * 100);
            long dueMillis = i.due.atStartOfDay(zone).toInstant().toEpochMilli();
            out.add(new DuesReport.Line(i.name, paise, dueMillis, bucket, source(i.source)));
        }
        return out;
    }

    /** Which bucket a due date falls in. "This week" runs until Sunday. */
    static String bucket(LocalDate due, LocalDate today, LocalDate endThisWeek, LocalDate endNextWeek) {
        if (due.isBefore(today)) return OVERDUE;
        if (!due.isAfter(endThisWeek)) return THIS_WEEK;
        if (!due.isAfter(endNextWeek)) return NEXT_WEEK;
        return LATER;
    }

    static String source(PlanItem.Source s) {
        if (s == PlanItem.Source.CARD) return "card statement SMS";
        if (s == PlanItem.Source.RENEWAL) return "auto-debit";
        return "bill SMS";
    }

    /** The sum of the balances that can be added up, in rupees. */
    public static double knownTotal(List<Balance> balances) {
        double sum = 0;
        for (Balance b : balances) if (b.known()) sum += b.amount;
        return sum;
    }

    /** Sum of the amounts of these lines, in paise. Lines with no amount count as 0. */
    public static long paise(List<DuesReport.Line> lines) {
        long sum = 0;
        for (DuesReport.Line l : lines) sum += l.amountPaise;
        return sum;
    }

    public static List<DuesReport.Line> inBucket(List<DuesReport.Line> lines, String bucket) {
        List<DuesReport.Line> out = new ArrayList<>();
        for (DuesReport.Line l : lines) if (bucket.equals(l.bucket)) out.add(l);
        return out;
    }
}
