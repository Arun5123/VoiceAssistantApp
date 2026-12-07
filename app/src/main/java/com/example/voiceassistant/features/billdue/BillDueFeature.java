package com.example.voiceassistant.features.billdue;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Bill due dates from the SMS inbox: "any bills due this week", "any bills due tomorrow", "when is
 * my credit card bill due", "what's my electricity bill due date", "when is my loan EMI due", "how
 * many days until my credit card bill is due", "did I pay my electricity bill", "any bills due next
 * week"; each answer offers a morning reminder. "Stop bill alerts" / "start bill alerts" turns the 7:30 PM heads-up off or on
 * ({@link BillDue}). A plain "any bills due" stays with the SMS feature.
 */
public class BillDueFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private static final Pattern BILL = TextMatcher.keywords("bill", "bills", "dues", "emi", "emis", "premium", "பில்");
    private static final Pattern WEEK = TextMatcher.keywords("this week", "coming week", "next few days",
            "next 7 days", "next seven days", "இந்த வாரம்");
    private static final Pattern TWO_WEEKS = TextMatcher.keywords("next week", "next two weeks", "next 2 weeks",
            "coming weeks", "next 15 days", "next fifteen days", "அடுத்த வாரம்");
    private static final Pattern SOON = TextMatcher.keywords("tomorrow", "today", "tonight", "நாளை", "இன்று");
    /** Asking what has to be paid, not what was spent ("how much did I spend on bills this week" is the money feature's). */
    private static final Pattern DUE = TextMatcher.keywords("due", "dues", "to pay", "pending", "upcoming",
            "coming up", "கட்ட வேண்டிய");
    private static final Pattern DUE_DATE = TextMatcher.keywords("due date", "due dates", "last date to pay",
            "last date for", "கடைசி தேதி");
    /** "when is my credit card bill due", "when do I have to pay my electricity bill". */
    private static final Pattern WHEN = Pattern.compile(
            "\\bwhen(?:'s| is| will| should| do| does)?\\b.*\\b(?:my|the|our)\\s+(?!bills?\\b).{2,40}?\\s+bill\\b");
    /** "when is my loan EMI due", "how many days until my credit card bill is due". */
    private static final Pattern WHEN_DUE = Pattern.compile(
            "\\b(?:when|how many days|how long)\\b.*\\b(?:bill|emi|premium|payment)s?\\b.*\\bdue\\b");
    /** "did I pay my electricity bill", "is my credit card bill paid". */
    private static final Pattern PAID_Q = Pattern.compile(
            "\\b(?:did|have|has)\\s+(?:i|we)\\s+(?:already\\s+)?(?:pay|paid)\\b.*\\b(?:bill|emi|premium)s?\\b"
                    + "|\\b(?:is|was|has)\\s+(?:my|the|our)\\s+.{1,40}?\\b(?:bill|emi|premium)s?\\s+(?:been\\s+)?(?:already\\s+)?paid\\b");
    /** "how much did I pay for the electricity bill" is the expense tracker's. */
    private static final Pattern SPENDING = TextMatcher.keywords("how much", "spent", "spend", "spending", "expense",
            "expenses");
    /** Commands to do something ("remind me to pay the bill tomorrow") belong to other features. */
    private static final Pattern ACTION = TextMatcher.keywords("remind me", "reminder", "set a", "add", "note down",
            "நினைவூட்டு");
    private static final Pattern ALERTS = TextMatcher.keywords("bill alerts", "bill alert", "bill due alerts",
            "bill due alert", "bill reminders", "bill due reminders", "bill notifications");
    private static final Pattern OFF = TextMatcher.keywords("stop", "turn off", "disable", "don't", "do not", "no more",
            "switch off", "நிறுத்து");
    private static final Pattern ON = TextMatcher.keywords("start", "turn on", "enable", "switch on", "resume");

    @Override
    public String id() {
        return "billdue";
    }

    @Override
    public boolean matches(String command) {
        if (command == null) return false;
        if (TextMatcher.contains(command, ALERTS)
                && (TextMatcher.contains(command, OFF) || TextMatcher.contains(command, ON))) return true;
        return kind(command) != null;
    }

    @Override
    public boolean overridesBuiltIns() {
        // Must run before SmsFeature, which takes any "bill due" phrase.
        return true;
    }

    /** Which question this is, or null when it isn't ours ("any bills due" alone stays with the SMS feature). */
    static BillAnswers.Ask kind(String command) {
        if (TextMatcher.contains(command, ACTION)) return null;
        boolean bill = TextMatcher.contains(command, BILL);
        if (!bill && Billers.canonical(command).isEmpty()) return null;
        String asked = Billers.fromQuestion(command);
        BillAnswers.Ask specific = asked.isEmpty() ? null : BillAnswers.Ask.ONE;
        if (bill && specific != null && PAID_Q.matcher(command).find() && !TextMatcher.contains(command, SPENDING)) {
            return BillAnswers.Ask.PAID;
        }
        if (TextMatcher.contains(command, DUE_DATE)) return specific != null ? specific : BillAnswers.Ask.WEEK;
        if (!bill) return null;
        if (WHEN.matcher(command).find() && specific != null) return specific;
        if (WHEN_DUE.matcher(command).find() && specific != null) return specific;
        if (!TextMatcher.contains(command, DUE)) return null;
        if (TextMatcher.contains(command, TWO_WEEKS)) return specific != null ? specific : BillAnswers.Ask.TWO_WEEKS;
        if (TextMatcher.contains(command, WEEK)) return specific != null ? specific : BillAnswers.Ask.WEEK;
        if (TextMatcher.contains(command, SOON)) return specific != null ? specific : BillAnswers.Ask.SOON;
        return null;
    }

    @Override
    public void handle(Conversation c, String command) {
        Context ctx = c.context().getApplicationContext();
        if (TextMatcher.contains(command, ALERTS) && (TextMatcher.contains(command, OFF) || TextMatcher.contains(command, ON))) {
            boolean on = !TextMatcher.contains(command, OFF);
            BillDue.setOn(ctx, on);
            c.reply(on
                    ? c.t("சரி, பில் கட்ட வேண்டிய முந்தைய நாள் மாலை சொல்கிறேன்.",
                    "Okay, I'll tell you in the evening when a bill is due the next day.")
                    : c.t("சரி, பில் நினைவூட்டல்களை நிறுத்திவிட்டேன்.", "Okay, no more bill due alerts."));
            return;
        }
        BillAnswers.Ask ask = kind(command);
        if (ask == null) ask = BillAnswers.Ask.WEEK;
        if (!SmsInsights.canReadInbox(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        BillAnswers.Ask question = ask;
        String asked = Billers.fromQuestion(command);
        c.progress(c.t("பில் மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your bill messages..."), null);
        EXECUTOR.execute(() -> {
            try {
                List<DueBill> bills = BillDue.scan(ctx);
                LocalDate today = LocalDate.now();
                MainThread.get().post(() -> BillAnswers.answer(c, question, asked, bills, today, BillDue.actions(ctx)));
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read your messages.")));
            }
        });
    }
}
