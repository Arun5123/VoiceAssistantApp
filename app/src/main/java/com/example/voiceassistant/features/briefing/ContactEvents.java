package com.example.voiceassistant.features.briefing;

import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.util.Log;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads birthdays and anniversaries saved in the phone's contacts. Call off the main thread. */
final class ContactEvents {
    private static final String TAG = "ContactEvents";

    private ContactEvents() {}

    static List<ContactDates.Entry> load(Context context) {
        List<ContactDates.Entry> out = new ArrayList<>();
        if (!ContactHelper.hasPermission(context)) return out;
        String[] projection = {
                ContactsContract.Data.CONTACT_ID,
                ContactsContract.Data.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Event.START_DATE,
                ContactsContract.CommonDataKinds.Event.TYPE};
        String selection = ContactsContract.Data.MIMETYPE + " = ? AND " + ContactsContract.CommonDataKinds.Event.TYPE + " IN (?, ?)";
        String[] args = {ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                String.valueOf(ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY),
                String.valueOf(ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY)};
        // A contact linked from several accounts repeats its birthday once per account.
        Set<String> seen = new HashSet<>();
        try (Cursor c = context.getContentResolver().query(ContactsContract.Data.CONTENT_URI, projection, selection, args, null)) {
            while (c != null && c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                int[] date = ContactDates.parse(c.getString(2));
                if (id == null || name == null || date == null) continue;
                int kind = c.getInt(3) == ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY
                        ? ContactDates.ANNIVERSARY : ContactDates.BIRTHDAY;
                if (!seen.add(id + "|" + kind)) continue;
                out.add(new ContactDates.Entry(id, name, kind, date[1], date[2], date[0]));
            }
        } catch (SecurityException e) {
            Log.w(TAG, "Contacts permission missing");
        } catch (Exception e) {
            Log.e(TAG, "Failed to read contact events", e);
        }
        return out;
    }

    /** Contacts with a phone number, by contact id (needed to send a wish). */
    static Map<String, Contact> phonesById(Context context) {
        Map<String, Contact> map = new HashMap<>();
        for (Contact contact : ContactHelper.loadContactsWithPhones(context)) map.put(contact.getId(), contact);
        return map;
    }
}
