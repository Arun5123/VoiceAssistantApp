package com.example.voiceassistant.features.devkit;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import androidx.core.content.ContextCompat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Tomorrow's first meeting from the phone's calendar. Only reads when the calendar permission is already granted; never writes. */
final class DevCalendar {
    private DevCalendar() {}

    /** "Standup at 10:00 AM" for the first timed event on {@code day}, or null (no permission, no events, any error). Background thread. */
    static String firstMeeting(Context context, LocalDate day, ZoneId zone) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null;
        long from = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long to = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, from);
        ContentUris.appendId(b, to);
        try (Cursor c = context.getContentResolver().query(b.build(),
                new String[] {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY},
                null, null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (c != null && c.moveToNext()) {
                if (c.getInt(2) == 1) continue;
                String title = c.getString(0);
                long begin = c.getLong(1);
                return (title == null || title.trim().isEmpty() ? "a meeting" : title.trim()) + " at " + Convert.clock(Instant.ofEpochMilli(begin).atZone(zone));
            }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }
}
