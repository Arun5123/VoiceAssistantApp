package com.example.voiceassistant.features.billcards;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.billdue.BillDue;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.lockscreen.LockGate;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * The one owner of every general bills question (bills merge, batch 17): "any pending bills", "any bills due", "my bills",
 * "pay my bills", "what bills are due this week", "what do I need to pay this week", "bill due dates", "when is my recharge due".
 * Gathers every pending bill Jarvis knows (bill SMS, card statements, recharge notices, auto-debits, bill mails and WhatsApp
 * messages the companion saved), says one short answer ({@link BillsAnswer}: how many, the total, the next three with dates, which
 * look paid already) and opens a pop-up with one card per bill. Tapping a bill offers the installed payment apps, last used first;
 * tapping one copies the bill id and amount, steps Jarvis aside and opens the app. After paying: "mark it paid".
 * Narrow questions keep their specialists: one named bill's date (billdue), "did I pay the rent" (billcheck), plans, afford, pay
 * order and salary (billplan), validity (plan), spending (expenses).
 */
public class BillCardsFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    /** "mark it paid", "mark the bill as paid", "I paid it": only while a payment app was opened from a bill card. */
    static final Pattern MARK_PAID = Pattern.compile("^(?:please )?(?:mark|set|tick) (?:it|that|this|the bill|that bill|this bill|the last one)(?: as)? (?:paid|done)$"
            + "|^(?:i|ive|i have) (?:paid|done) (?:it|that|the bill|that bill)$");

    @Override
    public String id() {
        return "billcards";
    }

    @Override
    public boolean matches(String command) {
        if (command == null) return false;
        if (BillCardsIntent.parse(command) != null) return true;
        return isMarkPaid(command) && BillCardsState.lastOpened(System.currentTimeMillis()) != null;
    }

    static boolean isMarkPaid(String command) {
        return MARK_PAID.matcher(command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ")).matches();
    }

    @Override
    public boolean overridesBuiltIns() {
        return true; // before billplan, billdue and the SMS feature, which would each take some general bills phrases
    }

    @Override
    public void handle(Conversation c, String command) {
        BillCardsIntent intent = BillCardsIntent.parse(command);
        if (intent == null) {
            markPaid(c, c.context().getApplicationContext());
            return;
        }
        answer(c, intent);
    }

    /** The SMS feature's general bills phrases ("when is my bill") get the same answer. */
    public static void answerAll(Conversation c, String command) {
        BillCardsIntent intent = BillCardsIntent.parse(command);
        answer(c, intent != null ? intent : BillCardsIntent.all());
    }

    private static void answer(Conversation c, BillCardsIntent intent) {
        Context ctx = c.context().getApplicationContext();
        c.progress(c.t("பில்களைப் பார்க்கிறேன்...", "Checking your bills..."), null);
        EXECUTOR.execute(() -> {
            try {
                BillCardsData.Snapshot snap = BillCardsData.snapshot(ctx);
                boolean noSms = !BillCardsData.canReadSms(ctx);
                MainThread.get().post(() -> speak(c, ctx, intent, snap, noSms));
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், பில்களைப் படிக்க முடியவில்லை.", "Sorry, I couldn't read your bills.")));
            }
        });
    }

    private static void speak(Conversation c, Context ctx, BillCardsIntent intent, BillCardsData.Snapshot snap, boolean noSms) {
        LocalDate today = LocalDate.now();
        List<PendingBill> shown = BillsAnswer.select(snap.pending, intent, today);
        if (shown.isEmpty() && noSms) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        boolean locked = LockGate.isLocked(ctx);
        String say = intent.type == BillCardsIntent.Type.RECHARGE
                ? BillCardText.rechargeSummary(shown, today, locked, c.tamil())
                : BillsAnswer.compose(shown, snap.pending, snap.paid, snap.looksPaid, intent, today, locked, c.tamil());
        if (!shown.isEmpty()) BillCardsActivity.open(ctx, shown);
        if (!locked && !snap.looksPaid.isEmpty() && intent.type != BillCardsIntent.Type.RECHARGE) {
            offerLooksPaid(c, say, snap.looksPaid.get(0), matched -> EXECUTOR.execute(() -> BillCardsData.markPaid(ctx, matched)));
            return;
        }
        // P22: a question with a time ("what bills are due this week") and "remind me to pay the pending bills" keep billdue's
        // morning reminder offer; a plain list does not ask again.
        List<DueBill> ahead = aheadForReminder(shown, intent, today);
        if (!locked && !ahead.isEmpty() && (intent.remind || intent.period != BillCardsIntent.Period.ALL)) {
            BillDue.offerMorningReminder(c, say, ahead, today);
            return;
        }
        c.reply(say);
    }

    /** Offers owner-confirmed mark-paid for a bill matched by a payment SMS ("looks paid"). */
    static void offerLooksPaid(Conversation c, String say, BillGather.PaymentMatch match,
                               java.util.function.Consumer<PendingBill> onConfirm) {
        String title = BillCardText.title(match.bill, c.tamil());
        c.ask(say + " " + c.t("அதைக் கட்டியதாகக் குறிக்கட்டுமா?", "Shall I mark it paid?"), reply -> {
            if (c.isYes(reply)) {
                if (onConfirm != null) onConfirm.accept(match.bill);
                c.reply(c.t("சரி, " + title + " கட்டியதாகக் குறித்துவிட்டேன்.",
                        "Okay, I've marked the " + title + " bill as paid."));
                return true;
            }
            if (c.isNo(reply)) {
                c.reply(c.t("சரி, பில்களில் அப்படியே வைத்திருக்கிறேன்.",
                        "Okay, I'll leave it in your pending bills."));
                return true;
            }
            return false;
        });
    }

    /** The bills an answer can still offer a morning reminder for: due after today, inside the question's period. */
    static List<DueBill> aheadForReminder(List<PendingBill> shown, BillCardsIntent intent, LocalDate today) {
        List<DueBill> out = new ArrayList<>();
        if (shown == null || intent == null || intent.type != BillCardsIntent.Type.LIST) return out;
        LocalDate[] range = intent.range(today);
        LocalDate to = range == null ? today.plusDays(31) : range[1];
        for (PendingBill b : shown) {
            if (b.recharge || b.auto || b.due == null) continue;
            if (!b.due.isAfter(today) || b.due.isAfter(to)) continue;
            out.add(new DueBill(b.type, BillCardText.title(b, false), b.amount, b.due, b.seenAt, "", false));
        }
        return out;
    }

    /** The bills this question is about (kept for callers and tests; the period filter is {@link BillsAnswer#select}). */
    static List<PendingBill> select(List<PendingBill> all, BillCardsIntent intent) {
        return BillsAnswer.select(all, intent, LocalDate.now());
    }

    private void markPaid(Conversation c, Context ctx) {
        PendingBill last = BillCardsState.lastOpened(System.currentTimeMillis());
        if (last == null) {
            c.reply(c.t("எந்த பில் என்று தெரியவில்லை. பில் கார்டில் 'செலுத்திவிட்டேன்' அழுத்துங்கள்.",
                    "I'm not sure which bill. Tap Mark it paid on the bill card."));
            return;
        }
        EXECUTOR.execute(() -> {
            BillCardsData.markPaid(ctx, last);
            BillCardsState.clearLast();
            MainThread.get().post(() -> c.reply(c.t("சரி, " + BillCardText.title(last, true) + " செலுத்தியதாக குறித்துவிட்டேன்.",
                    "Okay, I've marked the " + BillCardText.title(last, false) + " bill as paid.")));
        });
    }
}
