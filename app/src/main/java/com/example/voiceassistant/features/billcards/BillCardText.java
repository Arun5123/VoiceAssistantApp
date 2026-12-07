package com.example.voiceassistant.features.billcards;

import com.example.voiceassistant.features.money.Rupees;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** Everything said or shown about bills, English and Tamil: card lines, days left, masked ids, the spoken summary. Pure Java. */
public final class BillCardText {
    private BillCardText() {}

    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter SPOKEN = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    /** The most bills read out aloud; the pop-up shows all. */
    static final int SPOKEN_MAX = 3;

    static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    /** "5 Dec", or "no date" when unknown. */
    public static String dueText(LocalDate due, boolean ta) {
        return due == null ? t(ta, "தேதி தெரியவில்லை", "no date") : DAY_MONTH.format(due);
    }

    /** "today", "tomorrow", "in 5 days", "2 days overdue"; "" when there is no date. */
    public static String daysLeft(LocalDate due, LocalDate today, boolean ta) {
        if (due == null || today == null) return "";
        long d = ChronoUnit.DAYS.between(today, due);
        if (d == 0) return t(ta, "இன்று", "today");
        if (d == 1) return t(ta, "நாளை", "tomorrow");
        if (d > 1) return t(ta, d + " நாட்களில்", "in " + d + " days");
        if (d == -1) return t(ta, "1 நாள் தாமதம்", "1 day overdue");
        return t(ta, (-d) + " நாட்கள் தாமதம்", (-d) + " days overdue");
    }

    /** "Rs 1,240" or "amount not known". */
    public static String amountText(double amount, boolean ta) {
        return amount > 0 ? "Rs " + Rupees.format(amount) : t(ta, "தொகை தெரியவில்லை", "amount not known");
    }

    /** The id with all but the last four characters hidden when the phone is locked; the full id when unlocked; "" for none. */
    public static String idText(String id, boolean locked) {
        if (id == null || id.isEmpty()) return "";
        if (!locked) return id;
        String plain = id.replaceAll("[^A-Za-z0-9]", "");
        String last = plain.length() <= 4 ? "" : plain.substring(plain.length() - 4);
        return "••••" + last;
    }

    /** The amount as the clipboard gets it: "1240" or "1240.50" (no commas, so a form field takes it). */
    public static String clipAmount(double amount) {
        if (amount <= 0) return "";
        return amount == Math.rint(amount) ? Long.toString((long) amount) : String.format(Locale.ROOT, "%.2f", amount);
    }

    /** The one-line title of a card: "Electricity . TNEB". */
    public static String title(PendingBill b, boolean ta) {
        String type = BillTypes.label(b.type, b.recharge, ta);
        return b.biller.isEmpty() || b.biller.equalsIgnoreCase(type) ? type : type + " · " + b.biller;
    }

    /** What the due date means: a recharge says "valid until". */
    public static String dueLabel(PendingBill b, boolean ta) {
        return b.recharge ? t(ta, "வேலிடிட்டி முடிவு", "Valid until") : t(ta, "கடைசி தேதி", "Due");
    }

    /** One spoken sentence about a bill. Money is left out when {@code locked}. */
    public static String spokenLine(PendingBill b, LocalDate today, boolean locked, boolean ta) {
        String what;
        if (b.recharge) {
            what = ta ? BillTypes.label(b.type, true, true) : (b.biller.isEmpty() ? "" : b.biller + " ")
                    + BillTypes.label(b.type, true, false).toLowerCase(Locale.ROOT);
            what = what.trim();
        } else if (b.auto || b.biller.isEmpty() || BillTypes.CARD.equals(b.type) && b.biller.toLowerCase(Locale.ROOT).contains("credit card")) {
            what = b.biller.isEmpty() ? BillTypes.label(b.type, false, ta).toLowerCase(Locale.ROOT) : b.biller;
        } else {
            what = ta ? b.biller + " " + BillTypes.label(b.type, ta) + " பில்" : b.biller + " " + BillTypes.label(b.type, false).toLowerCase(Locale.ROOT) + " bill";
        }
        String money = locked || b.amount <= 0 ? "" : " " + Rupees.speak(b.amount, ta);
        String when = b.due == null ? "" : " " + (b.recharge ? t(ta, "வேலிடிட்டி ", "valid until ") : t(ta, "கடைசி தேதி ", "due "))
                + spokenWhen(b.due, today, ta);
        return what + money + when;
    }

    private static String spokenWhen(LocalDate due, LocalDate today, boolean ta) {
        long d = ChronoUnit.DAYS.between(today, due);
        if (d == 0 || d == 1 || d == -1) return daysLeft(due, today, ta);
        return d < 0 ? SPOKEN.format(due) + t(ta, " (தாமதம்)", ", overdue") : SPOKEN.format(due);
    }

    /** The spoken answer to "any pending bills". Nothing is said about amounts on a locked phone. */
    public static String summary(List<PendingBill> bills, LocalDate today, boolean locked, boolean ta) {
        if (bills == null || bills.isEmpty()) {
            return t(ta, "நிலுவையில் உள்ள பில் எதுவும் இல்லை.", "I don't see any pending bills.");
        }
        int n = bills.size();
        String count = t(ta, n + " பில் நிலுவையில் உள்ளது.", n == 1 ? "You have 1 pending bill." : "You have " + n + " pending bills.");
        if (locked) {
            return count + " " + t(ta, "தொகையை பார்க்க போனை அன்லாக் செய்யுங்கள்.", "Unlock your phone to see the details.");
        }
        StringBuilder sb = new StringBuilder(count).append(' ');
        int shown = Math.min(n, SPOKEN_MAX);
        for (int i = 0; i < shown; i++) {
            sb.append(spokenLine(bills.get(i), today, false, ta)).append(i < shown - 1 ? "; " : ".");
        }
        if (n > shown) sb.append(' ').append(t(ta, "மீதி " + (n - shown) + " பாப்-அப்பில் உள்ளன.", (n - shown) + " more in the pop-up."));
        return sb.toString();
    }

    /** The answer to "when is my recharge due". */
    public static String rechargeSummary(List<PendingBill> recharges, LocalDate today, boolean locked, boolean ta) {
        if (recharges == null || recharges.isEmpty()) {
            return t(ta, "ரீசார்ஜ் முடிவு தேதி எதுவும் மெசேஜ்களில் இல்லை.", "I don't see a recharge due in your messages.");
        }
        StringBuilder sb = new StringBuilder();
        int shown = Math.min(recharges.size(), SPOKEN_MAX);
        for (int i = 0; i < shown; i++) sb.append(spokenLine(recharges.get(i), today, locked, ta)).append(i < shown - 1 ? "; " : ".");
        return sb.toString();
    }

    /** What is said after a payment app is opened. */
    public static String openedLine(String appLabel, boolean hasId, boolean ta) {
        if (hasId) {
            return t(ta, "பில் எண்ணும் தொகையும் காப்பி ஆகிவிட்டது. " + appLabel + " திறக்கிறேன்; அங்கே நீங்களே தேர்ந்தெடுத்து செலுத்துங்கள்.",
                    "Bill number and amount are copied. Opening " + appLabel + "; you choose the biller and pay there.");
        }
        return t(ta, "தொகை காப்பி ஆகிவிட்டது. " + appLabel + " திறக்கிறேன்; அங்கே நீங்களே செலுத்துங்கள்.",
                "The amount is copied. Opening " + appLabel + "; you pay there yourself.");
    }
}
