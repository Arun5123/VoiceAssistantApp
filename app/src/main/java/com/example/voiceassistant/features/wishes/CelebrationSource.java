package com.example.voiceassistant.features.wishes;

import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.util.Log;

import com.example.voiceassistant.assist.CalendarHelper;
import com.example.voiceassistant.features.briefing.ContactDates;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactHelper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads birthdays and anniversaries: contact events (ContactsContract Event rows) and calendar
 * events titled like "Ravi's birthday" (Google's Birthdays calendar, ones the user added).
 * Background thread only; each source is skipped quietly without its permission.
 */
public final class CelebrationSource {
    private CelebrationSource() {}

    private static final String TAG = "CelebrationSource";

    /** Everyone with a date in the next {@code days} days (calendar) plus every contact event. */
    public static List<ContactDates.Entry> load(Context context, int days) {
        return Celebrations.merge(contactEvents(context), calendarEvents(context, days));
    }

    /** Upcoming dates fromDay..toDay away, soonest first; kind -1 for both. */
    public static List<ContactDates.Upcoming> within(Context context, int fromDay, int toDay, int kind) {
        return ContactDates.within(load(context, toDay + 1), LocalDate.now(), fromDay, toDay, kind);
    }

    static List<ContactDates.Entry> contactEvents(Context context) {
        List<ContactDates.Entry> out = new ArrayList<>();
        if (!ContactHelper.hasPermission(context)) return out;
        String[] projection = {ContactsContract.Data.CONTACT_ID, ContactsContract.Data.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Event.START_DATE, ContactsContract.CommonDataKinds.Event.TYPE};
        String selection = ContactsContract.Data.MIMETYPE + " = ? AND " + ContactsContract.CommonDataKinds.Event.TYPE + " IN (?, ?)";
        String[] args = {ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE,
                String.valueOf(ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY),
                String.valueOf(ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY)};
        Set<String> seen = new HashSet<>();
        try (Cursor c = context.getContentResolver().query(ContactsContract.Data.CONTENT_URI, projection, selection, args, null)) {
            while (c != null && c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                int[] date = ContactDates.parse(c.getString(2));
                if (id == null || name == null || date == null) continue;
                int kind = c.getInt(3) == ContactsContract.CommonDataKinds.Event.TYPE_ANNIVERSARY
                        ? ContactDates.ANNIVERSARY : ContactDates.BIRTHDAY;
                if (!seen.add(id + "|" + kind)) continue; // linked accounts repeat the date
                out.add(new ContactDates.Entry(id, name, kind, date[1], date[2], date[0]));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Contact events unavailable: " + e.getMessage());
        }
        return out;
    }

    static List<ContactDates.Entry> calendarEvents(Context context, int days) {
        List<ContactDates.Entry> out = new ArrayList<>();
        if (!CalendarHelper.hasPermission(context)) return out;
        try {
            LocalDate today = LocalDate.now();
            ZoneId zone = ZoneId.systemDefault();
            long from = today.atStartOfDay(zone).toInstant().toEpochMilli();
            long to = today.plusDays(Math.max(1, days)).atStartOfDay(zone).toInstant().toEpochMilli();
            for (CalendarHelper.Event e : CalendarHelper.events(context, from, to)) {
                String[] who = Celebrations.fromCalendarTitle(e.title);
                if (who == null) continue;
                LocalDate d = Instant.ofEpochMilli(e.start).atZone(zone).toLocalDate();
                int kind = "a".equals(who[1]) ? ContactDates.ANNIVERSARY : ContactDates.BIRTHDAY;
                out.add(new ContactDates.Entry("", who[0], kind, d.getMonthValue(), d.getDayOfMonth(), 0));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "Calendar unavailable: " + e.getMessage());
        }
        return out;
    }

    /** Contacts with a phone number, by contact id. */
    public static Map<String, Contact> phonesById(Context context) {
        Map<String, Contact> map = new HashMap<>();
        try {
            for (Contact contact : ContactHelper.loadContactsWithPhones(context)) map.put(contact.getId(), contact);
        } catch (RuntimeException e) {
            Log.w(TAG, "Contacts unavailable: " + e.getMessage());
        }
        return map;
    }
}
