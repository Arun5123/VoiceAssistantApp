package com.example.voiceassistant.features.billdue;

import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Answers "any bills due this week", "any bills due tomorrow" and "when is my credit card bill
 * due" from the scanned bills, then offers a morning reminder. Android-free and unit-tested.
 */
final class BillAnswers {
    private BillAnswers() {}

    /** WEEK: today + 6 days; TWO_WEEKS: "next week" (today + 13); SOON: today and tomorrow; ONE / PAID: one bill. */
    enum Ask { WEEK, TWO_WEEKS, SOON, ONE, PAID }

    /** Overdue bills from the last few days are mentioned too. */
    private static final int OVERDUE_DAYS = 5;

    static void answer(Conversation c, Ask ask, String asked, List<DueBill> bills, LocalDate today, BillAlert.Actions a) {
        if ((ask == Ask.ONE || ask == Ask.PAID) && !asked.isEmpty()) {
            one(c, asked, bills, today, a, ask == Ask.PAID);
        } else if (ask == Ask.SOON) {
            within(c, bills, today, 1, a);
        } else if (ask == Ask.TWO_WEEKS) {
            within(c, bills, today, 13, a);
        } else {
            within(c, bills, today, 6, a);
        }
    }

    /** "When is my credit card bill due?" */
    static void one(Conversation c, String asked, List<DueBill> bills, LocalDate today, BillAlert.Actions a) {
        one(c, asked, bills, today, a, false);
    }

    /** "When is my credit card bill due?" or, with {@code paidAsked}, "did I pay my credit card bill?" */
    static void one(Conversation c, String asked, List<DueBill> bills, LocalDate today, BillAlert.Actions a, boolean paidAsked) {
        DueBill b = BillScan.find(bills, asked);
        String spokenAsked = c.tamil() ? Billers.tamilName(asked) : asked;
        if (b == null) {
            c.reply(c.t("கடந்த ஒரு மாத மெசேஜ்களில் " + spokenAsked + " பில் எதுவும் இல்லை.",
                    "I don't see any " + spokenAsked + " bill in your messages from the last month."));
            return;
        }
        String line = BillText.capitalize(BillText.dueLine(c, b, today));
        if (paidAsked && !b.paid && (b.due == null || !b.due.isBefore(today))) {
            // The overdue answer already says so.
            line = c.t("அது கட்டியதாக மெசேஜ் எதுவும் இல்லை. ", "I don't see a payment message for it yet. ") + line;
        }
        if (b.due == null) {
            c.reply(line + c.t(", ஆனால் கடைசி தேதி மெசேஜில் இல்லை.", ", but the message doesn't say by when."));
            return;
        }
        if (b.paid) {
            c.reply(paidAsked
                    ? c.t("ஆம், அது கட்டப்பட்டதாகத் தெரிகிறது. " + line + ".", "Yes, it looks paid: I see a payment message after the bill. " + line + ".")
                    : line + c.t(". அது கட்டப்பட்டதாகத் தெரிகிறது.", ". It looks paid: I see a payment message after it."));
            return;
        }
        if (b.due.isBefore(today)) {
            c.reply(line + c.t(", இன்னும் கட்டியதாக மெசேஜ் இல்லை.", ", and I don't see a payment for it yet."));
            return;
        }
        if (b.due.equals(today)) {
            c.reply(line + c.t(". தாமதக் கட்டணம் வராமல் இன்றே கட்டிவிடுங்கள்.", ". Pay it today to avoid a late fee."));
            return;
        }
        offerMorning(c, line + ".", Collections.singletonList(b), today, a);
    }

