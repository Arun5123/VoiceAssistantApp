package com.example.voiceassistant.features.expenses;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The card bill conversations: answering "how much is my credit card bill", "mark my HDFC card bill
 * paid", and the reminders 3 days and 1 day before ("Heads up: your HDFC card bill of 18,240 rupees
 * is due on Friday. The minimum due is 912 rupees. Have you paid it already?"). Android-free:
 * marking paid goes through {@link Actions}, so the flows are unit-tested with a scripted user.
 */
public final class CardFlows {
    private CardFlows() {}

    public interface Actions {
        /** The user says this bill is paid: no more reminders for it. */
        void markPaid(CardBill bill);
    }

    private static final Pattern PAID = TextMatcher.keywords("already paid", "paid already", "i paid", "i've paid",
            "i have paid", "paid it", "it's paid", "its paid", "mark it paid", "mark it as paid", "mark as paid",
            "payment done", "done", "கட்டிவிட்டேன்", "கட்டிட்டேன்", "கட்டியாச்சு", "செலுத்திவிட்டேன்");
    private static final Pattern NOT_YET = TextMatcher.keywords("not yet", "not paid", "haven't", "havent", "have not",
            "didn't", "didnt", "did not", "yet to", "not done", "இன்னும்", "இல்லை");
    /** "Okay" to "Have you paid it?" only acknowledges the reminder. */
    private static final Pattern ACK_ONLY = Pattern.compile("^(?:ok|okay|alright|all right|fine|sure|hmm+|got it|noted|"
            + "thanks|thank you|சரி|ஓகே)$");

    static boolean saysPaid(Conversation c, String reply) {
        if (reply == null) return false;
        if (TextMatcher.contains(reply, NOT_YET)) return false;
        if (TextMatcher.contains(reply, PAID)) return true;
        return c.isYes(reply) && !ACK_ONLY.matcher(reply.trim().toLowerCase(Locale.ROOT)).matches();
    }

    static boolean saysNotYet(Conversation c, String reply) {
        return reply != null && (TextMatcher.contains(reply, NOT_YET) || c.isNo(reply)
                || ACK_ONLY.matcher(reply.trim().toLowerCase(Locale.ROOT)).matches());
    }

    /** "how much is my credit card bill", "when is my HDFC card bill due", "minimum due on my card". */
    public static void answer(Conversation c, String named, List<CardBill> bills, LocalDate today, Actions actions) {
        boolean ta = c.tamil();
        if (bills.isEmpty()) {
            c.reply(c.t("கடந்த " + CardBills.DAYS + " நாட்களின் மெசேஜ்களில் கிரெடிட் கார்டு பில் எதுவும் இல்லை.",
                    "I couldn't find a credit card statement in your messages from the last " + CardBills.DAYS + " days."));
            return;
        }
        boolean last4 = ExpenseText.needLast4(bills);
        if (named == null || named.isEmpty()) {
            List<CardBill> open = CardBills.unpaid(bills, today);
            if (open.size() > 1) {
                List<String> lines = new ArrayList<>();
                for (CardBill b : open) lines.add(ExpenseText.cardLine(b, today, last4, ta));
                c.reply(String.join(" ", lines) + c.t(" ஒன்றைக் கட்டியதும் 'HDFC கார்டு பில் கட்டிவிட்டேன்' என்று சொல்லுங்கள்.",
                        " Once you've paid one, just say \"mark my " + open.get(0).bank + " card bill paid\"."));
                return;
            }
        }
        CardBill b = CardBills.pick(bills, named, today);
        if (b == null) {
            c.reply(c.t(named.toUpperCase(Locale.ROOT) + " கார்டு பில் மெசேஜ் எதுவும் இல்லை.",
                    "I don't see a bill for your " + named.toUpperCase(Locale.ROOT) + " card in your messages."));
            return;
        }
        if (b.paid) {
            c.reply(ExpenseText.cardPaidLine(b, today, last4, ta));
            return;
        }
        askPaid(c, b, ExpenseText.cardLine(b, today, last4, ta), today, actions, null);
    }

