package com.example.voiceassistant.features.billplan;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.expenses.CardBills;
import com.example.voiceassistant.features.money.Entry;
import com.example.voiceassistant.features.money.Ledger;
import com.example.voiceassistant.features.money.MoneyStore;
import com.example.voiceassistant.features.schemes.Amounts;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.features.subscriptions.Subscription;
import com.example.voiceassistant.features.subscriptions.SubscriptionDetector;

import com.example.voiceassistant.utils.Conversation;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The bill planner: one calendar-ordered view of everything the other money features already find.
 * <ul>
 *   <li>"Plan my bills this month", "what bills are due this week", "bills next month"</li>
 *   <li>"Which bill should I pay first?"</li>
 *   <li>"Can I afford my bills?", "what's left after my bills"</li>
 *   <li>"My salary is 60000 and comes on the 1st" (so the plan can say what is left)</li>
 * </ul>
 * It keeps no bill data of its own: bills come from {@code billdue}'s scan, card statements from
 * {@code expenses}, recurring charges from {@code subscriptions} (each with the "I've paid it" and
 * "stop tracking" the user gave those features), income, spending and budget from {@code money}.
 * Only the salary day and amount are stored here. Needs READ_SMS.
 */
public class BillPlanFeature implements Feature {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "billplan");
        t.setDaemon(true);
        return t;
    });
    private static final String STORE = "billplan";
    private static final String KEY_SALARY = "salary";
    private static final String KEY_SALARY_DAY = "salary_day";
    /** Inbox days for the recurring charges: a year and a bit, as the subscription tracker reads. */
    private static final int SUBSCRIPTION_DAYS = 400;

    @Override
    public String id() {
        return "billplan";
    }

    @Override
    public boolean matches(String command) {
        return BillPlanIntent.parse(command) != null;
    }

    /** Before bill-due and the SMS feature, which take any sentence with "bills due" or "my bills". */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        BillPlanIntent i = BillPlanIntent.parse(command);
        if (i == null) {
            c.reply(c.t("புரியவில்லை.", "Sorry, I didn't get that."));
            return;
        }
        Context ctx = c.context().getApplicationContext();
        boolean ta = c.tamil();
        if (i.type == BillPlanIntent.Type.SET_SALARY) {
            setSalary(c, ctx, i);
            return;
        }
        if (!SmsInsights.canReadInbox(ctx)) {
            c.reply(c.t("மெசேஜ்களைப் படிக்க அனுமதி இல்லை. அமைப்புகளில் 'Allow feature permissions' அழுத்துங்கள்.",
                    "I need permission to read your messages first. In Settings, tap Allow feature permissions."));
            return;
        }
        c.progress(c.t("உங்கள் பில்களையும் தொடர் கட்டணங்களையும் பார்க்கிறேன்...", "Going through your bills and recurring charges..."), null);
        WORK.execute(() -> {
            String text;
            try {
                LocalDate today = LocalDate.now();
                LocalDate from, to;
                switch (i.type == BillPlanIntent.Type.PLAN ? i.period : BillPlanIntent.Period.MONTH) {
                    case WEEK:
                        from = today;
                        to = today.plusDays(6);
                        break;
                    case NEXT_WEEK:
                        from = today.plusDays(7);
                        to = today.plusDays(13);
                        break;
                    case NEXT_MONTH:
                        from = BillPlanner.monthStart(today.plusMonths(1));
                        to = BillPlanner.monthEnd(from);
                        break;
                    default:
                        from = BillPlanner.monthStart(today);
                        to = BillPlanner.monthEnd(today);
                }
                BillPlanner.Plan plan = gather(ctx, from, to, today);
                BillPlanner.Money money = money(ctx, today);
                switch (i.type) {
                    case AFFORD:
                        text = BillPlanText.afford(plan, money, today, ta);
                        break;
                    case PAY_ORDER:
                        text = BillPlanText.payOrder(plan, today, ta);
                        break;
                    default:
                        // What is left of the salary only makes sense against the whole month.
                        text = BillPlanText.plan(plan, i.period, i.period == BillPlanIntent.Period.MONTH ? money : null, today, ta);
                }
            } catch (RuntimeException e) {
                text = ta ? "மன்னிக்கவும், மெசேஜ்களைப் படிக்க முடியவில்லை." : "Sorry, I couldn't read your messages.";
            }
            String reply = text;
            MainThread.get().post(() -> c.reply(reply));
        });
    }

    /** Reads the inbox through the other features' scanners. Background thread only. */
    static BillPlanner.Plan gather(Context ctx, LocalDate from, LocalDate to, LocalDate today) {
        ZoneId zone = ZoneId.systemDefault();
        List<SmsInsights.Message> year = SmsInsights.inbox(ctx, SUBSCRIPTION_DAYS);
        long billsSince = System.currentTimeMillis() - BillScan.DAYS * 86_400_000L;
        long cardsSince = System.currentTimeMillis() - CardBills.DAYS * 86_400_000L;
        List<SmsInsights.Message> forBills = new java.util.ArrayList<>();
        List<SmsInsights.Message> forCards = new java.util.ArrayList<>();
        for (SmsInsights.Message m : year) {
            if (m.at >= billsSince) forBills.add(m);
            if (m.at >= cardsSince) forCards.add(m);
        }
        // The same stores those features write: bills and cards the user said are paid, payees no longer tracked.
        List<DueBill> bills = BillScan.withUserPaid(BillScan.scan(forBills, zone), keys(ctx, "billdue", "paid"));
        List<CardBill> cards = CardBills.withUserPaid(CardBills.scan(forCards, zone), keys(ctx, "expenses", "card_paid"));
        List<Subscription> subs = SubscriptionDetector.detect(PaymentSms.fromMessages(year), today, zone, keys(ctx, "subscriptions", "ignored"));
        return BillPlanner.build(bills, cards, subs, from, to, today);
    }

    static BillPlanner.Money money(Context ctx, LocalDate today) {
        ZoneId zone = ZoneId.systemDefault();
        long start = BillPlanner.monthStart(today).atStartOfDay(zone).toInstant().toEpochMilli();
        long end = BillPlanner.monthStart(today.plusMonths(1)).atStartOfDay(zone).toInstant().toEpochMilli();
        List<Entry> all = MoneyStore.all(ctx);
        double income = Ledger.sum(Ledger.select(all, true, start, end, Ledger.Filter.NONE));
        double spent = Ledger.sum(Ledger.select(all, false, start, end, Ledger.Filter.NONE));
        JsonStore store = JsonStore.of(ctx, STORE);
        double salary;
        try {
            salary = Double.parseDouble(store.string(KEY_SALARY, "0"));
        } catch (NumberFormatException e) {
            salary = 0;
        }
        return new BillPlanner.Money(salary, (int) store.number(KEY_SALARY_DAY, 0), income, spent, MoneyStore.budget(ctx));
    }

    private static Set<String> keys(Context ctx, String store, String key) {
        Set<String> out = new HashSet<>();
        JSONArray a = JsonStore.of(ctx, store).array(key);
        for (int k = 0; k < a.length(); k++) out.add(a.optString(k));
        return out;
    }

    private static void save(Context ctx, int day, double amount) {
        JsonStore store = JsonStore.of(ctx, STORE);
        store.put(KEY_SALARY_DAY, (long) day);
        if (amount > 0) store.put(KEY_SALARY, Double.toString(amount));
    }

    private static void setSalary(Conversation c, Context ctx, BillPlanIntent i) {
        boolean ta = c.tamil();
        if (i.salary > 0) {
            save(ctx, i.salaryDay, i.salary);
            c.reply(BillPlanText.salarySaved(i.salaryDay, i.salary, ta));
            return;
        }
        save(ctx, i.salaryDay, 0);
        double known = money(ctx, LocalDate.now()).salary;
        if (known > 0) {
            c.reply(BillPlanText.salarySaved(i.salaryDay, known, ta));
            return;
        }
        c.ask(BillPlanText.salarySaved(i.salaryDay, 0, ta) + c.t(" கையில் வரும் சம்பளம் எவ்வளவு? வேண்டாம் என்றால் 'வேண்டாம்' என்று சொல்லுங்கள்.",
                " How much is your take-home? Say the amount, or say skip."), reply -> {
            double amount = Amounts.rupees(reply.toLowerCase(java.util.Locale.ROOT).replaceAll("(?<=\\d),(?=\\d)", ""));
            if (amount >= 1000) {
                save(ctx, i.salaryDay, amount);
                c.reply(BillPlanText.salarySaved(i.salaryDay, amount, ta));
                return true;
            }
            if (c.isNo(reply) || reply.toLowerCase(java.util.Locale.ROOT).matches(".*\\b(?:skip|later|not now|never mind)\\b.*") || reply.contains("வேண்டாம்")) {
                c.reply(c.t("சரி, தேதியை மட்டும் வைத்துக்கொள்கிறேன்.", "Okay, I'll go by the date alone."));
                return true;
            }
            return false;
        });
    }
}
