package com.example.voiceassistant.features.missed;

import com.example.voiceassistant.features.sms.SmsParser;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Bills from the SMS inbox that fall due in the next few days: one per biller (the newest
 * message wins), leaving out bills a later "payment received" message has settled.
 */
final class BillDigest {
    private BillDigest() {}

    static final class Due {
        final String biller;
        final double amount; // 0 when the SMS didn't say
        final LocalDate date;

        Due(String biller, double amount, LocalDate date) {
            this.biller = biller;
            this.amount = amount;
            this.date = date;
        }
    }

    private static final Pattern PAID = Pattern.compile(
            "(?i)\\b(paid|received|successful(?:ly)?|thank you for (?:the |your )?payment)\\b");

    private static final Pattern ABOUT_BILL = Pattern.compile("(?i)\\b(bill|payment|recharge|dues?)\\b");

    /** {@code newestFirst} as the inbox returns it; bills due from {@code today} to {@code today + days}. */
    static List<Due> dueSoon(List<Report.Sms> newestFirst, LocalDate today, int days, ZoneId zone) {
        List<Due> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < newestFirst.size(); i++) {
            Report.Sms m = newestFirst.get(i);
            SmsParser.Bill b = SmsParser.bill(m.sender, m.body);
            if (b == null || b.dueDate.isEmpty() || b.biller.isEmpty()) continue;
            String key = b.biller.toLowerCase(Locale.ROOT);
            if (!seen.add(key)) continue; // an older message about the same bill
            LocalDate received = Instant.ofEpochMilli(m.at).atZone(zone).toLocalDate();
            LocalDate due = DueDates.parse(b.dueDate, received);
            if (due == null || due.isBefore(today) || due.isAfter(today.plusDays(days))) continue;
            if (paidLater(newestFirst, i, key, m.sender)) continue;
            out.add(new Due(b.biller, b.amount, due));
        }
        out.sort((a, b) -> a.date.compareTo(b.date));
        return out;
    }

    /**
     * A newer message naming the biller as a whole word, or a bill payment from the same sender,
     * that says it was paid. Whole words, so a short biller like "Eb" or "Vi" isn't found in "debited" or "via UPI".
     */
    private static boolean paidLater(List<Report.Sms> newestFirst, int index, String biller, String sender) {
        Pattern named = Pattern.compile("(?i)\\b" + Pattern.quote(biller) + "\\b");
        String from = senderKey(sender);
        for (int j = 0; j < index; j++) {
            Report.Sms later = newestFirst.get(j);
            // A bank sends all sorts: from the same sender only a bill payment counts, not "Rs 500 received".
            boolean same = !from.isEmpty() && from.equals(senderKey(later.sender)) && ABOUT_BILL.matcher(later.body).find();
            if ((same || named.matcher(later.body).find()) && PAID.matcher(later.body).find()) return true;
        }
        return false;
    }

    /** "VM-TNEBLT", "AD-TNEBLT-S" -> "tneblt": the same business whatever the route prefix. */
    static String senderKey(String sender) {
        if (sender == null || sender.replaceAll("[\\s+-]", "").matches("\\d{6,}")) return ""; // a person, not a biller
        return sender.trim().replaceAll("^[A-Za-z]{2}-", "").replaceAll("-[A-Za-z]$", "").toLowerCase(Locale.ROOT);
    }
}
