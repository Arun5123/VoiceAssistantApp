package com.example.voiceassistant.features.safety;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Wrong-code lockout for find-my-phone SMS (review S10). Pure Java: the caller passes the time (clock seam) and saves
 * {@link #serialize()} locally.
 *
 * <p>Rules: {@link #MAX_WRONG} wrong codes from one number within {@link #WINDOW_MS} block that number's find-my-phone
 * commands (even with the right code) for {@link #LOCK_MS}. The owner is told once, when the block starts. The sender is
 * never told anything. Other numbers are not affected. A right code clears that number's wrong count. Every wrong code
 * counts the same, so the counter says nothing about how close a guess was.
 */
public final class FindPhoneGuard {
    public static final int MAX_WRONG = 3;
    public static final long WINDOW_MS = 60L * 60 * 1000;
    public static final long LOCK_MS = 60L * 60 * 1000;
    /** Numbers remembered at most; the oldest unblocked ones are dropped first. */
    static final int MAX_NUMBERS = 50;

    public enum Decision {
        /** Right code, number not blocked: answer the command. */
        ALLOW,
        /** Wrong code, or a blocked number: stay silent. */
        IGNORE,
        /** This wrong code started a block: stay silent to the sender, tell the owner once. */
        BLOCKED_NOW
    }

    private static final class Entry {
        final List<Long> wrong = new ArrayList<>();
        long lockedUntil;
    }

    private final Map<String, Entry> byNumber = new LinkedHashMap<>();

    /** Decides one find-my-phone shaped SMS and updates the counters. */
    public Decision decide(String from, boolean codeRight, long now) {
        prune(now);
        String key = key(from);
        Entry e = byNumber.get(key);
        if (e != null && now < e.lockedUntil) return Decision.IGNORE; // blocked: right or wrong, nothing happens
        if (codeRight) {
            byNumber.remove(key);
            return Decision.ALLOW;
        }
        if (e == null) {
            e = new Entry();
            byNumber.put(key, e);
        }
        e.lockedUntil = 0;
        e.wrong.add(now);
        dropOld(e, now);
        if (e.wrong.size() >= MAX_WRONG) {
            e.wrong.clear();
            e.lockedUntil = now + LOCK_MS;
            trim();
            return Decision.BLOCKED_NOW;
        }
        trim();
        return Decision.IGNORE;
    }

    public boolean isBlocked(String from, long now) {
        Entry e = byNumber.get(key(from));
        return e != null && now < e.lockedUntil && e.lockedUntil - now <= LOCK_MS;
    }

    /** Same number in any format: the last 10 digits; a named sender (no digits) by its lower-case name. */
    static String key(String from) {
        if (from == null) return "?";
        String digits = from.replaceAll("[^0-9]", "");
        if (!digits.isEmpty()) return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
        String name = from.trim().toLowerCase(Locale.ROOT);
        return name.isEmpty() ? "?" : name;
    }

    private static void dropOld(Entry e, long now) {
        e.wrong.removeIf(t -> t <= now - WINDOW_MS || t > now); // a clock set back must not keep old strikes forever
    }

    private void prune(long now) {
        Iterator<Map.Entry<String, Entry>> it = byNumber.entrySet().iterator();
        while (it.hasNext()) {
            Entry e = it.next().getValue();
            if (e.lockedUntil - now > LOCK_MS) e.lockedUntil = now + LOCK_MS; // clock set back: never longer than an hour
            if (now >= e.lockedUntil) e.lockedUntil = 0;
            dropOld(e, now);
            if (e.lockedUntil == 0 && e.wrong.isEmpty()) it.remove();
        }
    }

    private void trim() {
        Iterator<Map.Entry<String, Entry>> it = byNumber.entrySet().iterator();
        while (byNumber.size() > MAX_NUMBERS && it.hasNext()) {
            if (it.next().getValue().lockedUntil == 0) it.remove();
        }
        it = byNumber.entrySet().iterator();
        while (byNumber.size() > MAX_NUMBERS && it.hasNext()) {
            it.next();
            it.remove();
        }
    }

    /** One line per number: "key|lockedUntil|t1,t2". Keys hold no '|' or newline (digits or a cleaned name). */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Entry> m : byNumber.entrySet()) {
            sb.append(m.getKey().replaceAll("[|\\n\\r]", "")).append('|').append(m.getValue().lockedUntil).append('|');
            List<Long> w = m.getValue().wrong;
            for (int i = 0; i < w.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(w.get(i));
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    /** Never throws: a damaged line is skipped (worst case the counters start fresh). */
    public static FindPhoneGuard parse(String text) {
        FindPhoneGuard g = new FindPhoneGuard();
        if (text == null) return g;
        for (String line : text.split("\n")) {
            try {
                String[] f = line.split("\\|", -1);
                if (f.length != 3 || f[0].isEmpty()) continue;
                Entry e = new Entry();
                e.lockedUntil = Long.parseLong(f[1]);
                if (!f[2].isEmpty()) for (String t : f[2].split(",")) e.wrong.add(Long.parseLong(t));
                g.byNumber.put(f[0], e);
            } catch (NumberFormatException ignored) {
                // damaged line
            }
        }
        return g;
    }

    /** Owner's "clear": forgets every count and block. */
    public void clear() {
        byNumber.clear();
    }
}
