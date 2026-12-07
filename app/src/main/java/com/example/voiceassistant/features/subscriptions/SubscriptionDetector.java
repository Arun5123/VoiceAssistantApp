package com.example.voiceassistant.features.subscriptions;

import com.example.voiceassistant.features.billdue.Billers;
import com.example.voiceassistant.features.expenses.SpendCategories;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds recurring charges in a year of payments: the same payee, a similar amount (within 20%, so a
 * price rise still counts) and a steady weekly, monthly, quarterly or yearly rhythm. Known services
 * (Netflix, Spotify, Airtel...) need two charges, or one for a streaming plan or an insurance
 * premium (marked as a guess); unknown payees need three. Food, groceries, fuel, travel, shopping,
 * people, utility bills (electricity, water, gas) and card bill payments are never subscriptions. A charge
 * that stopped (well past its next date) has ended. Pure Java.
 */
public final class SubscriptionDetector {
    private SubscriptionDetector() {}

    /** Categories of everyday spending that repeat without being subscriptions. */
    private static final Set<String> EVERYDAY = new HashSet<>(Arrays.asList(SpendCategories.FOOD, SpendCategories.GROCERIES,
            SpendCategories.FUEL, SpendCategories.TRAVEL, SpendCategories.SHOPPING, SpendCategories.HEALTH,
            SpendCategories.CASH, SpendCategories.TRANSFERS));
    private static final Set<String> UTILITIES = new HashSet<>(Arrays.asList(Billers.ELECTRICITY, "water", "gas"));

    private static final java.util.regex.Pattern CARD_SPEND = java.util.regex.Pattern.compile(
            "\\b(?:credit|debit|bank)? ?card\\b.{0,60}\\b(?:at|on)\\b|\\bspent\\b.{0,40}\\bcard\\b");

    /** Paying a credit card bill. */
    private static final java.util.regex.Pattern CARD_BILL = java.util.regex.Pattern.compile(
            "\\b(?:towards|for|to)\\s+(?:your\\s+)?(?:[a-z]+\\s+){0,3}?credit\\s*card|\\bcredit card (?:bill )?payment"
            + "|\\bpayment\\b.{0,40}\\breceived\\b.{0,60}\\bcard\\b");

    private static final java.util.regex.Pattern NOT_SUBSCRIPTION = java.util.regex.Pattern.compile(
            "(?i)\\b(?:atm|cash|withdrawal|withdrawn|nwd|pharm|pharma|pharmacy|pharmacies|medicals?|chemists?|druggists?|hospital|clinic)\\b");

    private static final class Charge {
        final LocalDate day;
        final double amount;

        Charge(LocalDate day, double amount) {
            this.day = day;
            this.amount = amount;
        }
    }

    /** Recurring charges still running on {@code today}, costliest a month first; {@code ignored} keys are left out. */
    public static List<Subscription> detect(Collection<PaymentSms.Payment> payments, LocalDate today, ZoneId zone,
                                            Set<String> ignored) {
        Map<String, List<Charge>> groups = new LinkedHashMap<>();
        Map<String, Services.Kind> kinds = new LinkedHashMap<>();
        List<PaymentSms.Payment> sorted = new ArrayList<>(payments);
        sorted.sort(Comparator.comparingLong(p -> p.at));
        for (PaymentSms.Payment p : sorted) {
            String name = nameOf(p);
            if (name.isEmpty()) continue;
            if (ignored != null && ignored.contains(Subscription.key(name))) continue;
            Services.Kind kind = Services.kindOf(name);
            kinds.put(name, kind == null ? Services.Kind.SUBSCRIPTION : kind);
            LocalDate day = Instant.ofEpochMilli(p.at).atZone(zone).toLocalDate();
            groups.computeIfAbsent(name, k -> new ArrayList<>()).add(new Charge(day, p.amount));
        }
        List<Subscription> out = new ArrayList<>();
        for (Map.Entry<String, List<Charge>> e : groups.entrySet()) {
            String name = e.getKey();
            Subscription s = judge(name, kinds.get(name), Services.kindOf(name) != null, e.getValue(), today);
            if (s != null) out.add(s);
        }
        out.sort(Comparator.comparingDouble(Subscription::perMonth).reversed());
        return out;
    }

    /** The recurring payee a payment belongs to, or "" when it can't be a subscription. */
    static String nameOf(PaymentSms.Payment p) {
        String known = Services.nameIn(p.haystack());
        if (!known.isEmpty()) {
            // Paying the credit card bill of an "Airtel Axis" card isn't an Airtel recharge.
            if (CARD_BILL.matcher(p.text).find() && Services.kindOf(known) == Services.Kind.RECHARGE) return "";
            return known;
        }
        if (p.payee.trim().length() < 3) return "";
        if (UTILITIES.contains(Billers.ofMessage(p.text)) || UTILITIES.contains(Billers.canonical(p.payee))
                || CARD_BILL.matcher(p.text).find()) return "";
        // Cash from an ATM and medicine shops repeat without being subscriptions.
        if (NOT_SUBSCRIPTION.matcher(p.payee).find()) return "";
        String cat = SpendCategories.ofMerchant(p.payee);
        if (EVERYDAY.contains(cat)) return "";
        // A UPI payee with a person's name is a person; a card is only ever used at a shop.
        if (SpendCategories.looksLikePerson(p.payee) && !CARD_SPEND.matcher(p.text).find()) return "";
        return p.payee.trim();
    }

