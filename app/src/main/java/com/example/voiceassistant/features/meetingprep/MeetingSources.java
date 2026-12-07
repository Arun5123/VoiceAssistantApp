package com.example.voiceassistant.features.meetingprep;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.assist.InboxStore;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.services.NotificationReaderService;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads what meeting prep needs from the phone: upcoming timed events with their attendees (the
 * calendar), and recent messages (unread notifications, {@link RecentMessages}, callers' replies
 * in Jarvis's inbox). Background thread only; every source fails on its own.
 */
final class MeetingSources {
    private MeetingSources() {}

    private static final String TAG = "MeetingSources";

    /** Timed events starting in [from, to), not declined, ordered by start. */
    static List<MeetingMatcher.Meeting> upcoming(Context ctx, long from, long to) {
        List<MeetingMatcher.Meeting> out = new ArrayList<>();
        if (!CalendarHelper.hasPermission(ctx)) return out;
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, from);
        ContentUris.appendId(b, to);
        String[] cols = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS, CalendarContract.Instances.OWNER_ACCOUNT};
        java.util.Set<String> seen = new java.util.HashSet<>();
        try (Cursor c = ctx.getContentResolver().query(b.build(), cols, null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (c != null && c.moveToNext()) {
                long begin = c.getLong(2);
                if (c.getInt(3) != 0 || begin < from || begin >= to) continue;
                if (c.getInt(5) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue;
                String title = c.getString(1);
                if (!seen.add((title == null ? "" : title) + "|" + begin)) continue; // same event in two calendars
                long id = c.getLong(0);
                out.add(new MeetingMatcher.Meeting(id, title, begin, c.getString(4), attendees(ctx, id, c.getString(6))));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the calendar", e);
        }
        return out;
    }

    /** Attendee names, without the calendar's owner (the user) and without rooms/resources. */
    private static List<String> attendees(Context ctx, long eventId, String ownerAccount) {
        List<String> out = new ArrayList<>();
        String owner = ownerAccount == null ? "" : ownerAccount.toLowerCase(Locale.ROOT);
        String[] cols = {CalendarContract.Attendees.ATTENDEE_NAME, CalendarContract.Attendees.ATTENDEE_EMAIL,
                CalendarContract.Attendees.ATTENDEE_TYPE};
        try (Cursor c = ctx.getContentResolver().query(CalendarContract.Attendees.CONTENT_URI, cols,
                CalendarContract.Attendees.EVENT_ID + " = ?", new String[]{String.valueOf(eventId)}, null)) {
            while (c != null && c.moveToNext()) {
                String email = c.getString(1) == null ? "" : c.getString(1).trim();
                if (!email.isEmpty() && email.toLowerCase(Locale.ROOT).equals(owner)) continue;
                if (c.getInt(2) == CalendarContract.Attendees.TYPE_RESOURCE || email.contains("resource.calendar")) continue;
                String name = c.getString(0) == null ? "" : c.getString(0).trim();
                if (name.isEmpty() || name.contains("@")) name = MeetingMatcher.nameFromEmail(email);
                if (!name.isEmpty() && !out.contains(name)) out.add(name);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read attendees", e);
        }
        return out;
    }

    /** Everything recent that could relate to a meeting. */
    static List<MeetingMatcher.Item> items(Context ctx) {
        List<MeetingMatcher.Item> out = new ArrayList<>();
        try {
            for (NotificationReaderService.Item n : Jarvis.unreadNotifications(ctx)) {
                boolean email = RecentMessages.isEmail(n.packageName);
                if (!n.messages.isEmpty()) {
                    for (NotificationReaderService.Message m : n.messages) {
                        if (!m.fromMe) out.add(new MeetingMatcher.Item(n.appName, m.sender, m.text, m.time, email));
                    }
                } else if (email || NotificationReaderService.isMessagingApp(n.packageName)) {
                    out.add(new MeetingMatcher.Item(n.appName, n.title, n.text, n.time, email));
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read notifications", e);
        }
        try {
            out.addAll(RecentMessages.all(ctx));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read recent messages", e);
        }
        try {
            long cutoff = System.currentTimeMillis() - RecentMessages.KEEP_MS;
            for (InboxStore.Entry e : InboxStore.all(ctx)) {
                if (!InboxStore.TYPE_CALL.equals(e.type)) continue;
                for (InboxStore.Reply r : e.replies) {
                    if (r.time >= cutoff) out.add(new MeetingMatcher.Item("SMS", e.displayName(), r.text, r.time, false));
                }
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the inbox", e);
        }
        return out;
    }
}
