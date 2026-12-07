package com.example.voiceassistant.features.billplan;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.subscriptions.Services;
import com.example.voiceassistant.features.subscriptions.Subscription;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds one calendar-ordered plan from what the other features already find in the messages: the
 * bill reminders of {@code billdue}, the card statements of {@code expenses} and the recurring
 * charges of {@code subscriptions}. Nothing is stored here. Pure Java.
 */
public final class BillPlanner {
    private BillPlanner() {}

    /** Unpaid bills this many days late still belong in the plan. */
    static final int OVERDUE_DAYS = 30;

    public static final class Plan {
        public final LocalDate from, to;
        /** Everything due in the window (and unpaid things overdue), by date. */
        public final List<PlanItem> items = new ArrayList<>();
        public double total, paidTotal, unpaidTotal, autoTotal;
        public int paidCount, unpaidCount;
        /** Monday of the week with the most still to pay, or null. */
        public LocalDate heaviestWeek;
        public double heaviestWeekTotal;

        Plan(LocalDate from, LocalDate to) {
            this.from = from;
            this.to = to;
        }

        public List<PlanItem> unpaid() {
            List<PlanItem> out = new ArrayList<>();
            for (PlanItem i : items) if (!i.paid) out.add(i);
            return out;
        }

        /** What to pay by hand, in order: by due date (overdue first), then the costlier-to-miss first. */
        public List<PlanItem> payOrder() {
            List<PlanItem> out = new ArrayList<>();
            for (PlanItem i : items) if (!i.paid && !i.auto) out.add(i);
            out.sort(Comparator.comparing((PlanItem i) -> i.due).thenComparing(i -> -i.risk).thenComparing(i -> -i.amount));
            return out;
        }

        public List<PlanItem> autoDebits() {
            List<PlanItem> out = new ArrayList<>();
            for (PlanItem i : items) if (!i.paid && i.auto) out.add(i);
            return out;
        }
    }

    public static LocalDate monthStart(LocalDate day) {
        return day.withDayOfMonth(1);
    }

    public static LocalDate monthEnd(LocalDate day) {
        return day.with(TemporalAdjusters.lastDayOfMonth());
    }

