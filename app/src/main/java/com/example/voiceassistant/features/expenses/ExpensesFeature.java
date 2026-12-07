package com.example.voiceassistant.features.expenses;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.money.MoneyFeature;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.utils.Conversation;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Spending from bank SMS, plus credit card bills. What the user can say:
 * <ul>
 *   <li>"How much did I spend this month / last week / today", "how much did I spend on food",
 *       "how much did I spend on petrol last month", "how much did I spend at Swiggy"</li>
 *   <li>"Where did my money go", "spending summary", "my biggest expenses this month"</li>
 *   <li>"Any unusual spending", "am I overspending"</li>
 *   <li>"How much is my credit card bill", "when is my HDFC card bill due", "minimum due on my card"</li>
 *   <li>"I paid my HDFC card bill", "mark my credit card bill paid" (and "mark it paid" after a reminder)</li>
 *   <li>"Stop spending alerts" / "turn on card bill reminders"</li>
 * </ul>
 * Categories: food, fuel, shopping, groceries, travel, bills, transfers, cash, health, entertainment,
 * other. Refunds count as negative spending; OTPs, credits and balance alerts are ignored. Cash
 * expenses the user told Jarvis are included. Without SMS permission, spending questions go to the
 * expense tracker. Daily checks are in {@link ExpenseAlerts}.
 */
public class ExpensesFeature implements Feature {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public String id() {
        return "expenses";
    }

    @Override
    public boolean matches(String command) {
        return ExpenseIntent.parse(command) != null;
    }

    /** Before the bill-due and expense-tracker features, which would take the same questions. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        ExpenseIntent i = ExpenseIntent.parse(command);
        Context ctx = c.context().getApplicationContext();
        if (i == null) {
            new MoneyFeature().handle(c, command);
            return;
        }
        switch (i.type) {
            case ALERTS_ON:
            case ALERTS_OFF: {
                boolean on = i.type == ExpenseIntent.Type.ALERTS_ON;
                ExpenseAlerts.setAlerts(ctx, on);
                c.reply(on ? c.t("சரி, அசாதாரண செலவுகளையும் கார்டு பில் தேதிகளையும் சொல்கிறேன்.",
                        "Okay, I'll tell you about unusual spending and card bills that are coming up.")
                        : c.t("சரி, செலவு எச்சரிக்கைகளையும் கார்டு பில் நினைவூட்டல்களையும் நிறுத்திவிட்டேன்.",
                        "Okay, no more spending alerts or card bill reminders."));
                return;
            }
            default:
                break;
        }
        boolean card = i.type == ExpenseIntent.Type.CARD || i.type == ExpenseIntent.Type.CARD_PAID;
        if (!SmsInsights.canReadInbox(ctx)) {
            if (!card && i.type != ExpenseIntent.Type.UNUSUAL) {
                // The tracker still knows what the user told it.
                new MoneyFeature().handle(c, command);
                return;
            }
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        c.progress(card ? c.t("கார்டு மெசேஜ்களைப் பார்க்கிறேன்...", "Checking your card messages...")
                : c.t("வங்கி மெசேஜ்களைப் பார்க்கிறேன்...", "Going through your bank messages..."), null);
        EXECUTOR.execute(() -> {
            try {
                Runnable answer = card ? cardAnswer(c, ctx, i) : spendAnswer(c, ctx, i);
                MainThread.get().post(answer);
            } catch (RuntimeException e) {
                MainThread.get().post(() -> c.reply(c.t("மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை.",
                        "Sorry, I couldn't read your messages.")));
            }
        });
    }

    /** Reads the card bills (background) and returns the conversation step to run on the main thread. */
    private static Runnable cardAnswer(Conversation c, Context ctx, ExpenseIntent i) {
        List<CardBill> bills = ExpenseAlerts.cardBills(ctx);
        LocalDate today = LocalDate.now();
        CardFlows.Actions actions = ExpenseAlerts.actions(ctx);
        if (i.type == ExpenseIntent.Type.CARD_PAID) return () -> CardFlows.markPaid(c, i.card, bills, today, actions);
        return () -> CardFlows.answer(c, i.card, bills, today, actions);
    }

    /** Reads the bank messages (background) and returns the spoken answer step. */
    private static Runnable spendAnswer(Conversation c, Context ctx, ExpenseIntent i) {
        boolean ta = c.tamil();
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now();
        long now = System.currentTimeMillis();
        List<Txn> txns = ExpenseAlerts.spending(ctx, days(i, today));
        if (i.type == ExpenseIntent.Type.UNUSUAL) {
            List<SpendWarnings.Warning> ws = SpendWarnings.find(txns, today, zone, java.util.Collections.emptySet());
            String text = ws.isEmpty()
                    ? c.t("இந்த மாதம் அசாதாரணமாக எதுவும் தெரியவில்லை. செலவுகள் வழக்கம் போலவே உள்ளன.",
                    "Nothing unusual. Your spending looks normal this month.")
                    : ExpenseText.warnings(ws, today, zone, ta);
            return () -> c.reply(text);
        }
        long[] range = i.period.range(now, TimeZone.getDefault());
        String period = i.period.label(ta);
        Spending.Summary s = Spending.summarise(txns, range[0], Math.min(range[1], now + 60_000), i.filter);
        String text;
        switch (i.type) {
            case WHERE:
                text = ExpenseText.where(s, period, Spending.topMerchant(txns, range[0], range[1]), ta);
                break;
            case BIGGEST:
                text = ExpenseText.biggest(s, period, today, zone, ta);
                break;
            default:
                text = ExpenseText.total(s, period, i.filter, ta);
                break;
        }
        return () -> c.reply(text);
    }

    /** How far back to read: enough for the period asked (inbox reads are cheap but not free). */
    static int days(ExpenseIntent i, LocalDate today) {
        if (i.type == ExpenseIntent.Type.UNUSUAL) return ExpenseAlerts.SPEND_DAYS;
        switch (i.period.kind) {
            case TODAY: case YESTERDAY: case THIS_WEEK: case LAST_WEEK: return 16;
            case LAST_DAYS: return Math.max(3, Math.abs(i.period.n) + 2);
            case THIS_MONTH: return 33;
            case LAST_MONTH: return 64;
            case MONTH: return 400;
            default: return 400;
        }
    }
}
