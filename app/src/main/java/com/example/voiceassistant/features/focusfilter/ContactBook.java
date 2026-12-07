package com.example.voiceassistant.features.focusfilter;

import android.content.Context;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.ContactHelper;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Saved contacts, cached in memory so a notification can be sorted on the main thread: names as
 * chat apps show them ("Amma", "Ravi Kumar") and numbers by their last ten digits. Loaded on a
 * background thread, refreshed every half hour.
 */
public final class ContactBook implements Importance.Book {
    static final long STALE_MS = 30 * 60_000L;
    private static final ContactBook APP = new ContactBook();

    private volatile Set<String> names = Collections.emptySet();
    private volatile Set<String> numbers = Collections.emptySet();
    private volatile long loadedAt;

    ContactBook() {}

    /** For tests: a book with these names and numbers. */
    static ContactBook of(Collection<String> names, Collection<String> numbers) {
        ContactBook b = new ContactBook();
        b.set(names, numbers, 1);
        return b;
    }

    /** The app-wide book (may be empty until {@link #refreshIfStale} ran). */
    public static ContactBook get() {
        return APP;
    }

    /** Reloads the contacts when older than half an hour. Background thread only. */
    public void refreshIfStale(Context context) {
        long now = System.currentTimeMillis();
        if (now - loadedAt < STALE_MS || !ContactHelper.hasPermission(context)) return;
        List<Contact> all = ContactHelper.loadContactsWithPhones(context);
        Set<String> n = new HashSet<>(), d = new HashSet<>();
        for (Contact c : all) {
            String name = name(c.getName());
            if (!name.isEmpty()) n.add(name);
            String digits = digits(c.getPhoneNumber());
            if (digits.length() >= 6) d.add(digits);
        }
        set(n, d, now);
    }

    private void set(Collection<String> n, Collection<String> d, long at) {
        Set<String> nn = new HashSet<>(), dd = new HashSet<>();
        for (String s : n) if (!name(s).isEmpty()) nn.add(name(s));
        for (String s : d) if (digits(s).length() >= 6) dd.add(digits(s));
        names = nn;
        numbers = dd;
        loadedAt = at;
    }

    @Override
    public boolean isContact(String sender) {
        if (sender == null) return false;
        String all = sender.replaceAll("[^0-9]", "");
        if (all.length() >= 6 && all.length() >= sender.replaceAll("[\\s+()-]", "").length() - 1) return numbers.contains(digits(sender));
        String n = name(sender);
        return !n.isEmpty() && names.contains(n);
    }

    /** "Amma ❤️" -> "amma", "Ravi (Office)" stays "ravi office". */
    static String name(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[\\uFE00-\\uFE0F\\u200B-\\u200D]", "").replaceAll("[^\\p{L}\\p{M}\\p{N} ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** The last ten digits of a phone number. */
    static String digits(String s) {
        if (s == null) return "";
        String d = s.replaceAll("[^0-9]", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }
}
