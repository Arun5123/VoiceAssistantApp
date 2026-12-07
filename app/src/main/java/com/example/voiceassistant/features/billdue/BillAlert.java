package com.example.voiceassistant.features.billdue;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The conversations Jarvis starts about bills: the evening heads-up ("Your electricity bill of
 * 1,240 rupees is due tomorrow. Shall I remind you again tomorrow morning?") and the morning
 * reminder ("...is due today. Have you paid it?"). Android-free: what to do with the answers goes
 * through {@link Actions}, so the flows are unit-tested with a scripted conversation.
 */
public final class BillAlert {
    private BillAlert() {}

    /** What the flows ask the app to do. */
    public interface Actions {
        /** Bring these bills up again at {@code at}. */
        void remind(List<DueBill> bills, LocalDateTime at);

        /** The user says these are paid: never alert about them again. */
        void markPaid(List<DueBill> bills);
    }

    /** Morning reminders are at 9. */
    static final int MORNING_HOUR = 9;

    private static final Pattern PAID = TextMatcher.keywords("already paid", "paid already", "i paid", "i've paid",
            "i have paid", "paid it", "paid them", "paid both", "it's paid", "its paid", "they're paid", "already done",
            "done", "payment done", "கட்டிவிட்டேன்", "கட்டிட்டேன்", "கட்டியாச்சு", "செலுத்திவிட்டேன்", "செலுத்தினேன்");
    private static final Pattern NOT_YET = TextMatcher.keywords("not yet", "not paid", "haven't", "havent", "have not",
            "didn't", "didnt", "did not", "yet to", "not done", "never", "இன்னும்", "இல்லை");
    /** "Okay" to "Have you paid it?" only acknowledges the reminder; it isn't "yes, paid". */
    private static final Pattern ACK_ONLY = Pattern.compile("^(?:ok|okay|ok ok|okay okay|alright|all right|fine|sure|hmm+|"
            + "got it|noted|thanks|thank you|ok thanks|okay thanks|சரி|ஓகே)$");
    private static final Pattern LATER = TextMatcher.keywords("later", "after some time", "in a while", "in an hour",
            "remind me again", "பிறகு", "அப்புறம்");

    /**
     * "I already paid it", also inside "no, I've paid it, don't remind me" (c.isNo would match
     * "no"/"don't" there): only a real negation of the payment ("haven't paid") cancels it.
     */
    static boolean saysPaid(Conversation c, String reply) {
        return TextMatcher.contains(reply, PAID) && !TextMatcher.contains(reply, NOT_YET);
    }

    /** The answer to "Have you paid it?" means paid: "I paid it", or a yes that isn't just "okay". */
    static boolean confirmsPaid(Conversation c, String reply) {
        if (saysPaid(c, reply)) return true;
        return c.isYes(reply) && !notYet(c, reply) && !ACK_ONLY.matcher(reply.trim().toLowerCase(java.util.Locale.ROOT)).matches();
    }

    static boolean justAcknowledges(String reply) {
        return reply != null && ACK_ONLY.matcher(reply.trim().toLowerCase(java.util.Locale.ROOT)).matches();
    }

    static boolean notYet(Conversation c, String reply) {
        return TextMatcher.contains(reply, NOT_YET) || c.isNo(reply);
    }

    /** The 7:30 PM heads-up about bills due today or tomorrow. */
    public static void evening(Conversation c, List<DueBill> bills, LocalDate today, Actions a) {
        String heads = c.t("ஒரு நினைவூட்டல்: ", "Heads up: ") + BillText.join(c, bills, today) + ".";
        List<DueBill> tomorrow = dueOn(bills, today.plusDays(1));
        if (tomorrow.isEmpty()) {
            boolean one = bills.size() == 1;
            c.ask(heads + " " + c.t("ஏற்கனவே கட்டிவிட்டீர்களா?", one ? "Have you paid it already?" : "Have you paid them already?"), reply -> {
                if (confirmsPaid(c, reply)) {
                    a.markPaid(bills);
                    c.say(c.t("சூப்பர்! இனி இதைப் பற்றி நினைவூட்ட மாட்டேன்.", "Great, then I won't bring it up again."), false, null);
                    return true;
                }
                if (notYet(c, reply) || justAcknowledges(reply)) {
                    c.say(c.t("சரி, தாமதக் கட்டணம் வராமல் இருக்க இன்றிரவே கட்டிவிடுங்கள்.",
                            "Okay, please pay it tonight to avoid a late fee."), false, null);
                    return true;
                }
                return false;
            });
            return;
        }
        c.ask(heads + " " + c.t("நாளை காலை மீண்டும் நினைவூட்டவா?", "Shall I remind you again tomorrow morning?"), reply -> {
            if (saysPaid(c, reply)) {
                a.markPaid(bills);
                c.say(c.t("சூப்பர்! இனி இதைப் பற்றி நினைவூட்ட மாட்டேன்.", "Great, then I won't remind you about it."), false, null);
                return true;
            }
            if (c.isYes(reply)) {
                a.remind(tomorrow, today.plusDays(1).atTime(MORNING_HOUR, 0));
                c.say(c.t("சரி, நாளை காலை 9 மணிக்கு நினைவூட்டுகிறேன்.", "Okay, I'll remind you tomorrow at 9 in the morning."), false, null);
                return true;
            }
            if (c.isNo(reply)) {
                c.say(c.t("சரி, மீண்டும் நினைவூட்ட மாட்டேன்.", "Okay, I won't remind you again."), false, null);
                return true;
            }
            return false;
        });
    }

    /** The reminder the user asked for: "Good morning, Arun! A reminder: ... is due today. Have you paid it?" */
    public static void reminder(Conversation c, List<DueBill> bills, LocalDateTime now, String name, Actions a) {
        LocalDate today = now.toLocalDate();
        String hi = now.getHour() < 12 ? c.t("காலை வணக்கம்", "Good morning") : c.t("வணக்கம்", "Hi");
        String greeting = hi + (name == null || name.isEmpty() ? "" : ", " + name) + "! ";
        boolean one = bills.size() == 1;
        String text = greeting + c.t("நினைவூட்டல்: ", "A reminder: ") + BillText.join(c, bills, today) + ". "
                + c.t("கட்டிவிட்டீர்களா?", one ? "Have you paid it?" : "Have you paid them?");
        c.ask(text, reply -> {
            if (saysPaid(c, reply)) {
                a.markPaid(bills);
                c.say(c.t("சூப்பர்! ஒரு வேலை முடிந்தது.", "Great, that's one less thing to worry about."), false, null);
                return true;
            }
            if (TextMatcher.contains(reply, LATER)) {
                laterOrNot(c, bills, now, a);
                return true;
            }
            if (notYet(c, reply) || justAcknowledges(reply)) {
                c.ask(c.t("சரி. இரண்டு மணி நேரம் கழித்து மீண்டும் நினைவூட்டவா?",
                        "Okay. Shall I remind you again in two hours?"), again -> {
                    if (c.isYes(again)) {
                        laterOrNot(c, bills, now, a);
                        return true;
                    }
                    if (c.isNo(again)) {
                        c.say(c.t("சரி, இன்று மறக்காமல் கட்டிவிடுங்கள்.", "Alright. Don't forget to pay it today."), false, null);
                        return true;
                    }
                    return false;
                });
                return true;
            }
            if (confirmsPaid(c, reply)) {
                a.markPaid(bills);
                c.say(c.t("சூப்பர்! ஒரு வேலை முடிந்தது.", "Great, that's one less thing to worry about."), false, null);
                return true;
            }
            return false;
        });
    }

    /** Two hours later, unless that's past 9 PM. */
    private static void laterOrNot(Conversation c, List<DueBill> bills, LocalDateTime now, Actions a) {
        LocalDateTime at = now.plusHours(2);
        if (at.getHour() >= 21 || !at.toLocalDate().equals(now.toLocalDate())) {
            c.say(c.t("இன்று தாமதமாகிவிட்டது. மறக்காமல் இப்போதே கட்டிவிடுங்கள்.",
                    "It's getting late, so please pay it soon so you don't miss it."), false, null);
            return;
        }
        a.remind(bills, at);
        c.say(c.t("சரி, இரண்டு மணி நேரம் கழித்து நினைவூட்டுகிறேன்.", "Okay, I'll remind you again in two hours."), false, null);
    }

    static List<DueBill> dueOn(List<DueBill> bills, LocalDate day) {
        List<DueBill> out = new ArrayList<>();
        for (DueBill b : bills) {
            if (day.equals(b.due)) out.add(b);
        }
        return out;
    }

    /** "electricity", "electricity and credit card" for the notification title. */
    static String names(List<DueBill> bills) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bills.size(); i++) {
            if (i > 0) sb.append(i == bills.size() - 1 ? " and " : ", ");
            sb.append(bills.get(i).name);
        }
        return sb.toString();
    }
}