    static Subscription judge(String name, Services.Kind kind, boolean known, List<Charge> all, LocalDate today) {
        List<Charge> charges = oncePerDay(all);
        if (charges.isEmpty()) return null;
        Charge latest = charges.get(charges.size() - 1);
        List<Charge> alike = new ArrayList<>();
        for (Charge c : charges) {
            if (Math.abs(c.amount - latest.amount) <= Math.max(0.2 * latest.amount, 30)) alike.add(c);
        }
        int n = alike.size();
        Subscription.Cadence cadence;
        int planDays = 0;
        boolean guessed = false;
        if (n == 1) {
            if (!known || kind == Services.Kind.RECHARGE) return null;
            guessed = true;
            if (kind == Services.Kind.INSURANCE) cadence = Subscription.Cadence.YEARLY;
            else if (kind == Services.Kind.SUBSCRIPTION && Services.yearlyPlan(name) && latest.amount >= 899) cadence = Subscription.Cadence.YEARLY;
            else cadence = Subscription.Cadence.MONTHLY;
        } else {
            if (!known && n < 3) return null;
            List<Long> gaps = new ArrayList<>();
            for (int i = 1; i < n; i++) gaps.add(ChronoUnit.DAYS.between(alike.get(i - 1).day, alike.get(i).day));
            double median = median(gaps);
            cadence = cadenceOf(median);
            if (cadence == null) return null;
            int fitting = 0;
            for (long g : gaps) if (fits(g, cadence)) fitting++;
            if (fitting < Math.ceil(0.6 * gaps.size())) return null;
            if (kind == Services.Kind.RECHARGE && steady(gaps, median) && (median < 29.5 || median > 31.5)
                    && cadence != Subscription.Cadence.YEARLY) {
                planDays = (int) Math.round(median); // 28-day and 84-day prepaid plans
            }
        }
        LocalDate last = latest.day;
        LocalDate next = next(last, cadence, planDays);
        if (today.isAfter(next.plusDays(grace(cadence)))) return null; // it stopped
        if (guessed && cadence == Subscription.Cadence.MONTHLY && today.isAfter(last.plusDays(40))) return null;
        return new Subscription(name, kind, latest.amount, cadence, planDays, last, next, n, guessed);
    }

    /** Two debits on one day (a retry, a duplicate SMS) count once; the larger is kept. */
    private static List<Charge> oncePerDay(List<Charge> all) {
        Map<LocalDate, Charge> byDay = new LinkedHashMap<>();
        for (Charge c : all) {
            Charge before = byDay.get(c.day);
            if (before == null || c.amount > before.amount) byDay.put(c.day, c);
        }
        List<Charge> out = new ArrayList<>(byDay.values());
        out.sort(Comparator.comparing(c -> c.day));
        return out;
    }

    static Subscription.Cadence cadenceOf(double medianDays) {
        if (medianDays >= 5 && medianDays <= 9) return Subscription.Cadence.WEEKLY;
        if (medianDays >= 24 && medianDays <= 36) return Subscription.Cadence.MONTHLY;
        if (medianDays >= 80 && medianDays <= 100) return Subscription.Cadence.QUARTERLY;
        if (medianDays >= 345 && medianDays <= 385) return Subscription.Cadence.YEARLY;
        return null;
    }

    private static boolean fits(long gap, Subscription.Cadence c) {
        switch (c) {
            case WEEKLY: return gap >= 5 && gap <= 9;
            case MONTHLY: return gap >= 24 && gap <= 36;
            case QUARTERLY: return gap >= 80 && gap <= 100;
            default: return gap >= 345 && gap <= 385;
        }
    }

    private static boolean steady(List<Long> gaps, double median) {
        for (long g : gaps) if (Math.abs(g - median) > 2) return false;
        return true;
    }

    static LocalDate next(LocalDate last, Subscription.Cadence c, int planDays) {
        if (planDays > 0) return last.plusDays(planDays);
        switch (c) {
            case WEEKLY: return last.plusDays(7);
            case MONTHLY: return last.plusMonths(1);
            case QUARTERLY: return last.plusMonths(3);
            default: return last.plusYears(1);
        }
    }

    private static int grace(Subscription.Cadence c) {
        switch (c) {
            case WEEKLY: return 4;
            case MONTHLY: return 10;
            case QUARTERLY: return 20;
            default: return 40;
        }
    }

    private static double median(List<Long> values) {
        List<Long> v = new ArrayList<>(values);
        Collections.sort(v);
        int n = v.size();
        return n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2.0;
    }

    /** Renewals from {@code from} to {@code to} (inclusive), soonest first. */
    public static List<Subscription> renewingBetween(List<Subscription> subs, LocalDate from, LocalDate to) {
        List<Subscription> out = new ArrayList<>();
        for (Subscription s : subs) {
            if (!s.next.isBefore(from) && !s.next.isAfter(to)) out.add(s);
        }
        out.sort(Comparator.comparing(s -> s.next));
        return out;
    }

    /** The subscription a spoken name means ("netflix", "the gym"), or null. */
    public static Subscription find(List<Subscription> subs, String spoken) {
        if (spoken == null || spoken.trim().isEmpty()) return null;
        String known = Services.spoken(spoken);
        String key = Subscription.key(known.isEmpty() ? spoken : known);
        for (Subscription s : subs) if (s.key().equals(key)) return s;
        for (Subscription s : subs) if (!key.isEmpty() && (s.key().contains(key) || key.contains(s.key()))) return s;
        return null;
    }
}
