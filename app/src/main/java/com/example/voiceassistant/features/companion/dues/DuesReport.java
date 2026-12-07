package com.example.voiceassistant.features.companion.dues;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.expenses.CardBills;
import com.example.voiceassistant.features.ledger.LedgerBook;
import com.example.voiceassistant.features.ledger.LedgerStore;
import com.example.voiceassistant.features.ledger.LedgerText;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.features.subscriptions.Subscription;
import com.example.voiceassistant.features.subscriptions.SubscriptionDetector;

import org.json.JSONArray;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

/**
 * "What do I owe this week": the known bills, card statements and recurring charges bucketed into overdue /
 * this week / next week / later, with the known account balances and what is left after this week's bills.
 * Nothing new is parsed: bills, cards and subscriptions come from the same scans as {@code billdue} and
 * {@code billplan}, balances from the money book ({@code ledger}). Reads SMS: call from a background thread.
 */
public final class DuesReport {
    private static final String TAG = "DuesReport";
    /** Inbox days for the recurring charges: a year and a bit, as billplan reads them. */
    private static final int SUBSCRIPTION_DAYS = 400;
    private static final long DAY_MS = 86_400_000L;

    private DuesReport() {}

    /** One unpaid item. {@code bucket} is "overdue", "this week", "next week" or "later". */
    public static final class Line {
        public final String what;
        public final long amountPaise;
        public final long dueMillis;
        public final String bucket;
        public final String source;

        public Line(String what, long amountPaise, long dueMillis, String bucket, String source) {
            this.what = what;
            this.amountPaise = amountPaise;
            this.dueMillis = dueMillis;
            this.bucket = bucket;
            this.source = source;
        }

        @Override
        public String toString() {
            return what + " " + amountPaise + " " + bucket + " (" + source + ")";
        }
    }

    /** The bucketed lines, in the same order for every call. Empty when nothing is known or SMS is not allowed. */
    public static List<Line> lines(Context ctx) {
        return snapshot(ctx, Clock.systemDefaultZone()).lines;
    }

    /**
     * One short spoken paragraph about this week and next week, or "" when nothing is known. Money is spoken,
     * so callers must not speak it on a locked phone.
     */
    public static String speakWeekly(Context ctx) {
        try {
            Clock clock = Clock.systemDefaultZone();
            Snapshot s = snapshot(ctx, clock);
            return DuesText.speak(s.lines, s.balances, LocalDate.now(clock), clock.getZone(), clock.millis());
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't make the dues report: " + e.getMessage());
            return "";
        }
    }

    /** What one read of the phone gives: the lines and the balances. */
    static final class Snapshot {
        final List<Line> lines;
        final List<DuesCore.Balance> balances;

        Snapshot(List<Line> lines, List<DuesCore.Balance> balances) {
            this.lines = lines;
            this.balances = balances;
        }
    }

    /** Reads the phone. Every failure gives an empty snapshot. */
    static Snapshot snapshot(Context ctx, Clock clock) {
        List<Line> lines = new ArrayList<>();
        List<DuesCore.Balance> balances = new ArrayList<>();
        try {
            Context app = ctx.getApplicationContext();
            ZoneId zone = clock.getZone();
            LocalDate today = LocalDate.now(clock);
            long now = clock.millis();
            if (SmsInsights.canReadInbox(app)) {
                List<SmsInsights.Message> year = SmsInsights.inbox(app, SUBSCRIPTION_DAYS);
                List<DueBill> bills = BillScan.withUserPaid(BillScan.scan(recent(year, now, BillScan.DAYS), zone),
                        keys(app, "billdue", "paid"));
                List<CardBill> cards = CardBills.withUserPaid(CardBills.scan(recent(year, now, CardBills.DAYS), zone),
                        keys(app, "expenses", "card_paid"));
                List<Subscription> subs = SubscriptionDetector.detect(PaymentSms.fromMessages(year), today, zone,
                        keys(app, "subscriptions", "ignored"));
                lines = DuesCore.lines(bills, cards, subs, today, zone);
            }
            balances = balancesOf(app, now, zone);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the dues: " + e.getMessage());
        }
        return new Snapshot(lines, balances);
    }

    /** The messages that arrived in the last {@code days} days. */
    static List<SmsInsights.Message> recent(List<SmsInsights.Message> inbox, long now, int days) {
        long since = now - days * DAY_MS;
        List<SmsInsights.Message> out = new ArrayList<>();
        for (SmsInsights.Message m : inbox) if (m.at >= since) out.add(m);
        return out;
    }

    /** Known balances of the accounts that hold money (bank, debit card, wallet), from the money book. */
    static List<DuesCore.Balance> balancesOf(Context app, long now, ZoneId zone) {
        List<DuesCore.Balance> out = new ArrayList<>();
        List<LedgerBook.AccountView> views = LedgerStore.read(app, b -> b.accounts(now, TimeZone.getTimeZone(zone)));
        for (LedgerBook.AccountView v : views) {
            if (!v.account.holdsMoney()) continue;
            double amount = v.hasStatedBalance && v.estimateReliable ? v.best() : Double.NaN;
            boolean flagged = v.negative || v.implausibleJump;
            out.add(new DuesCore.Balance(LedgerText.say(v.account, v.name, false), amount, v.statedAt, flagged));
        }
        return out;
    }

    /** A store's string list, e.g. the user's "paid" keys. Empty set when there is none. */
    static Set<String> keys(Context ctx, String store, String key) {
        Set<String> out = new HashSet<>();
        try {
            JSONArray a = JsonStore.of(ctx, store).array(key);
            for (int k = 0; k < a.length(); k++) out.add(a.optString(k));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read " + store + "/" + key + ": " + e.getMessage());
        }
        return out;
    }
}
