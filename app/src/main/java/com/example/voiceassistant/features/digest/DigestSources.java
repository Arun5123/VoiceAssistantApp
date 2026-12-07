package com.example.voiceassistant.features.digest;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.provider.CallLog;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.billdue.BillScan;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.sms.SmsInsights;
import com.example.voiceassistant.features.tamil.Kurals;
import com.example.voiceassistant.features.tamil.TamilWisdomFeature;
import com.example.voiceassistant.services.NotificationReaderService;

import org.json.JSONArray;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads the digest's local facts (everything except the weather) from the phone. Each source on
 * its own, so a revoked permission only leaves that section out. Background thread only.
 */
final class DigestSources {
    private DigestSources() {}

    private static final String TAG = "DigestSources";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    /** Bills due within this many days are mentioned. */
    private static final int BILL_DAYS = 3;
    /** Chat and mail apps whose notifications count as messages even without chat details. */
    private static final String[] CHAT_APPS = {"whatsapp", "telegram", "messaging", "mms", "com.google.android.gm",
            "outlook", "teams", "instagram", "signal", "slack", "messenger", "com.samsung.android.messaging"};

    static DigestData gather(Context ctx, long missedSince) {
        DigestData d = new DigestData();
        d.hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        d.ownerName = Jarvis.ownerName(ctx);
        try {
            notes(ctx, d);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read notifications", e);
            d.canSeeNotes = false;
        }
        d.canSeeCalls = granted(ctx, Manifest.permission.READ_CALL_LOG);
        if (d.canSeeCalls) calls(ctx, d, Math.max(missedSince, System.currentTimeMillis() - DAY_MS));
        try {
            meetings(ctx, d);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the calendar", e);
            d.canSeeCalendar = false;
        }
        try {
            bills(ctx, d);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read bills", e);
        }
        try {
            kural(ctx, d);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the Thirukkural", e);
        }
        return d;
    }

    private static void notes(Context ctx, DigestData d) {
        d.canSeeNotes = NotificationReaderService.isEnabled(ctx);
        if (!d.canSeeNotes) return;
        for (NotificationReaderService.Item n : Jarvis.unreadNotifications(ctx)) {
            if (!isChat(n.packageName, !n.messages.isEmpty())) continue;
            int count = n.unreadCount;
            if (count <= 0) {
                for (NotificationReaderService.Message m : n.messages) if (!m.fromMe) count++;
            }
            if (!n.messages.isEmpty() && count == 0) continue; // only the user's own replies
            String sender = n.title;
            if (n.groupChat && !n.messages.isEmpty()) sender = n.messages.get(n.messages.size() - 1).sender;
            d.notes.add(new DigestData.Note(n.appName, sender, n.groupChat ? n.conversationTitle : "", count));
        }
    }

    static boolean isChat(String pkg, boolean hasChatMessages) {
        if (hasChatMessages) return true;
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);
        for (String app : CHAT_APPS) if (p.contains(app)) return true;
        return false;
    }

    private static void calls(Context ctx, DigestData d, long since) {
        String[] cols = {CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.DATE};
        try (Cursor c = ctx.getContentResolver().query(CallLog.Calls.CONTENT_URI, cols,
                CallLog.Calls.DATE + " >= ? AND " + CallLog.Calls.TYPE + " = ?",
                new String[]{String.valueOf(since), String.valueOf(CallLog.Calls.MISSED_TYPE)},
                CallLog.Calls.DATE + " DESC")) {
            while (c != null && c.moveToNext() && d.missedCalls.size() < 50) {
                d.missedCalls.add(new DigestData.Call(c.getString(0), c.getString(1), c.getLong(2)));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the call log", e);
            d.missedCalls.clear();
            d.canSeeCalls = false;
        }
    }

    private static void meetings(Context ctx, DigestData d) {
        d.canSeeCalendar = CalendarHelper.hasPermission(ctx);
        if (!d.canSeeCalendar) return;
        long now = System.currentTimeMillis();
        LocalDate today = LocalDate.now();
        long start = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        long end = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Calendar cal = Calendar.getInstance();
        for (CalendarHelper.Event e : CalendarHelper.events(ctx, start, end)) {
            if (e.title == null || e.title.trim().isEmpty()) continue;
            if (e.allDay) {
                d.meetings.add(new DigestData.Meeting(e.title, -1, 0));
            } else if (e.start >= now - 15 * 60_000L) {
                cal.setTimeInMillis(e.start);
                d.meetings.add(new DigestData.Meeting(e.title, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)));
            }
        }
    }

    private static void bills(Context ctx, DigestData d) {
        if (!SmsInsights.canReadInbox(ctx)) return;
        ZoneId zone = ZoneId.systemDefault();
        List<DueBill> all = BillScan.scan(SmsInsights.inbox(ctx, BillScan.DAYS), zone);
        // The bill-due feature's "I've paid it" list (its own store), so a paid bill isn't read out.
        Set<String> paid = new HashSet<>();
        JSONArray a = JsonStore.of(ctx, "billdue").array("paid");
        for (int i = 0; i < a.length(); i++) paid.add(a.optString(i));
        LocalDate today = LocalDate.now(zone);
        for (DueBill b : BillScan.unpaidBetween(BillScan.withUserPaid(all, paid), today, today.plusDays(BILL_DAYS))) {
            d.bills.add(new DigestData.Bill(b.name, b.amount, (int) ChronoUnit.DAYS.between(today, b.due)));
        }
    }

    private static void kural(Context ctx, DigestData d) {
        Kurals k = TamilWisdomFeature.kurals(ctx);
        Kurals.Kural kural = k == null ? null : k.get(Kurals.ofTheDay(LocalDate.now()));
        if (kural == null) return;
        d.kuralNumber = kural.number;
        d.kuralLines = (kural.line1 + " " + kural.line2).trim();
        d.kuralMeaning = kural.meaning == null ? "" : kural.meaning;
    }

    private static boolean granted(Context ctx, String permission) {
        return ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED;
    }
}
