package com.example.voiceassistant.features.dialer;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Recent calls, favourites and contact search for the dialer screen. Safe without permissions: they return empty lists. */
final class DialerData {
    private DialerData() {}

    static final class Entry {
        final String name;
        final String number;
        final String detail;
        final boolean missed;
        /** For recent calls: {@link #IN}, {@link #OUT} or {@link #MISSED}; {@link #NONE} for contacts. */
        final int kind;

        static final int NONE = 0;
        static final int IN = 1;
        static final int OUT = 2;
        static final int MISSED = 3;

        Entry(String name, String number, String detail, boolean missed) {
            this(name, number, detail, missed, NONE);
        }

        Entry(String name, String number, String detail, boolean missed, int kind) {
            this.name = name == null ? "" : name;
            this.number = number == null ? "" : number;
            this.detail = detail == null ? "" : detail;
            this.missed = missed;
            this.kind = kind;
        }

        String title() {
            return name.isEmpty() ? DialString.pretty(number) : name;
        }
    }

    private static boolean has(Context c, String p) {
        return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    static List<Entry> recents(Context c, int limit) {
        List<Entry> out = new ArrayList<>();
        if (!has(c, Manifest.permission.READ_CALL_LOG)) return out;
        SimpleDateFormat fmt = new SimpleDateFormat("d MMM, h:mm a", Locale.getDefault());
        String lastKey = "";
        try (Cursor cur = c.getContentResolver().query(CallLog.Calls.CONTENT_URI,
                new String[]{CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE},
                null, null, CallLog.Calls.DATE + " DESC")) {
            while (cur != null && cur.moveToNext() && out.size() < limit) {
                String number = cur.getString(0);
                String name = cur.getString(1);
                int type = cur.getInt(2);
                long date = cur.getLong(3);
                String key = number + "|" + type;
                if (key.equals(lastKey)) continue;
                lastKey = key;
                boolean missed = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE;
                int kind = missed ? Entry.MISSED : type == CallLog.Calls.OUTGOING_TYPE ? Entry.OUT : Entry.IN;
                out.add(new Entry(name, number, fmt.format(new Date(date)), missed, kind));
            }
        } catch (RuntimeException e) {
            Log.w("Dialer", "recents: " + e.getClass().getSimpleName());
        }
        return out;
    }

    private static List<Entry> phones(Context c, Uri uri, String selection, int limit) {
        List<Entry> out = new ArrayList<>();
        if (!has(c, Manifest.permission.READ_CONTACTS)) return out;
        Set<String> seen = new HashSet<>();
        try (Cursor cur = c.getContentResolver().query(uri,
                new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER},
                selection, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC")) {
            while (cur != null && cur.moveToNext() && out.size() < limit) {
                String name = cur.getString(0);
                String number = cur.getString(1);
                if (number == null || !seen.add(name + "|" + DialString.clean(number))) continue;
                out.add(new Entry(name, number, DialString.pretty(number), false));
            }
        } catch (RuntimeException e) {
            Log.w("Dialer", "contacts: " + e.getClass().getSimpleName());
        }
        return out;
    }

    static List<Entry> favourites(Context c) {
        return phones(c, ContactsContract.CommonDataKinds.Phone.CONTENT_URI, ContactsContract.CommonDataKinds.Phone.STARRED + "=1", 60);
    }

    /** All contacts, or those matching a name or a number fragment. */
    static List<Entry> contacts(Context c, String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) return phones(c, ContactsContract.CommonDataKinds.Phone.CONTENT_URI, null, 500);
        return phones(c, Uri.withAppendedPath(ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI, Uri.encode(q)), null, 100);
    }
}