    /** "I paid my HDFC card bill", "mark my credit card bill paid". */
    public static void markPaid(Conversation c, String named, List<CardBill> bills, LocalDate today, Actions actions) {
        List<CardBill> open = CardBills.unpaid(bills, today);
        if (named != null && !named.isEmpty()) {
            CardBill b = CardBills.pick(open, named, today);
            if (b == null) {
                c.reply(c.t("அந்த கார்டுக்கு கட்ட வேண்டிய பில் எதுவும் தெரியவில்லை.", "I don't see an unpaid bill for that card."));
                return;
            }
            confirmPaid(c, b, today, ExpenseText.needLast4(bills), actions);
            return;
        }
        if (open.isEmpty()) {
            c.reply(c.t("கட்ட வேண்டிய கார்டு பில் எதுவும் இல்லை.", "I don't see any unpaid card bill right now."));
            return;
        }
        if (open.size() == 1) {
            confirmPaid(c, open.get(0), today, ExpenseText.needLast4(bills), actions);
            return;
        }
        List<String> names = new ArrayList<>();
        for (CardBill b : open) names.add(b.bank + (ExpenseText.needLast4(open) && !b.last4.isEmpty() ? " " + b.last4 : ""));
        c.ask(c.t("எந்த கார்டு? " + ExpenseText.join(names, true) + "?",
                "Which card did you pay: " + String.join(" or ", names) + "?"), reply -> {
            String r = reply.toLowerCase(Locale.ROOT);
            for (CardBill b : open) {
                if (r.contains(b.bank.toLowerCase(Locale.ROOT)) || (!b.last4.isEmpty() && r.contains(b.last4))) {
                    confirmPaid(c, b, today, ExpenseText.needLast4(bills), actions);
                    return true;
                }
            }
            if (TextMatcher.contains(r, TextMatcher.keywords("both", "all", "all of them", "everything", "ரெண்டும்", "எல்லாம்"))) {
                for (CardBill b : open) actions.markPaid(b);
                c.reply(c.t("சரி, எல்லா கார்டு பில்களையும் கட்டியதாகக் குறித்தேன்.", "Done, I've marked all of them paid."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, எதையும் மாற்றவில்லை.", "Okay, I've left them as they are."));
                return true;
            }
            return false;
        });
    }

    private static void confirmPaid(Conversation c, CardBill b, LocalDate today, boolean last4, Actions actions) {
        actions.markPaid(b);
        c.reply(c.t("சரி, " + ExpenseText.cardWhat(b, last4, true) + " கட்டியதாகக் குறித்தேன். இனி நினைவூட்ட மாட்டேன்.",
                "Done, I've marked " + ExpenseText.cardWhat(b, last4, false) + " as paid. No more reminders for it."));
    }

    /** The reminders 3 days and 1 day before, one card at a time. */
    public static void remind(Conversation c, List<CardBills.Reminder> reminders, LocalDate today, boolean last4, Actions actions) {
        if (reminders.isEmpty()) return;
        CardBills.Reminder r = reminders.get(0);
        List<CardBills.Reminder> rest = reminders.subList(1, reminders.size());
        String line = c.t("நினைவூட்டல்: ", "Heads up: ") + ExpenseText.cardLine(r.bill, today, last4, c.tamil());
        askPaid(c, r.bill, line, today, actions, rest.isEmpty() ? null : () -> remind(c, new ArrayList<>(rest), today, last4, actions));
    }

    /** Says the bill, asks whether it's paid, and reacts; {@code next} (may be null) continues with another card. */
    private static void askPaid(Conversation c, CardBill b, String line, LocalDate today, Actions actions, Runnable next) {
        c.ask(line + c.t(" ஏற்கனவே கட்டிவிட்டீர்களா?", " Have you paid it already?"), reply -> {
            String answer;
            if (saysPaid(c, reply)) {
                actions.markPaid(b);
                answer = c.t("அருமை, கட்டியதாகக் குறித்தேன்.", "Great, I've marked it paid.");
            } else if (saysNotYet(c, reply)) {
                long days = b.due == null ? 99 : ChronoUnit.DAYS.between(today, b.due);
                answer = days <= 0 ? c.t("சரி, தாமதக் கட்டணம் வராமல் இருக்க இன்றே கட்டிவிடுங்கள்.",
                        "Okay. Do pay it today so there's no late fee.")
                        : days == 1 ? c.t("சரி, நாளைக்குள் கட்டிவிடுங்கள்.", "Okay, do pay it by tomorrow so there's no late fee.")
                        : c.t("சரி, கட்ட வேண்டிய முந்தைய நாள் மீண்டும் நினைவூட்டுகிறேன்.", "Okay, I'll remind you again the day before.");
            } else {
                return false;
            }
            if (next == null) c.reply(answer);
            else c.say(answer, true, next);
            return true;
        });
    }
}
