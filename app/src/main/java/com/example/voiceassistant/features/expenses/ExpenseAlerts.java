package com.example.voiceassistant.features.expenses;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.money.MoneyStore;
import com.example.voiceassistant.features.sms.SmsInsights;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The phone side of the expenses feature: reading the inbox, remembering what the user marked paid
 * and what was already said, and two daily checks. At 9 AM: credit card bills due in 3 days or
 * 1 day ("Heads up: your HDFC card bill of 18,240 rupees is due on Friday..."). At 8:45 PM: unusual
 * spending that day, said at most once a day. When Jarvis can't talk, a notification instead.
 */
public final class ExpenseAlerts {
    private ExpenseAlerts() {}

    private static final String TAG = "ExpenseAlerts";
    static final String STORE = "expenses";
    private static final String KEY_CARD_ON = "card_reminders_on";
    private static final String KEY_SPEND_ON = "spending_alerts_on";
    private static final String KEY_PAID = "card_paid";
    private static final String KEY_REMINDED = "card_reminded";
    private static final String KEY_WARNED = "warned";
    private static final String KEY_WARN_DAY = "warn_day";
    /** billdue keeps its own "already alerted" and "paid" lists; we add card bills there so it doesn't repeat us. */
    private static final String BILLDUE_STORE = "billdue";
    private static final String BILLDUE_CARD = "credit card";

    private static final int REQUEST_CARD = 0xE7A1;
    private static final int REQUEST_SPEND = 0xE7A2;
    private static final int NOTIFY_CARD = 0xE7A1;
    private static final int NOTIFY_SPEND = 0xE7A2;
    private static final String EXTRA_KIND = "expenses_kind";
    private static final int CARD_HOUR = 9, CARD_MINUTE = 0;
    private static final int SPEND_HOUR = 20, SPEND_MINUTE = 45;
    /** Days of inbox for spending: this month plus three full months before it. */
    static final int SPEND_DAYS = 125;

    // ------------------------------------------------------------------ settings

