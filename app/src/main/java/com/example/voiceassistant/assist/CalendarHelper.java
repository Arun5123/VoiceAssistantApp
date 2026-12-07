package com.example.voiceassistant.assist;

import android.Manifest;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/** Adds events to, and lists events from, the phone's calendar (Google Calendar, Samsung...). */
public final class CalendarHelper {
    private static final String TAG = "CalendarHelper";
    private static final long DEFAULT_DURATION_MS = 60 * 60 * 1000;

    private CalendarHelper() {}

    public static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    /** Inserts the event (with a 15-minute reminder) into the primary writable calendar. */
    public static boolean addEvent(Context context, String title, long startMillis) {
        long calendarId = primaryCalendarId(context);
        if (calendarId < 0) return false;
        ContentValues values = new ContentValues();
        values.put(CalendarContract.Events.CALENDAR_ID, calendarId);
        values.put(CalendarContract.Events.TITLE, title);
        values.put(CalendarContract.Events.DTSTART, startMillis);
        values.put(CalendarContract.Events.DTEND, startMillis + DEFAULT_DURATION_MS);
        values.put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().getID());
        values.put(CalendarContract.Events.HAS_ALARM, 1);
        try {
            Uri uri = context.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, values);
            if (uri == null) return false;
            ContentValues reminder = new ContentValues();
            reminder.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(uri));
            reminder.put(CalendarContract.Reminders.MINUTES, 15);
            reminder.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
            context.getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, reminder);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "Could not add event", e);
            return false;
        }
    }

    /**
     * An all-day event on the day of {@code dayMillis} (local midnight), with a reminder at 6 PM
     * the evening before.
     */
    public static boolean addAllDayEvent(Context context, String title, long dayMillis) {
        long calendarId = primaryCalendarId(context);
        if (calendarId < 0) return false;
        // All-day events are stored as UTC midnights.
        java.util.Calendar local = java.util.Calendar.getInstance();
        local.setTimeInMillis(dayMillis);
        java.util.Calendar utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(java.util.Calendar.YEAR), local.get(java.util.Calendar.MONTH), local.get(java.util.Calendar.DAY_OF_MONTH));
        ContentValues values = new ContentValues();
        values.put(CalendarContract.Events.CALENDAR_ID, calendarId);
        values.put(CalendarContract.Events.TITLE, title);
        values.put(CalendarContract.Events.ALL_DAY, 1);
        values.put(CalendarContract.Events.DTSTART, utc.getTimeInMillis());
        values.put(CalendarContract.Events.DTEND, utc.getTimeInMillis() + 86_400_000L);
        values.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
        values.put(CalendarContract.Events.HAS_ALARM, 1);
        try {
            Uri uri = context.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, values);
            if (uri == null) return false;
            ContentValues reminder = new ContentValues();
            reminder.put(CalendarContract.Reminders.EVENT_ID, ContentUris.parseId(uri));
            reminder.put(CalendarContract.Reminders.MINUTES, 6 * 60);
            reminder.put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT);
            context.getContentResolver().insert(CalendarContract.Reminders.CONTENT_URI, reminder);
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.e(TAG, "Could not add event", e);
            return false;
        }
    }

    public static final class Event {
        public final String title;
        public final long start;
        public final boolean allDay;

        Event(String title, long start, boolean allDay) {
            this.title = title;
            this.start = start;
            this.allDay = allDay;
        }
    }

    /** Events overlapping [from, to), ordered by start time. */
    public static List<Event> events(Context context, long from, long to) {
        List<Event> out = new ArrayList<>();
        Uri.Builder builder = CalendarContract.Instances.CONTENT_URI.buildUpon();
        // All-day events are stored on UTC days, which can start up to a day either side of local
        // midnight: widen the query, then keep only the ones on the asked days.
        ContentUris.appendId(builder, from - 86_400_000L);
        ContentUris.appendId(builder, to + 86_400_000L);
        String[] projection = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.END};
        try (Cursor c = context.getContentResolver().query(builder.build(), projection, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            while (c != null && c.moveToNext()) {
                String title = c.getString(0);
                long begin = c.getLong(1);
                boolean allDay = c.getInt(2) != 0;
                long end = c.isNull(3) ? begin : c.getLong(3);
                if (!overlaps(begin, end, allDay, from, to)) continue;
                long start = allDay ? localMidnightOfUtcDay(begin) : begin;
                // The same holiday often appears in several calendars; list it once.
                if (seen.add(title + "|" + start)) out.add(new Event(title == null ? "" : title, start, allDay));
            }
        } catch (SecurityException e) {
            Log.w(TAG, "No calendar permission");
        }
        // All-day events first (their UTC start sorts them oddly), then by time.
        java.util.Collections.sort(out, (a, b) -> a.allDay != b.allDay ? (a.allDay ? -1 : 1) : Long.compare(a.start, b.start));
        return out;
    }

    /**
     * Whether an event lies in the local range [from, to). A timed event by its instants; an
     * all-day event (stored as UTC midnights, e.g. 18 Dec 00:00 UTC = 05:30 IST) by its calendar
     * days, so in India yesterday's all-day event doesn't show up today.
     */
    static boolean overlaps(long begin, long end, boolean allDay, long from, long to) {
        if (!allDay) return begin < to && Math.max(end, begin + 1) > from;
        long firstDay = localMidnightOfUtcDay(begin);
        long lastDayEnd = localMidnightOfUtcDay(Math.max(end, begin + 86_400_000L));
        return firstDay < to && lastDayEnd > from;
    }

    /** The local midnight of the calendar date a UTC midnight stands for. */
    static long localMidnightOfUtcDay(long utcMillis) {
        java.util.Calendar utc = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);
        java.util.Calendar local = java.util.Calendar.getInstance();
        local.clear();
        local.set(utc.get(java.util.Calendar.YEAR), utc.get(java.util.Calendar.MONTH), utc.get(java.util.Calendar.DAY_OF_MONTH));
        return local.getTimeInMillis();
    }

    private static long primaryCalendarId(Context context) {
        String[] projection = {CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL};
        long fallback = -1;
        try (Cursor c = context.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, projection,
                CalendarContract.Calendars.VISIBLE + " = 1", null, null)) {
            while (c != null && c.moveToNext()) {
                if (c.getInt(2) < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR) continue;
                if (c.getInt(1) == 1) return c.getLong(0);
                if (fallback < 0) fallback = c.getLong(0);
            }
        } catch (SecurityException e) {
            Log.w(TAG, "No calendar permission");
        }
        return fallback;
    }
}
