package com.example.voiceassistant.features.dialer;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Log;

/** Name and photo for a number, from the contacts. Every lookup is safe: no permission or no match gives "". */
final class ContactNames {
    private ContactNames() {}

    private static Cursor query(Context c, String number, String... cols) {
        if (number == null || number.replaceAll("[^0-9]", "").length() < 3) return null;
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null;
        try {
            return c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), cols, null, null, null);
        } catch (RuntimeException e) {
            Log.w("Dialer", "contact lookup: " + e.getClass().getSimpleName());
            return null;
        }
    }

    static String nameFor(Context c, String number) {
        try (Cursor cur = query(c, number, ContactsContract.PhoneLookup.DISPLAY_NAME)) {
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return cur.getString(0);
        } catch (RuntimeException e) {
            Log.w("Dialer", "name: " + e.getClass().getSimpleName());
        }
        return "";
    }

    static Uri photoFor(Context c, String number) {
        try (Cursor cur = query(c, number, ContactsContract.PhoneLookup.PHOTO_URI)) {
            if (cur != null && cur.moveToFirst() && cur.getString(0) != null) return Uri.parse(cur.getString(0));
        } catch (RuntimeException e) {
            Log.w("Dialer", "photo: " + e.getClass().getSimpleName());
        }
        return null;
    }
}