    static int risk(String kind) {
        switch (kind) {
            case Billers.CARD:
            case "loan":
                return 3;
            case Billers.ELECTRICITY:
            case "insurance":
                return 2;
            default:
                return 1;
        }
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static PlanItem item(DueBill b) {
        String name;
        String nameTa;
        switch (b.kind) {
            case "loan":
                name = "loan EMI";
                nameTa = "கடன் EMI";
                break;
            case "insurance":
                name = "insurance premium";
                nameTa = "காப்பீட்டு பிரீமியம்";
                break;
            case Billers.CARD:
                name = "credit card bill";
                nameTa = "கிரெடிட் கார்டு பில்";
                break;
            default:
                name = b.name + " bill";
                nameTa = Billers.tamilName(b.name) + " பில்";
        }
        return new PlanItem(name, nameTa, b.amount, b.due, b.paid, PlanItem.Source.BILL, false, risk(b.kind));
    }

    static PlanItem item(CardBill b) {
        String bank = b.bank == null || b.bank.isEmpty() ? "" : (b.bank.length() <= 5 ? b.bank.toUpperCase(Locale.ROOT) : cap(b.bank)) + " ";
        return new PlanItem(bank + "credit card", bank + "கிரெடிட் கார்டு", b.total, b.due, b.paid, PlanItem.Source.CARD, false, 3);
    }

    /** {@code paidCharge}: the charge already taken on {@code s.last}, else the one coming on {@code s.next}. */
    static PlanItem item(Subscription s, boolean paidCharge) {
        int risk = s.kind == Services.Kind.EMI ? 3 : s.kind == Services.Kind.INSURANCE ? 2 : 0;
        String label = s.kind == Services.Kind.SIP && !s.name.toLowerCase(Locale.ROOT).contains("sip") ? s.name + " SIP"
                : s.kind == Services.Kind.EMI && !s.name.toLowerCase(Locale.ROOT).contains("emi") ? s.name + " EMI" : s.name;
        return new PlanItem(label, label, s.amount, paidCharge ? s.last : s.next, paidCharge, PlanItem.Source.RENEWAL, true, risk);
    }

    private static boolean sameCharge(PlanItem a, PlanItem b) {
        if (a.due == null || b.due == null || a.amount <= 0 || b.amount <= 0) return false;
        return Math.abs(a.amount - b.amount) < 1.5 && Math.abs(ChronoUnit.DAYS.between(a.due, b.due)) <= 5;
    }

    /**
     * The plan for {@code from}..{@code to}. Unpaid bills up to {@link #OVERDUE_DAYS} days late are
     * included even when they fall before {@code from}. A card statement replaces the plain
     * "credit card bill" reminder for the same days; a recurring charge that a bill reminder already
     * covers (same amount, within five days) is listed once.
     */
    public static Plan build(List<DueBill> bills, List<CardBill> cards, List<Subscription> subs, LocalDate from, LocalDate to, LocalDate today) {
        Plan p = new Plan(from, to);
        List<PlanItem> all = new ArrayList<>();
        for (CardBill b : cards) {
            if (b.due != null && wanted(b.due, b.paid, from, to, today)) all.add(item(b));
        }
        boolean anyCard = false;
        for (CardBill b : cards) anyCard |= b.due != null;
        for (DueBill b : bills) {
            if (b.due == null || !wanted(b.due, b.paid, from, to, today)) continue;
            PlanItem it = item(b);
            boolean duplicate = false;
            if (Billers.CARD.equals(b.kind)) {
                for (CardBill c : cards) {
                    if (c.due != null && Math.abs(ChronoUnit.DAYS.between(c.due, b.due)) <= 5) duplicate = true;
                }
                // The same statement seen by both scanners, with only one of them finding the date.
                if (!duplicate && anyCard && b.amount > 0) {
                    for (CardBill c : cards) if (Math.abs(c.total - b.amount) < 1.5) duplicate = true;
                }
            }
            for (PlanItem have : all) duplicate |= sameCharge(have, it) && have.source == PlanItem.Source.BILL && have.name.equals(it.name);
            if (!duplicate) all.add(it);
        }
        for (Subscription s : subs) {
            List<PlanItem> mine = new ArrayList<>();
            if (s.next != null && !s.next.isBefore(today) && !s.next.isBefore(from) && !s.next.isAfter(to)) mine.add(item(s, false));
            if (s.last != null && !s.last.isBefore(from) && !s.last.isAfter(to) && !s.last.isAfter(today)) mine.add(item(s, true));
            for (PlanItem it : mine) {
                boolean duplicate = false;
                for (PlanItem have : all) duplicate |= have.source != PlanItem.Source.RENEWAL && sameCharge(have, it);
                if (!duplicate) all.add(it);
            }
        }
        all.sort(Comparator.comparing((PlanItem i) -> i.due).thenComparing(i -> -i.risk));
        p.items.addAll(all);
        Map<LocalDate, Double> weeks = new LinkedHashMap<>();
        for (PlanItem i : all) {
            p.total += i.amount;
            if (i.paid) {
                p.paidTotal += i.amount;
                p.paidCount++;
                continue;
            }
            p.unpaidTotal += i.amount;
            p.unpaidCount++;
            if (i.auto) p.autoTotal += i.amount;
            LocalDate week = (i.due.isBefore(today) ? today : i.due).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            weeks.merge(week, i.amount, Double::sum);
        }
        if (weeks.size() > 1) {
            for (Map.Entry<LocalDate, Double> e : weeks.entrySet()) {
                if (e.getValue() > p.heaviestWeekTotal) {
                    p.heaviestWeekTotal = e.getValue();
                    p.heaviestWeek = e.getKey();
                }
            }
        }
        return p;
    }

    private static boolean wanted(LocalDate due, boolean paid, LocalDate from, LocalDate to, LocalDate today) {
        if (!due.isBefore(from) && !due.isAfter(to)) return true;
        return !paid && due.isBefore(today) && !due.isBefore(today.minusDays(OVERDUE_DAYS)) && !from.isAfter(today);
    }

    /** What the user has to work with this month. Unknown values are 0. */
    public static final class Money {
        /** The salary the user told Jarvis about, and the day of the month it arrives. */
        public final double salary;
        public final int salaryDay;
        /** This month's income and spending as told to the expense tracker. */
        public final double income, spent;
        public final double budget;

        public Money(double salary, int salaryDay, double income, double spent, double budget) {
            this.salary = salary;
            this.salaryDay = salaryDay;
            this.income = income;
            this.spent = spent;
            this.budget = budget;
        }
    }

    /** The next day the salary arrives, on or after {@code today}; null when the day isn't known. */
    public static LocalDate nextSalary(int salaryDay, LocalDate today) {
        if (salaryDay < 1 || salaryDay > 31) return null;
        LocalDate thisMonth = today.withDayOfMonth(Math.min(salaryDay, today.lengthOfMonth()));
        if (!thisMonth.isBefore(today)) return thisMonth;
        LocalDate next = today.plusMonths(1);
        return next.withDayOfMonth(Math.min(salaryDay, next.lengthOfMonth()));
    }

    /** Unpaid amount due before {@code day} (overdue included). */
    public static double unpaidBefore(Plan p, LocalDate day) {
        double sum = 0;
        for (PlanItem i : p.items) if (!i.paid && i.due.isBefore(day)) sum += i.amount;
        return sum;
    }
}
