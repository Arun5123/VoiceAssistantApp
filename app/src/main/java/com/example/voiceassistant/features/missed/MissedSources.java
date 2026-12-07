package com.example.voiceassistant.features.missed;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.focusfilter.AwayClock;
import com.example.voiceassistant.features.focusfilter.AwayWindow;
import com.example.voiceassistant.features.focusfilter.ContactBook;
import com.example.voiceassistant.features.focusfilter.Entry;
import com.example.voiceassistant.features.focusfilter.Importance;
import com.example.voiceassistant.features.focusfilter.MessageLog;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.services.NotificationReaderService;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.ZoneId;
import java.util.Map;

/**
 * Reads what "what did I miss" summarises: unread notifications, today's call log, the reminders
 * {@code ReminderScheduler} keeps, and recent SMS (for bills). Each source is optional: without
 * its permission it is simply left out. Call off the main thread.
 */
final class MissedSources {
    private MissedSources() {}

    private static final String TAG = "MissedSources";

    /** The SharedPreferences file ReminderScheduler stores reminders in: id -> {"text","at"}. */
    private static final String REMINDER_PREFS = "Reminders";
    /** Bill SMS arrive a week or two before the due date. */
    private static final int SMS_DAYS = 20;
    private static final int MAX_CALLS = 200;

    static Report gather(Context ctx, String ownerName) {
        return gather(ctx, ownerName, AwayWindow.HINT_ANY);
    }

    /**
     * {@code hint}: what the user said they were doing ({@link AwayWindow#hintOf}). With a known away
     * stretch (focus, drive, meeting, DND, or the screen off for over half an hour) the report covers
     * just that stretch and carries the sorted messages; otherwise it covers today as before.
     */
    static Report gather(Context ctx, String ownerName, String hint) {
        Report r = new Report(System.currentTimeMillis(), ZoneId.systemDefault(), ownerName);
        try {
            AwayWindow.Period away = AwayClock.window(ctx, hint);
            if (away != null) {
                r.since = away.start;
                r.sinceKind = away.kind;
                readEvents(ctx, r);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't work out the away stretch", e);
            r.since = 0;
            r.events.clear();
        }
        // Each source on its own: one that fails (a revoked permission, a provider error) is left
        // out instead of losing the whole catch-up.
        try {
            r.canSeeNotifications = NotificationReaderService.isEnabled(ctx);
            for (NotificationReaderService.Item n : Jarvis.unreadNotifications(ctx)) {
                r.notes.add(new Report.Note(n.packageName, n.appName, n.title));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read notifications", e);
        }
        r.canSeeCalls = granted(ctx, Manifest.permission.READ_CALL_LOG);
        if (r.canSeeCalls) readCalls(ctx, r);
        try {
            readReminders(ctx, r);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read reminders", e);
        }
        r.canSeeSms = SmsInsights.canReadInbox(ctx);
        if (r.canSeeSms) {
            try {
                for (SmsInsights.Message m : SmsInsights.inbox(ctx, SMS_DAYS)) r.sms.add(new Report.Sms(m.sender, m.body, m.at));
            } catch (RuntimeException e) {
                Log.w(TAG, "Couldn't read SMS", e);
                r.sms.clear();
            }
        }
        return r;
    }

    private static void readCalls(Context ctx, Report r) {
        String[] cols = {CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE};
        try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols, CallLog.Calls.DATE + " >= ?",
                new String[]{String.valueOf(r.callsFrom())}, CallLog.Calls.DATE + " DESC")) {
            while (c != null && c.moveToNext() && r.calls.size() < MAX_CALLS) {
                r.calls.add(new Report.Call(c.getString(0), c.getString(1), c.getInt(2), c.getLong(3)));
            }
        } catch (RuntimeException e) { // revoked meanwhile, or a provider error
            Log.w(TAG, "Couldn't read the call log", e);
            r.calls.clear();
            r.canSeeCalls = false;
        }
    }

    /** The sorted message log since the start, plus unread notifications it may not have seen. */
    private static void readEvents(Context ctx, Report r) {
        ContactBook book = ContactBook.get();
        book.refreshIfStale(ctx);
        r.events.addAll(MessageLog.since(ctx, r.since));
        for (NotificationReaderService.Item n : Jarvis.unreadNotifications(ctx)) {
            if (n.time < r.since || n.packageName.equals(ctx.getPackageName())) continue;
            String sender = n.groupChat && n.conversationTitle != null && !n.conversationTitle.isEmpty()
                    ? n.conversationTitle + ": " + n.title : n.title;
            if (logged(r.events, n.packageName, sender, n.text)) continue;
            Importance.Verdict v = Importance.classify(n.packageName, sender, n.text, n.groupChat, book);
            r.events.add(new Entry(n.packageName, sender, v.kind == Importance.Kind.OTP ? "" : n.text, n.groupChat, n.time, v.kind, v.level));
        }
    }

    private static boolean logged(java.util.List<Entry> events, String pkg, String sender, String text) {
        for (Entry e : events) {
            if (e.app.equals(pkg) && (e.sender.equalsIgnoreCase(sender) || e.person().equalsIgnoreCase(sender))
                    && (e.text.equals(text == null ? "" : text.trim()) || e.text.isEmpty())) return true;
        }
        return false;
    }

    private static void readReminders(Context ctx, Report r) {
        SharedPreferences prefs = ctx.getSharedPreferences(REMINDER_PREFS, Context.MODE_PRIVATE);
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                r.reminders.add(new Report.Reminder(o.optString("text"), o.getLong("at")));
            } catch (JSONException ignored) {
                // ReminderScheduler drops corrupt entries itself
            }
        }
    }

    private static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }
}