    static boolean cardOn(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_CARD_ON, true);
    }

    static boolean spendOn(Context c) {
        return JsonStore.of(c, STORE).flag(KEY_SPEND_ON, true);
    }

    static void setAlerts(Context context, boolean on) {
        JsonStore s = JsonStore.of(context, STORE);
        s.put(KEY_CARD_ON, on);
        s.put(KEY_SPEND_ON, on);
        if (on) schedule(context);
        else {
            Jarvis.cancel(context, Receiver.class, REQUEST_CARD);
            Jarvis.cancel(context, Receiver.class, REQUEST_SPEND);
        }
    }

    /** Books the next 9 AM and 8:45 PM checks (app start, boot, and after each check). */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (cardOn(app)) book(app, REQUEST_CARD, "card", CARD_HOUR, CARD_MINUTE);
        if (spendOn(app)) book(app, REQUEST_SPEND, "spend", SPEND_HOUR, SPEND_MINUTE);
    }

    private static void book(Context app, int request, String kind, int hour, int minute) {
        LocalDateTime at = LocalDate.now().atTime(hour, minute);
        if (!at.isAfter(LocalDateTime.now())) at = at.plusDays(1);
        Intent extras = new Intent();
        extras.putExtra(EXTRA_KIND, kind);
        Jarvis.scheduleAt(app, Receiver.class, request, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), extras);
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            String kind = intent == null ? null : intent.getStringExtra(EXTRA_KIND);
            schedule(app);
            if (kind == null) return;
            PendingResult result = goAsync();
            new Thread(() -> {
                try {
                    if (kind.equals("card") && cardOn(app)) cardCheck(app);
                    else if (kind.equals("spend") && spendOn(app)) spendCheck(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Expense check failed", e);
                } finally {
                    result.finish();
                }
            }, "expenses").start();
        }
    }

    // ------------------------------------------------------------------ data (background thread only)

    /** Bank spending of the last {@code days} days plus the expenses the user told Jarvis, newest first. */
    static List<Txn> spending(Context context, int days) {
        List<Txn> out = new ArrayList<>(Spending.fromMessages(SmsInsights.inbox(context, days)));
        long since = System.currentTimeMillis() - days * 86_400_000L;
        for (Txn t : Spending.fromTracker(MoneyStore.all(context), out)) if (t.at >= since) out.add(t);
        out.sort((a, b) -> Long.compare(b.at, a.at));
        return out;
    }

    /** Card bills in the inbox with the user's "mark it paid" applied. */
    static List<CardBill> cardBills(Context context) {
        List<CardBill> bills = CardBills.scan(SmsInsights.inbox(context, CardBills.DAYS), ZoneId.systemDefault());
        return CardBills.withUserPaid(bills, keys(context, STORE, KEY_PAID));
    }

    static CardFlows.Actions actions(Context context) {
        Context app = context.getApplicationContext();
        return bill -> {
            LocalDate today = LocalDate.now();
            add(app, STORE, KEY_PAID, List.of(bill.key()), CardBills::prune, today);
            if (bill.due != null) {
                // billdue would otherwise bring the same bill up again the evening before.
                add(app, BILLDUE_STORE, "paid", List.of(BILLDUE_CARD + "|" + bill.due), null, today);
            }
        };
    }

    // ------------------------------------------------------------------ the checks

    static void cardCheck(Context context) {
        if (!SmsInsights.canReadInbox(context)) return;
        LocalDate today = LocalDate.now();
        List<CardBill> bills = cardBills(context);
        List<CardBills.Reminder> due = CardBills.reminders(bills, today, keys(context, STORE, KEY_REMINDED));
        if (due.isEmpty()) return;
        List<String> given = new ArrayList<>();
        List<String> billdue = new ArrayList<>();
        for (CardBills.Reminder r : due) {
            given.add(r.key());
            if (r.stage == 1 && r.bill.due != null) billdue.add(BILLDUE_CARD + "|" + r.bill.due);
        }
        add(context, STORE, KEY_REMINDED, given, CardBills::prune, today);
        if (!billdue.isEmpty()) add(context, BILLDUE_STORE, "alerted", billdue, null, today);
        boolean last4 = ExpenseText.needLast4(bills);
        boolean ta = Jarvis.tamil(context);
        CardFlows.Actions actions = actions(context);
        MainThread.get().post(() -> {
            if (Jarvis.converse(c -> CardFlows.remind(c, due, today, last4, actions))) return;
            List<String> lines = new ArrayList<>();
            for (CardBills.Reminder r : due) lines.add(ExpenseText.cardLine(r.bill, today, last4, ta));
            Jarvis.notify(context, NOTIFY_CARD, ta ? "கிரெடிட் கார்டு பில்" : "Credit card bill due", String.join(" ", lines));
        });
    }

    static void spendCheck(Context context) {
        if (!SmsInsights.canReadInbox(context)) return;
        JsonStore store = JsonStore.of(context, STORE);
        LocalDate today = LocalDate.now();
        if (today.toString().equals(store.string(KEY_WARN_DAY, ""))) return; // once a day at most
        ZoneId zone = ZoneId.systemDefault();
        List<SpendWarnings.Warning> ws = SpendWarnings.find(spending(context, SPEND_DAYS), today, zone,
                keys(context, STORE, KEY_WARNED));
        if (ws.isEmpty()) return;
        List<String> given = new ArrayList<>();
        for (SpendWarnings.Warning w : ws) given.add(w.key);
        add(context, STORE, KEY_WARNED, given, (k, d) -> SpendWarnings.prune(k, System.currentTimeMillis()), today);
        store.put(KEY_WARN_DAY, today.toString());
        boolean ta = Jarvis.tamil(context);
        String text = ExpenseText.warnings(ws, today, zone, ta);
        MainThread.get().post(() -> {
            if (Jarvis.converse(c -> c.say(text, false, null))) return;
            Jarvis.notify(context, NOTIFY_SPEND, ta ? "செலவு எச்சரிக்கை" : "Unusual spending", text);
        });
    }

    // ------------------------------------------------------------------ small stored lists

    interface Pruner {
        List<String> prune(Collection<String> keys, LocalDate today);
    }

    static Set<String> keys(Context context, String store, String key) {
        Set<String> out = new LinkedHashSet<>();
        JSONArray a = JsonStore.of(context, store).array(key);
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    private static synchronized void add(Context context, String store, String key, List<String> more, Pruner pruner,
                                         LocalDate today) {
        Set<String> all = keys(context, store, key);
        all.addAll(more);
        Collection<String> kept = pruner == null ? all : pruner.prune(all, today);
        JSONArray a = new JSONArray();
        for (String k : new LinkedHashSet<>(kept)) a.put(k);
        JsonStore.of(context, store).put(key, a);
    }
}
