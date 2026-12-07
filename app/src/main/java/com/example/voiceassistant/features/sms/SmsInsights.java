package com.example.voiceassistant.features.sms;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.money.Categories;
import com.example.voiceassistant.features.money.MoneyStore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What the bank, shop and biller messages say: payments go into the expense tracker (once each),
 * and deliveries and bills are kept for "where is my order" and "any bills due". All on the phone.
 */
public final class SmsInsights {
    private SmsInsights() {}

    private static final String TAG = "SmsInsights";
    private static final String PREFS = "feature_sms";
    private static final String KEY_TRACK = "track_bank_sms";
    private static final String KEY_SEEN = "seen";
    private static final int MAX_SEEN = 2000;

    /** One message as read from the inbox or a broadcast. */
    public static final class Message {
        public final String sender;
        public final String body;
        public final long at;

        public Message(String sender, String body, long at) {
            this.sender = sender;
            this.body = body;
            this.at = at;
        }

        String key() {
            // Not the time: the broadcast and the inbox stamp the same SMS differently.
            return sender + "|" + (body == null ? 0 : body.hashCode());
        }
    }

    public static boolean isTracking(Context context) {
        return prefs(context).getBoolean(KEY_TRACK, true);
    }

    public static void setTracking(Context context, boolean on) {
        prefs(context).edit().putBoolean(KEY_TRACK, on).apply();
    }

    public static boolean canReadInbox(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }

    /** A new SMS: a bank payment is added to expenses at once (when tracking is on). */
    public static void onSms(Context context, Message m) {
        if (!isTracking(context)) return;
        SmsParser.Transaction t = SmsParser.transaction(m.sender, m.body);
        if (t != null && markSeen(context, m)) record(context, t, m.at);
    }

    /** Adds a payment the user hasn't recorded; returns false if it was already added. */
    static boolean addIfNew(Context context, Message m, SmsParser.Transaction t) {
        if (!markSeen(context, m)) return false;
        record(context, t, m.at);
        return true;
    }

    static boolean seen(Context context, Message m) {
        return isSeen(prefs(context).getStringSet(KEY_SEEN, new HashSet<>()), m.key());
    }

    /** Entries are "key#time" (older builds stored just the key). */
    static boolean isSeen(Set<String> seen, String key) {
        if (seen.contains(key)) return true;
        for (String e : seen) {
            int hash = e.lastIndexOf('#');
            if (hash > 0 && e.substring(0, hash).equals(key)) return true;
        }
        return false;
    }

    /**
     * Adds {@code key} seen at {@code at}; when the list is full the oldest entries go, so a
     * payment that was already added is never added again by the next inbox scan.
     */
    static boolean addSeen(Set<String> seen, String key, long at, int max) {
        if (isSeen(seen, key)) return false;
        seen.add(key + "#" + at);
        if (seen.size() > max) {
            List<String> all = new ArrayList<>(seen);
            all.sort((a, b) -> Long.compare(timeOf(a), timeOf(b)));
            for (int i = 0; i < all.size() - max; i++) seen.remove(all.get(i));
        }
        return true;
    }

    private static long timeOf(String entry) {
        int hash = entry.lastIndexOf('#');
        if (hash < 0) return 0;
        try {
            return Long.parseLong(entry.substring(hash + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void record(Context context, SmsParser.Transaction t, long at) {
        String note = (t.merchant.isEmpty() ? (t.credit ? "Bank credit" : "Bank payment") : t.merchant) + " (from SMS)";
        String category = t.credit ? Categories.INCOME : Categories.of(t.merchant);
        MoneyStore.add(context, t.amount, t.credit, category, note, at);
        Log.i(TAG, "Recorded " + (t.credit ? "credit " : "payment ") + t.amount + " " + t.merchant);
    }

    /** Remembers a message so it's never added twice (the inbox scan and the broadcast see the same SMS). */
    private static synchronized boolean markSeen(Context context, Message m) {
        Set<String> seen = new HashSet<>(prefs(context).getStringSet(KEY_SEEN, new HashSet<>()));
        if (!addSeen(seen, m.key(), m.at, MAX_SEEN)) return false;
        prefs(context).edit().putStringSet(KEY_SEEN, seen).apply();
        return true;
    }

    /** Messages received in the last {@code days} days, newest first (needs READ_SMS). */
    public static List<Message> inbox(Context context, int days) {
        List<Message> out = new ArrayList<>();
        if (!canReadInbox(context)) return out;
        long since = System.currentTimeMillis() - days * 86_400_000L;
        Uri uri = Telephony.Sms.Inbox.CONTENT_URI;
        String[] cols = {Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE};
        try (Cursor c = context.getContentResolver().query(uri, cols, Telephony.Sms.DATE + " >= ?",
                new String[]{String.valueOf(since)}, Telephony.Sms.DATE + " DESC")) {
            while (c != null && c.moveToNext()) {
                out.add(new Message(c.getString(0), c.getString(1) == null ? "" : c.getString(1), c.getLong(2)));
            }
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "Couldn't read the SMS inbox: " + e.getMessage());
        }
        noteForOutboundGuard(out);
        return out;
    }

    /**
     * SMS read from the inbox are protected like the ones the receivers see: their wording (hashes only, kept 14 days)
     * may not leave in a web request. Only the last 14 days, so a long read does not push out the recent ones.
     */
    private static void noteForOutboundGuard(List<Message> messages) {
        long recent = System.currentTimeMillis() - 14L * 86_400_000L;
        List<String> bodies = new ArrayList<>();
        for (Message m : messages) if (m.at >= recent) bodies.add(m.body);
        if (!bodies.isEmpty()) com.example.voiceassistant.utils.OutboundGuard.noteSmsBodies(bodies);
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
