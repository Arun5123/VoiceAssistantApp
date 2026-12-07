package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.features.money.Rupees;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** How spending and card bills are said out loud, in English and Tamil. Short and warm. Pure Java. */
public final class ExpenseText {
    private ExpenseText() {}

    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH);

    static String rs(double amount, boolean ta) {
        return Rupees.speak(Math.round(amount), ta);
    }

    private static String num(double amount) {
        return Rupees.format(Math.round(amount));
    }

    /** "today", "tomorrow", "on Friday", "on 20 November". */
    static String when(LocalDate due, LocalDate today, boolean ta) {
        long days = ChronoUnit.DAYS.between(today, due);
        if (ta) {
            if (days == 0) return "இன்று";
            if (days == 1) return "நாளை";
            if (days == -1) return "நேற்று";
            return DAY_MONTH.format(due) + " அன்று";
        }
        if (days == 0) return "today";
        if (days == 1) return "tomorrow";
        if (days == -1) return "yesterday";
        if (days > 1 && days < 7) return "on " + WEEKDAY.format(due);
        return "on " + DAY_MONTH.format(due);
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** "food 6,200, shopping 5,100 and fuel 3,000" (top {@code max}). */
    static String categories(Map<String, Double> byCategory, int max, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Double> e : byCategory.entrySet()) {
            if (parts.size() == max) break;
            parts.add(SpendCategories.label(e.getKey(), ta) + " " + num(e.getValue()));
        }
        return join(parts, ta);
    }

    static String join(List<String> parts, boolean ta) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String and = ta ? ", " : " and ";
        return String.join(", ", parts.subList(0, parts.size() - 1)) + and + parts.get(parts.size() - 1);
    }

    /** What a filter is about: "on food", "at Swiggy". */
    static String filterLabel(Spending.Filter f, boolean ta) {
        if (f.category != null) return ta ? SpendCategories.label(f.category, true) + " செலவு" : "on " + SpendCategories.label(f.category, false);
        if (f.term != null) return ta ? capitalize(f.term) + " இல்" : "at " + BankSms.tidy(f.term);
        return "";
    }

    /** "how much did I spend (on food) this month". */
    static String total(Spending.Summary s, String period, Spending.Filter f, boolean ta) {
        if (s.payments == 0 && s.refunds == 0) {
            if (!f.isNone()) {
                return ta ? period + " " + filterLabel(f, true) + " எதுவும் வங்கி மெசேஜ்களில் இல்லை."
                        : "I don't see any spending " + filterLabel(f, false) + " " + period + " in your bank messages.";
            }
            return ta ? period + " வங்கி மெசேஜ்களில் எந்த செலவும் இல்லை." : "No spending " + period + " in your bank messages.";
        }
        StringBuilder sb = new StringBuilder();
        if (!f.isNone()) {
            sb.append(ta ? capitalize(period) + " " + filterLabel(f, true) + " " + rs(s.total, true) + ", " + s.payments + " பரிவர்த்தனைகளில்."
                    : capitalize(period) + " you spent " + rs(s.total, false) + " " + filterLabel(f, false)
                    + ", in " + s.payments + (s.payments == 1 ? " payment." : " payments."));
        } else {
            sb.append(ta ? capitalize(period) + " மொத்தம் " + rs(s.total, true) + " செலவு, " + s.payments + " பரிவர்த்தனைகள்."
                    : capitalize(period) + " you've spent " + rs(s.total, false) + " across " + s.payments
                    + (s.payments == 1 ? " payment." : " payments."));
            if (s.byCategory.size() > 1) {
                sb.append(ta ? " அதிகம்: " + categories(s.byCategory, 3, true) + "."
                        : " Most of it went on " + categories(s.byCategory, 3, false) + ".");
            }
        }
        if (s.refunds > 0) {
            sb.append(ta ? " " + rs(s.refunds, true) + " ரீஃபண்ட் கழித்த பிறகு." : " That's after " + rs(s.refunds, false) + " of refunds.");
        }
        return sb.toString();
    }

    /** "where did my money go". */
    static String where(Spending.Summary s, String period, String topMerchant, boolean ta) {
        if (s.byCategory.isEmpty()) return total(s, period, Spending.Filter.NONE, ta);
        StringBuilder sb = new StringBuilder();
        List<String> parts = new ArrayList<>();
        for (Map.Entry<String, Double> e : s.byCategory.entrySet()) {
            if (parts.size() == 4) break;
            int pct = (int) Math.round(100 * e.getValue() / Math.max(1, s.total));
            parts.add(SpendCategories.label(e.getKey(), ta) + " " + num(e.getValue()) + (ta ? "" : " (" + pct + "%)"));
        }
        sb.append(ta ? capitalize(period) + " " + rs(s.total, true) + " செலவு. " + join(parts, true) + "."
                : capitalize(period) + " you spent " + rs(s.total, false) + ". The biggest share: " + join(parts, false) + ".");
        if (!topMerchant.isEmpty()) {
            sb.append(ta ? " அதிகமாக செலவு செய்தது " + topMerchant + " இல்." : " You spent the most with " + topMerchant + ".");
        }
        return sb.toString();
    }

    /** "my biggest expenses". */
    static String biggest(Spending.Summary s, String period, LocalDate today, ZoneId zone, boolean ta) {
        if (s.biggest.isEmpty()) return total(s, period, Spending.Filter.NONE, ta);
        List<String> parts = new ArrayList<>();
        for (Txn t : s.biggest) {
            if (parts.size() == 3) break;
            parts.add(payment(t, today, zone, ta));
        }
        return ta ? capitalize(period) + " பெரிய செலவுகள்: " + join(parts, true) + "."
                : "Your biggest payments " + period + ": " + join(parts, false) + ".";
    }

    /** "12,000 rupees to Ravi Kumar on 2 November". */
    static String payment(Txn t, LocalDate today, ZoneId zone, boolean ta) {
        LocalDate d = Instant.ofEpochMilli(t.at).atZone(zone).toLocalDate();
        String day = d.equals(today) ? (ta ? "இன்று" : "today") : d.equals(today.minusDays(1)) ? (ta ? "நேற்று" : "yesterday")
                : (ta ? DAY_MONTH.format(d) : "on " + DAY_MONTH.format(d));
        String who = t.merchant.isEmpty() ? "" : t.category.equals(SpendCategories.CASH) ? (ta ? "ATM" : "at an ATM")
                : t.category.equals(SpendCategories.TRANSFERS) ? (ta ? t.merchant + "க்கு" : "to " + t.merchant)
                : (ta ? t.merchant + " இல்" : "at " + t.merchant);
        if (ta) return day + " " + (who.isEmpty() ? "" : who + " ") + rs(t.amount, true);
        return rs(t.amount, false) + (who.isEmpty() ? "" : " " + who) + " " + day;
    }

    /** All of the day's warnings in one go. */
    static String warnings(List<SpendWarnings.Warning> ws, LocalDate today, ZoneId zone, boolean ta) {
        List<String> parts = new ArrayList<>();
        for (SpendWarnings.Warning w : ws) parts.add(warning(w, today, zone, ta));
        String head = ta ? "செலவு பற்றி ஒரு குறிப்பு: " : "A quick heads-up on spending: ";
        return head + String.join(" ", parts);
    }

    static String warning(SpendWarnings.Warning w, LocalDate today, ZoneId zone, boolean ta) {
        switch (w.kind) {
            case BIG_PAYMENT:
                return ta ? payment(w.txn, today, zone, true) + " செலுத்தப்பட்டது, வழக்கமாக " + rs(w.usual, true) + " தான்."
                        : capitalize(payment(w.txn, today, zone, false)) + " is much bigger than your usual "
                        + rs(w.usual, false) + ".";
            case CATEGORY_HIGH:
                return ta ? "இந்த மாதம் " + SpendCategories.label(w.category, true) + " செலவு " + rs(w.amount, true)
                        + ", வழக்கமான மாத சராசரி " + rs(w.usual, true) + "."
                        : "Your " + SpendCategories.label(w.category, false) + " spending this month is " + rs(w.amount, false)
                        + ", above your 3-month average of " + rs(w.usual, false) + ".";
            default:
                return ta ? "இன்று " + w.count + " சிறிய பேமெண்ட்கள், மொத்தம் " + rs(w.amount, true) + "."
                        : "You've made " + w.count + " small payments today, adding up to " + rs(w.amount, false) + ".";
        }
    }

    /** "your HDFC card bill (ending 4321) of 18,240 rupees". */
    static String cardWhat(CardBill b, boolean withLast4, boolean ta) {
        String card = b.bank.isEmpty() ? "" : b.bank + " ";
        String ending = withLast4 && !b.last4.isEmpty() ? (ta ? " (" + b.last4 + " இல் முடியும்)" : " ending " + b.last4) : "";
        String amount = b.total > 0 ? (ta ? " " + rs(b.total, true) : " of " + rs(b.total, false)) : "";
        return ta ? "உங்கள் " + card + "கிரெடிட் கார்டு" + ending + " பில்" + amount : "your " + card + "card" + ending + " bill" + amount;
    }

    /** "Your HDFC card bill of 18,240 rupees is due on Friday. The minimum due is 912 rupees." */
    static String cardLine(CardBill b, LocalDate today, boolean withLast4, boolean ta) {
        String what = cardWhat(b, withLast4, ta);
        StringBuilder sb = new StringBuilder();
        if (b.due == null) {
            sb.append(ta ? what + " செலுத்த வேண்டியுள்ளது." : capitalize(what) + " is waiting to be paid.");
        } else if (b.due.isBefore(today)) {
            sb.append(ta ? what + " " + when(b.due, today, true) + " கட்ட வேண்டியது, இன்னும் கட்டியதாகத் தெரியவில்லை."
                    : capitalize(what) + " was due " + when(b.due, today, false) + ", and I don't see a payment yet.");
        } else {
            sb.append(ta ? what + " " + when(b.due, today, true) + " கட்ட வேண்டும்."
                    : capitalize(what) + " is due " + when(b.due, today, false) + ".");
        }
        if (b.minimum > 0) sb.append(ta ? " குறைந்தபட்சம் " + rs(b.minimum, true) + "." : " The minimum due is " + rs(b.minimum, false) + ".");
        return sb.toString();
    }

    static String cardPaidLine(CardBill b, LocalDate today, boolean withLast4, boolean ta) {
        String what = cardWhat(b, withLast4, ta);
        String due = b.due == null ? "" : ta ? " (" + when(b.due, today, true) + ")" : " (due " + when(b.due, today, false) + ")";
        return ta ? what + due + " கட்டப்பட்டுவிட்டது." : capitalize(what) + due + " is already paid.";
    }

    /** True when two bills share a bank, so the last 4 digits tell them apart. */
    static boolean needLast4(List<CardBill> bills) {
        for (int i = 0; i < bills.size(); i++) {
            for (int j = i + 1; j < bills.size(); j++) {
                if (bills.get(i).bank.equalsIgnoreCase(bills.get(j).bank)) return true;
            }
        }
        return false;
    }
}
