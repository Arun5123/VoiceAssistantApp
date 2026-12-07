package com.example.voiceassistant.features.billdue;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.sms.SmsInsights;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Bill due alerts: every evening at 7:30 the SMS inbox is scanned for bills due today or tomorrow
 * that no later message says were paid, and Jarvis brings each up once ("Heads up: your
 * electricity bill of 1,240 rupees is due tomorrow. Shall I remind you again tomorrow morning?").
 * When Jarvis is busy or not running it posts a notification instead. "Stop bill alerts" turns it off.
 */
public final class BillDue {
    private BillDue() {}

    private static final String TAG = "BillDue";
    static final String STORE = "billdue";
    private static final String KEY_ON = "alerts_on";
    private static final String KEY_ALERTED = "alerted";
    private static final String KEY_PAID = "paid";
    /** {"2026-11-05": "electricity|2026-11-05;credit card|2026-11-05;"}: reminders booked per day. */
    private static final String KEY_REMINDERS = "reminders";
    private static final int HOUR = 19;
    private static final int MINUTE = 30;
    private static final int REQUEST_DAILY = 0xB11D;
    private static final int REQUEST_REMIND = 0xB200; // + 0..255, one per day (BillScan.reminderSlot)
    private static final int NOTIFY_ID = 0xB11D;
    private static final String EXTRA_REMIND = "billdue_remind"; // "kind|date;kind|date"
    private static final String EXTRA_TEXT = "billdue_text";

    static boolean isOn(Context context) {
        return JsonStore.of(context, STORE).flag(KEY_ON, true);
    }

    static void setOn(Context context, boolean on) {
        JsonStore.of(context, STORE).put(KEY_ON, on);
        if (on) schedule(context);
        else Jarvis.cancel(context, Receiver.class, REQUEST_DAILY);
    }

    /** Books the next 7:30 PM scan (from app start, boot, and after each scan). */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        if (!isOn(app)) return;
        Jarvis.scheduleDaily(app, Receiver.class, REQUEST_DAILY, HOUR, MINUTE);
    }

    /** The bills in the inbox with the user's "I've paid it" applied. Reads SMS: background thread only. */
    static List<DueBill> scan(Context context) {
        List<DueBill> bills = BillScan.scan(SmsInsights.inbox(context, BillScan.DAYS), ZoneId.systemDefault());
        return BillScan.withUserPaid(bills, keys(context, KEY_PAID));
    }

    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            String remind = intent == null ? null : intent.getStringExtra(EXTRA_REMIND);
            String text = intent == null ? null : intent.getStringExtra(EXTRA_TEXT);
            if (remind == null) schedule(app);
            if (remind == null && !isOn(app)) return;
            PendingResult result = goAsync();
            new Thread(() -> {
                try {
                    if (remind == null) evening(app);
                    else reminder(app, remind, text);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Bill check failed", e);
                } finally {
                    result.finish();
                }
            }, "bill-due").start();
        }
    }

    /** The 7:30 PM scan. */
    static void evening(Context context) {
        if (!SmsInsights.canReadInbox(context)) return;
        LocalDate today = LocalDate.now();
        Set<String> done = keys(context, KEY_ALERTED);
        done.addAll(keys(context, KEY_PAID));
        List<DueBill> bills = BillScan.toAlert(scan(context), today, done);
        if (bills.isEmpty()) return;
        List<String> alerted = new ArrayList<>(keys(context, KEY_ALERTED));
        for (DueBill b : bills) alerted.add(b.key());
        saveKeys(context, KEY_ALERTED, alerted, today);
        boolean ta = Jarvis.tamil(context);
        MainThread.get().post(() -> {
            boolean talking = Jarvis.converse(c -> BillAlert.evening(c, bills, today, actions(context)));
            if (!talking) {
                Jarvis.notify(context, NOTIFY_ID, (ta ? "பில் கட்ட வேண்டும்: " : "Bill due: ") + BillAlert.names(bills),
                        BillText.capitalize(BillText.join(ta, bills, today)) + ".");
            }
        });
    }

    /** A reminder the user asked for; skipped when the bills got paid meanwhile. */
    static void reminder(Context context, String keyList, String fallbackText) {
        Set<String> wanted = new HashSet<>();
        for (String k : keyList.split(";")) if (!k.isEmpty()) wanted.add(k);
        LocalDateTime now = LocalDateTime.now();
        forgetBooked(context, now.toLocalDate());
        List<DueBill> bills = new ArrayList<>();
        boolean scanned = SmsInsights.canReadInbox(context);
        if (scanned) {
            for (DueBill b : scan(context)) {
                if (wanted.contains(b.key()) && !b.paid) bills.add(b);
            }
            if (bills.isEmpty()) return; // paid meanwhile
        }
        String name = Jarvis.ownerName(context);
        boolean ta = Jarvis.tamil(context);
        MainThread.get().post(() -> {
            boolean talking = !bills.isEmpty() && Jarvis.converse(c -> BillAlert.reminder(c, bills, now, name, actions(context)));
            if (talking) return;
            String text = !bills.isEmpty() ? BillText.capitalize(BillText.join(ta, bills, now.toLocalDate())) + "."
                    : fallbackText != null ? fallbackText
                    : ta ? "நீங்கள் கேட்ட ஒரு பில் இன்று கட்ட வேண்டும்." : "A bill you asked about is due today.";
            Jarvis.notify(context, NOTIFY_ID + 1, ta ? "பில் நினைவூட்டல்" : "Bill reminder", text);
        });
    }

    /** Another feature's bills answer (billcards, P22) offers the same morning reminder. */
    public static void offerMorningReminder(Conversation c, String text, List<DueBill> ahead, LocalDate today) {
        BillAnswers.offerMorning(c, text, ahead, today, actions(c.context().getApplicationContext()));
    }

    /** What the flows do on the phone: alarms for reminders, and a "paid" list. */
    static BillAlert.Actions actions(Context context) {
        Context app = context.getApplicationContext();
        return new BillAlert.Actions() {
            @Override
            public void remind(List<DueBill> bills, LocalDateTime at) {
                // One alarm per day: a second reminder for the same morning joins the first one.
                LocalDate day = at.toLocalDate();
                String keys = book(app, day, bills);
                Intent extras = new Intent();
                extras.putExtra(EXTRA_REMIND, keys);
                extras.putExtra(EXTRA_TEXT, BillText.capitalize(BillText.join(Jarvis.tamil(app), bills, day)) + ".");
                long millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
                Jarvis.scheduleAt(app, Receiver.class, REQUEST_REMIND + BillScan.reminderSlot(day), millis, extras);
            }

            @Override
            public void markPaid(List<DueBill> bills) {
                List<String> paid = new ArrayList<>(keys(app, KEY_PAID));
                for (DueBill b : bills) paid.add(b.key());
                saveKeys(app, KEY_PAID, paid, LocalDate.now());
            }
        };
    }

    /** Adds {@code bills} to the reminders booked for {@code day}; returns that day's keys. */
    private static synchronized String book(Context context, LocalDate day, List<DueBill> bills) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONObject booked = store.object(KEY_REMINDERS);
        String keys = BillScan.mergeKeys(booked.optString(day.toString(), ""), bills);
        JSONObject kept = new JSONObject();
        try {
            for (java.util.Iterator<String> it = booked.keys(); it.hasNext(); ) {
                String d = it.next();
                if (d.compareTo(LocalDate.now().toString()) >= 0) kept.put(d, booked.optString(d));
            }
            kept.put(day.toString(), keys);
        } catch (JSONException e) {
            Log.w(TAG, "Couldn't book the reminder", e);
        }
        store.put(KEY_REMINDERS, kept);
        return keys;
    }

    /** The day's reminder went off: a "remind me in two hours" after it books a fresh one. */
    private static synchronized void forgetBooked(Context context, LocalDate day) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONObject booked = store.object(KEY_REMINDERS);
        if (booked.remove(day.toString()) != null) store.put(KEY_REMINDERS, booked);
    }

    private static Set<String> keys(Context context, String key) {
        Set<String> out = new LinkedHashSet<>();
        JSONArray a = JsonStore.of(context, STORE).array(key);
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    private static void saveKeys(Context context, String key, List<String> keys, LocalDate today) {
        JSONArray a = new JSONArray();
        for (String k : new LinkedHashSet<>(BillScan.prune(keys, today))) a.put(k);
        JsonStore.of(context, STORE).put(key, a);
    }
}
