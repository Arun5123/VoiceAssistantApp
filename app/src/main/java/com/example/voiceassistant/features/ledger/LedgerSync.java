package com.example.voiceassistant.features.ledger;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.sms.SmsInsights;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Gets messages into the book: each incoming SMS (LedgerSmsReceiver), a catch-up scan of the inbox on app start and on
 * demand, and the first-run back-fill of the last 90 days. A message is never stored twice (same sender and text within
 * minutes) and a payment two messages report is one entry. All on the phone, never on the main thread.
 */
public final class LedgerSync {
    private LedgerSync() {}

    private static final String TAG = "LedgerSync";
    /** One worker for everything that touches the inbox or the book. */
    public static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    static final int BACKFILL_DAYS = 90;
    static final int LEDGER_SCHEMA = 2;
    private static final long MIN_GAP_MS = 20 * 60_000L;

    /** What a scan did. */
    public static final class Result {
        public int scanned, added;
        public boolean firstRun, noPermission;
    }

    /** App start: catch up on what arrived while the app was not running (at most every 20 minutes). */
    public static void onAppStart(Context context) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            try {
                long last = LedgerStore.prefs(app).number("last_scan", 0);
                int schema = (int) LedgerStore.prefs(app).number("ledger_schema", 1);
                if (schema < LEDGER_SCHEMA || System.currentTimeMillis() - last >= MIN_GAP_MS || !LedgerStore.prefs(app).flag("backfilled", false)) catchUp(app, false);
            } catch (RuntimeException e) {
                Log.w(TAG, "catch-up failed: " + e.getMessage());
            }
            try {
                weeklyChecks(app);
            } catch (RuntimeException e) {
                Log.w(TAG, "weekly money check failed: " + e.getMessage());
            }
        });
    }

    private static final int NOTIFY_GAP = 0x1ED6, NOTIFY_SENDER = 0x1ED7;

    /**
     * Batch 12 (decision 15), at most weekly: "the money book may be missing SMS" when two balance messages do not agree with the
     * payments between them, and once per new unverified sender "a sender I don't know sent a money message; it is not counted".
     * Blocking: from {@link #WORK}.
     */
    static void weeklyChecks(Context app) {
        if (!LedgerStore.trackingOn(app) || !LedgerStore.hasData(app)) return;
        long now = System.currentTimeMillis();
        boolean ta = com.example.voiceassistant.features.api.Jarvis.tamil(app);
        com.example.voiceassistant.features.api.JsonStore prefs = LedgerStore.prefs(app);
        if (LedgerGap.due(prefs.number("last_gap_check", 0), now)) {
            prefs.put("last_gap_check", now);
            String text = LedgerGap.text(LedgerStore.read(app, b -> LedgerGap.find(b, now)), now, java.util.TimeZone.getDefault(), ta, false);
            if (!text.isEmpty()) com.example.voiceassistant.features.api.Jarvis.notify(app, NOTIFY_GAP, ta ? "பணப் புத்தகம்" : "Money book", text);
        }
        SenderTrust.Lists lists = LedgerStore.senderLists(app);
        java.util.Set<String> told = new java.util.HashSet<>();
        org.json.JSONArray old = prefs.array("told_senders");
        for (int i = 0; i < old.length(); i++) told.add(old.optString(i));
        java.util.Set<String> fresh = LedgerStore.read(app, b -> SenderTrust.newUnknown(b.all(), lists, told));
        if (!fresh.isEmpty()) {
            org.json.JSONArray all = new org.json.JSONArray();
            for (String s : told) all.put(s);
            for (String s : fresh) all.put(s);
            prefs.put("told_senders", all);
            String names = String.join(", ", fresh);
            String text = ta ? names + " என்ற அனுப்புநர் பணம் தொடர்பான மெசேஜ் அனுப்பினார்; அவர் யார் என்று தெரியாததால் அதை மொத்தத்தில் சேர்க்கவில்லை. சேர்க்க 'trust sender " + names.split(",")[0] + "' என்று சொல்லுங்கள்."
                    : "A sender I don't know (" + names + ") sent a money message, so it is not counted in your totals. Say trust sender " + names.split(",")[0] + " if it is your bank.";
            com.example.voiceassistant.features.api.Jarvis.notify(app, NOTIFY_SENDER, ta ? "பணப் புத்தகம்" : "Money book", text);
        }
    }

    /** Reads the inbox for what the book lacks. Blocking: call from {@link #WORK}. {@code force} also scans again right after a scan. */
    public static Result catchUp(Context context, boolean force) {
        Context app = context.getApplicationContext();
        Result r = new Result();
        if (!LedgerStore.trackingOn(app) && !force) return r;
        if (!SmsInsights.canReadInbox(app)) {
            r.noPermission = true;
            return r;
        }
        long now = System.currentTimeMillis();
        long last = LedgerStore.prefs(app).number("last_scan", 0);
        int schema = (int) LedgerStore.prefs(app).number("ledger_schema", 1);
        boolean backfilled = LedgerStore.prefs(app).flag("backfilled", false);
        if (schema < LEDGER_SCHEMA) {
            LedgerStore.clearKeepNames(app);
            backfilled = false;
            LedgerStore.prefs(app).put("ledger_schema", LEDGER_SCHEMA);
        }
        r.firstRun = !backfilled;
        int days;
        if (!backfilled) {
            days = BACKFILL_DAYS;
        } else {
            long gap = Math.max(0, now - last);
            days = (int) Math.min(BACKFILL_DAYS, Math.max(2, gap / 86_400_000L + 2));
        }
        List<SmsInsights.Message> inbox = SmsInsights.inbox(app, days);
        r.scanned = inbox.size();
        // oldest first, so balances and merges see the messages in the order they happened
        final int[] added = {0};
        LedgerStore.write(app, book -> {
            for (int i = inbox.size() - 1; i >= 0; i--) {
                SmsInsights.Message m = inbox.get(i);
                Parsed p = SmsClassifier.classify(m.sender, m.body, m.at);
                if (book.add(p) == LedgerBook.Added.NEW) added[0]++;
            }
            book.prune(now, LedgerStore.KEEP_MONEY_DAYS, LedgerStore.KEEP_OTHER_DAYS, LedgerStore.MAX_ENTRIES);
            return null;
        });
        r.added = added[0];
        LedgerStore.prefs(app).put("last_scan", now);
        LedgerStore.prefs(app).put("backfilled", true);
        Log.i(TAG, "Scanned " + r.scanned + " messages, " + r.added + " new");
        return r;
    }

    /** One incoming SMS (from the receiver, already off the main thread). */
    public static void onSms(Context context, String sender, String body) {
        Context app = context.getApplicationContext();
        if (!LedgerStore.trackingOn(app)) return;
        // The time it reached this phone, which is how the inbox dates it too: the scan then sees the same message.
        Parsed p = SmsClassifier.classify(sender, body, System.currentTimeMillis());
        LedgerBook.Added a = LedgerStore.add(app, p);
        if (a == LedgerBook.Added.NEW && p.isMoney()) {
            try {
                LedgerNotify.after(app, p);
            } catch (RuntimeException | LinkageError e) {
                Log.w(TAG, "notify failed: " + e.getMessage());
            }
        }
    }
}