    /** Bills due from today to {@code days} days ahead, plus any overdue ones. */
    static void within(Conversation c, List<DueBill> bills, LocalDate today, int days, BillAlert.Actions a) {
        LocalDate to = today.plusDays(days);
        List<DueBill> due = BillScan.unpaidBetween(bills, today, to);
        List<DueBill> overdue = BillScan.unpaidBetween(bills, today.minusDays(OVERDUE_DAYS), today.minusDays(1));
        List<DueBill> paid = BillScan.paidBetween(bills, today, to);
        if (due.isEmpty() && overdue.isEmpty()) {
            String none = days <= 1
                    ? c.t("இன்றோ நாளையோ கட்ட வேண்டிய பில் எதுவும் இல்லை.", "No bills are due today or tomorrow.")
                    : days <= 6
                    ? c.t("இந்த வாரம் கட்ட வேண்டிய பில் எதுவும் மெசேஜ்களில் இல்லை.", "No bills are due this week in your messages.")
                    : c.t("அடுத்த இரண்டு வாரங்களில் கட்ட வேண்டிய பில் எதுவும் மெசேஜ்களில் இல்லை.",
                    "No bills are due in the next two weeks in your messages.");
            List<DueBill> later = BillScan.unpaidBetween(bills, to.plusDays(1), today.plusDays(60));
            if (!later.isEmpty()) {
                DueBill next = later.get(0);
                none += c.t(" அடுத்தது " + BillText.what(c, next) + ", " + BillText.whenTa(next.due, today) + ".",
                        " The next one is " + BillText.what(c, next) + ", " + BillText.when(next.due, today) + ".");
            }
            c.reply(none + paidNote(c, paid));
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (!due.isEmpty()) {
            sb.append(due.size() == 1 ? c.t("ஆம், ", "Yes, ") : c.t(due.size() + " பில்கள் உள்ளன: ", "You have " + due.size() + " bills coming up: "))
                    .append(BillText.join(c, due, today)).append(". ");
        }
        if (!overdue.isEmpty()) {
            sb.append(due.isEmpty() ? "" : c.t("மேலும், ", "Also, "))
                    .append(BillText.join(c, overdue, today))
                    .append(c.t(", இன்னும் கட்டியதாக மெசேஜ் இல்லை. ", ", and I don't see a payment yet. "));
        }
        String text = BillText.capitalize(sb.toString().trim()) + paidNote(c, paid);
        List<DueBill> ahead = BillScan.unpaidBetween(bills, today.plusDays(1), to);
        if (ahead.isEmpty()) {
            c.reply(text);
            return;
        }
        offerMorning(c, text, ahead, today, a);
    }

    private static String paidNote(Conversation c, List<DueBill> paid) {
        if (paid.isEmpty()) return "";
        List<String> names = new ArrayList<>();
        for (DueBill b : paid) names.add(c.tamil() ? Billers.tamilName(b.name) : b.name);
        return c.t(" " + String.join(", ", names) + " பில் ஏற்கனவே கட்டப்பட்டது.",
                " Your " + String.join(" and ", names) + (paid.size() == 1 ? " bill looks" : " bills look") + " paid already.");
    }

    /** "... Shall I remind you on the morning it's due?" (also offered by billcards' merged answer, P22). */
    static void offerMorning(Conversation c, String text, List<DueBill> ahead, LocalDate today, BillAlert.Actions a) {
        boolean tomorrowOnly = ahead.stream().allMatch(b -> b.due.equals(today.plusDays(1)));
        String question = tomorrowOnly
                ? c.t("நாளை காலை நினைவூட்டவா?", "Shall I remind you tomorrow morning?")
                : c.t("கட்ட வேண்டிய நாள் காலையில் நினைவூட்டவா?",
                ahead.size() == 1 ? "Shall I remind you on the morning it's due?" : "Shall I remind you on the morning each one is due?");
        c.ask(text + " " + question, reply -> {
            if (BillAlert.saysPaid(c, reply)) {
                a.markPaid(ahead);
                c.reply(c.t("சூப்பர், அப்படியானால் நினைவூட்ட மாட்டேன்.", "Great, then I won't remind you about it."));
                return true;
            }
            if (c.isYes(reply)) {
                for (DueBill b : ahead) a.remind(Collections.singletonList(b), b.due.atTime(BillAlert.MORNING_HOUR, 0));
                c.reply(tomorrowOnly
                        ? c.t("சரி, நாளை காலை 9 மணிக்கு நினைவூட்டுகிறேன்.", "Okay, I'll remind you tomorrow at 9 in the morning.")
                        : c.t("சரி, அந்த நாள் காலை 9 மணிக்கு நினைவூட்டுகிறேன்.", "Okay, I'll remind you at 9 in the morning on the day it's due."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி.", "Okay, no reminder then."));
                return true;
            }
            return false;
        });
    }
}
