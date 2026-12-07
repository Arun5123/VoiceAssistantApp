package com.example.voiceassistant.features.billcards;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Source;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.expenses.CardBills;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.subscriptions.PaymentSms;
import com.example.voiceassistant.features.subscriptions.Subscription;
import com.example.voiceassistant.features.subscriptions.SubscriptionDetector;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads the phone for {@link BillGather} (SMS inbox, the companion's saved messages, the paid lists) and writes "mark it paid". Background thread. */
public final class BillCardsData {
    private BillCardsData() {}

    private static final String TAG = "BillCardsData";
    private static final int SMS_DAYS = 400;
    private static final long DAY_MS = 86_400_000L;
    /** Saved mails and chats are read this far back. */
    private static final int NOTE_DAYS = 30;
    private static final String OWN_STORE = "billcards";
    private static final String OWN_KEY = "paid";

    /** What the bills answer needs: every pending bill, bill SMS that look paid, and unconfirmed bank-payment matches. */
    public static final class Snapshot {
        public final List<PendingBill> pending;
        public final List<DueBill> paid;
        public final List<BillGather.PaymentMatch> looksPaid;

        Snapshot(List<PendingBill> pending, List<DueBill> paid, List<BillGather.PaymentMatch> looksPaid) {
            this.pending = pending;
            this.paid = paid;
            this.looksPaid = looksPaid == null ? new ArrayList<>() : looksPaid;
        }
    }

    /** All pending bills now. Empty when nothing is known; never throws. Reads SMS: call from a background thread. */
    public static List<PendingBill> load(Context ctx) {
        return snapshot(ctx).pending;
    }

    /** Pending bills plus the paid bill SMS (for "your electricity bill looks paid already"). Never throws; background thread. */
    public static Snapshot snapshot(Context ctx) {
        List<DueBill> paid = new ArrayList<>();
        try {
            Context app = ctx.getApplicationContext();
            ZoneId zone = ZoneId.systemDefault();
            LocalDate today = LocalDate.now(zone);
            long now = System.currentTimeMillis();
            BillGather.Inputs in = new BillGather.Inputs();
            in.zone = zone;
            in.paidKeys = keys(app, OWN_STORE, OWN_KEY);
            in.notes = notes(app, now);
            in.sms = new ArrayList<>();
            in.bills = new ArrayList<>();
            in.cards = new ArrayList<>();
            in.subs = new ArrayList<>();
            List<PaymentSms.Payment> payments = new ArrayList<>();
            if (SmsInsights.canReadInbox(app)) {
                List<SmsInsights.Message> year = SmsInsights.inbox(app, SMS_DAYS);
                in.sms = recent(year, now, 60);
                in.bills = BillScan.withUserPaid(BillScan.scan(recent(year, now, BillScan.DAYS), zone), keys(app, "billdue", "paid"));
                in.cards = CardBills.withUserPaid(CardBills.scan(recent(year, now, CardBills.DAYS), zone), keys(app, "expenses", "card_paid"));
                payments = PaymentSms.fromMessages(year);
                in.subs = SubscriptionDetector.detect(payments, today, zone, keys(app, "subscriptions", "ignored"));
                for (DueBill b : in.bills) if (b.paid) paid.add(b);
            }
            List<PendingBill> pending = BillGather.gather(in, today);
            return new Snapshot(pending, paid, BillGather.looksPaidMatches(pending, payments, zone));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't gather the bills: " + e.getClass().getSimpleName());
            return new Snapshot(new ArrayList<PendingBill>(), paid, new ArrayList<>());
        }
    }

    /** True when the app may read the SMS inbox; the answer still includes mails and chats without it. */
    public static boolean canReadSms(Context ctx) {
        try {
            return SmsInsights.canReadInbox(ctx.getApplicationContext());
        } catch (RuntimeException e) {
            return false;
        }
    }

    static List<BillGather.Note> notes(Context app, long now) {
        List<BillGather.Note> out = new ArrayList<>();
        try {
            for (MsgRecord r : MsgStore.recent(app, now - NOTE_DAYS * DAY_MS)) {
                if (r.has(MsgRecord.DELETED) || r.has(MsgRecord.PROMO) || r.source == Source.SMS) continue;
                PendingBill.Source s = r.source.isWhatsApp() ? PendingBill.Source.WHATSAPP
                        : r.source.isMail() ? PendingBill.Source.EMAIL : PendingBill.Source.APP;
                out.add(new BillGather.Note(s, r.who(), r.thread.isEmpty() ? r.text : r.thread + ". " + r.text, r.timeMillis));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the saved messages: " + e.getClass().getSimpleName());
        }
        return out;
    }

    private static List<SmsInsights.Message> recent(List<SmsInsights.Message> inbox, long now, int days) {
        long since = now - days * DAY_MS;
        List<SmsInsights.Message> out = new ArrayList<>();
        for (SmsInsights.Message m : inbox) if (m.at >= since) out.add(m);
        return out;
    }

    private static Set<String> keys(Context ctx, String store, String key) {
        Set<String> out = new HashSet<>();
        try {
            JSONArray a = JsonStore.of(ctx, store).array(key);
            for (int k = 0; k < a.length(); k++) out.add(a.optString(k));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read " + store + "/" + key);
        }
        return out;
    }

    /**
     * "I've paid it": the same paid list billdue / expenses read (so the 7:30 alerts stop too), or billcards' own list for recharges,
     * mails and auto-debits. Never throws.
     */
    public static void markPaid(Context ctx, PendingBill bill) {
        try {
            Context app = ctx.getApplicationContext();
            String store = bill.paidStore;
            String key = OWN_KEY;
            if ("expenses".equals(store)) key = "card_paid";
            else if ("billdue".equals(store)) key = "paid";
            else store = OWN_STORE;
            Set<String> all = keys(app, store, key);
            all.add(bill.paidKey);
            JSONArray a = new JSONArray();
            for (String k : all) a.put(k);
            JsonStore.of(app, store).put(key, a);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't mark the bill paid: " + e.getClass().getSimpleName());
        }
    }
}
