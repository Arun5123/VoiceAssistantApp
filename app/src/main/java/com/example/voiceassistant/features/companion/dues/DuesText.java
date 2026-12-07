package com.example.voiceassistant.features.companion.dues;

import com.example.voiceassistant.features.money.Rupees;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The spoken weekly dues paragraph. English only; amounts in Indian grouping. Pure Java. */
public final class DuesText {
    private DuesText() {}

    /** Longest list read out per bucket before "and N more". */
    static final int MAX_SHOWN = 4;
    private static final long WEEK_MS = 7L * 86_400_000L;
    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

    /**
     * One short paragraph: overdue, this week, next week, later, then what the known balances add up to and
     * what is left after paying the overdue and this week's bills. Empty when there is nothing to say.
     */
    public static String speak(List<DuesReport.Line> lines, List<DuesCore.Balance> balances, LocalDate today,
                               ZoneId zone, long nowMillis) {
        List<DuesReport.Line> overdue = DuesCore.inBucket(lines, DuesCore.OVERDUE);
        List<DuesReport.Line> week = DuesCore.inBucket(lines, DuesCore.THIS_WEEK);
        List<DuesReport.Line> next = DuesCore.inBucket(lines, DuesCore.NEXT_WEEK);
        int later = DuesCore.inBucket(lines, DuesCore.LATER).size();
        if (lines.isEmpty() && balances.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        if (!overdue.isEmpty()) sb.append("Overdue: ").append(list(overdue, today, zone)).append(". ");
        if (!week.isEmpty()) sb.append("This week: ").append(list(week, today, zone)).append(". ");
        else if (overdue.isEmpty()) sb.append("I don't see any bill due this week. ");
        if (!next.isEmpty()) sb.append("Next week: ").append(list(next, today, zone)).append(". ");
        else sb.append("I don't see any bill due next week. ");
        if (later > 0) sb.append("Later: ").append(later).append(later == 1 ? " bill" : " bills").append(". ");

        List<DuesCore.Balance> known = new ArrayList<>();
        long oldest = 0;
        for (DuesCore.Balance b : balances) {
            if (!b.known()) continue;
            known.add(b);
            if (b.statedAt > 0 && (oldest == 0 || b.statedAt < oldest)) oldest = b.statedAt;
        }
        int unknown = balances.size() - known.size();
        if (known.isEmpty()) {
            sb.append(balances.isEmpty() ? "I can't see a bank balance in your messages."
                    : "I can't add up your balances, none of them is clear enough.");
            return sb.toString().trim();
        }
        double total = DuesCore.knownTotal(balances);
        sb.append("Your accounts show about ").append(Rupees.speak(Math.round(total), false));
        sb.append(known.size() > 1 ? " in total." : ".");
        if (oldest > 0 && nowMillis - oldest > WEEK_MS) {
            sb.append(" The oldest of those is from an SMS on ").append(day(oldest, zone)).append(".");
        }
        if (unknown > 0) {
            sb.append(" ").append(unknown).append(unknown == 1 ? " account has" : " accounts have")
                    .append(" no clear balance, so it is left out.");
        }

        List<DuesReport.Line> payNow = new ArrayList<>(overdue);
        payNow.addAll(week);
        String phrase = overdue.isEmpty() ? "this week's bills" : "the overdue and this week's bills";
        if (payNow.isEmpty()) {
            sb.append(" Nothing is due this week, so you'd have about ").append(Rupees.speak(Math.round(total), false)).append(".");
        } else {
            double after = total - DuesCore.paise(payNow) / 100.0;
            long rounded = Math.round(Math.abs(after));
            if (after >= 0) {
                sb.append(" So after paying ").append(phrase).append(" you'd have about ")
                        .append(Rupees.speak(rounded, false)).append(".");
            } else {
                sb.append(" So paying ").append(phrase).append(" would leave you about ")
                        .append(Rupees.speak(rounded, false)).append(" short.");
            }
            int noAmount = 0;
            for (DuesReport.Line l : payNow) if (l.amountPaise <= 0) noAmount++;
            if (noAmount > 0) sb.append(" Some of those bills have no amount in the message, so check them.");
        }
        return sb.toString().trim();
    }

    /** "credit card bill 2,000 rupees due Friday; electricity bill 1,000 rupees due 4 Dec", up to MAX_SHOWN. */
    static String list(List<DuesReport.Line> items, LocalDate today, ZoneId zone) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (DuesReport.Line l : items) {
            if (shown == MAX_SHOWN) break;
            if (shown > 0) sb.append("; ");
            sb.append(one(l, today, zone));
            shown++;
        }
        if (items.size() > shown) sb.append("; and ").append(items.size() - shown).append(" more");
        return sb.toString();
    }

    static String one(DuesReport.Line l, LocalDate today, ZoneId zone) {
        LocalDate due = Instant.ofEpochMilli(l.dueMillis).atZone(zone).toLocalDate();
        StringBuilder sb = new StringBuilder(l.what);
        if (l.amountPaise > 0) sb.append(' ').append(Rupees.speak(l.amountPaise / 100.0, false));
        else sb.append(" (no amount in the message)");
        sb.append(' ').append(when(l, due, today));
        return sb.toString();
    }

    static String when(DuesReport.Line l, LocalDate due, LocalDate today) {
        if (DuesCore.OVERDUE.equals(l.bucket)) return "was due " + due.format(DAY_MONTH);
        long diff = ChronoUnit.DAYS.between(today, due);
        if (diff == 0) return "due today";
        if (diff == 1) return "due tomorrow";
        if (DuesCore.THIS_WEEK.equals(l.bucket)) {
            DayOfWeek d = due.getDayOfWeek();
            return "due " + d.getDisplayName(TextStyle.FULL, Locale.ENGLISH);
        }
        return "due " + due.format(DAY_MONTH);
    }

    static String day(long millis, ZoneId zone) {
        return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().format(DAY_MONTH);
    }
}
