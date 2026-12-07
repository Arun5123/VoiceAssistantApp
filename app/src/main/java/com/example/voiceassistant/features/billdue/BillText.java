package com.example.voiceassistant.features.billdue;

import com.example.voiceassistant.features.money.Rupees;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** How bills are said out loud, in English and Tamil. Pure Java. */
final class BillText {
    private BillText() {}

    private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);

    /** "today", "tomorrow", "on Thursday, 5 November", "on 20 November" (English). */
    static String when(LocalDate due, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, due);
        if (days == 0) return "today";
        if (days == 1) return "tomorrow";
        if (days == -1) return "yesterday";
        if (days > 1 && days < 7) return "on " + WEEKDAY.format(due);
        return "on " + DAY_MONTH.format(due);
    }

    /** "இன்று", "நாளை", "5 November அன்று" (Tamil). */
    static String whenTa(LocalDate due, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, due);
        if (days == 0) return "இன்று";
        if (days == 1) return "நாளை";
        if (days == -1) return "நேற்று";
        return DAY_MONTH.format(due) + " அன்று";
    }

    private static String t(boolean ta, String tamil, String english) {
        return ta ? tamil : english;
    }

    /** "your electricity bill of 1,240 rupees". */
    static String what(Conversation c, DueBill b) {
        return what(c.tamil(), b);
    }

    static String what(boolean ta, DueBill b) {
        String amount = b.amount > 0 ? Rupees.speak(b.amount, ta) : "";
        return t(ta, "உங்கள் " + Billers.tamilName(b.name) + " பில்" + (amount.isEmpty() ? "" : " " + amount),
                "your " + b.name + " bill" + (amount.isEmpty() ? "" : " of " + amount));
    }

    /** "your electricity bill of 1,240 rupees is due tomorrow" / "...was due yesterday". */
    static String dueLine(Conversation c, DueBill b, LocalDate today) {
        return dueLine(c.tamil(), b, today);
    }

    static String dueLine(boolean ta, DueBill b, LocalDate today) {
        if (b.due == null) return t(ta, what(ta, b) + " செலுத்த வேண்டியுள்ளது", what(ta, b) + " is due");
        boolean past = b.due.isBefore(today);
        return t(ta, what(ta, b) + " " + whenTa(b.due, today) + (past ? " கட்ட வேண்டியிருந்தது" : " கட்ட வேண்டும்"),
                what(ta, b) + (past ? " was due " : " is due ") + when(b.due, today));
    }

    /** Several bills in one sentence: "a, b and c". */
    static String join(Conversation c, List<DueBill> bills, LocalDate today) {
        return join(c.tamil(), bills, today);
    }

    static String join(boolean ta, List<DueBill> bills, LocalDate today) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bills.size(); i++) {
            if (i > 0) sb.append(i == bills.size() - 1 ? t(ta, ", மேலும் ", ", and ") : ", ");
            sb.append(dueLine(ta, bills.get(i), today));
        }
        return sb.toString();
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
