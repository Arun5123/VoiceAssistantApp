package com.example.voiceassistant.features.callguard;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One polite auto-decline window ("decline calls till 5 except Amma, text them I'm in a meeting"):
 * who it covers, the text, the exceptions, and every call it declined, so the end summary can say
 * "I declined 3 calls and texted them". Pure logic: decisions and the stored form are unit-tested.
 */
final class DeclineSession {
    enum Decision {
        /** Let it ring: no window, an exception, or not covered (an unknown number in a contacts-only window). */
        PASS,
        /** Let it ring: the same caller tried again within a few minutes, so it may be urgent. */
        PASS_REPEAT,
        /** Decline without a text (no text set, already texted in this window, or a number that can't get one). */
        DECLINE,
        DECLINE_AND_TEXT
    }

    /** A second call from the same person within this time rings through. */
    static final long REPEAT_MS = 3 * 60_000L;

    static final class Person {
        final String name;
        final String number;
        /** The contact's full name kept for matching only ("Amma" is said, "Lakshmi Kumar" is saved); not read back. */
        final boolean hidden;

        Person(String name, String number) {
            this(name, number, false);
        }

        Person(String name, String number, boolean hidden) {
            this.name = name == null ? "" : name.trim();
            this.number = number == null ? "" : number.trim();
            this.hidden = hidden;
        }
    }

    static final class Call {
        final String number;
        final String name;
        final long at;
        boolean texted;
        boolean rang;

        Call(String number, String name, long at) {
            this.number = number == null ? "" : number;
            this.name = name == null ? "" : name;
            this.at = at;
        }
    }

    long startedAt;
    long until;
    boolean untilSpoken;
    /** The text for callers; "" to decline without texting. */
    String text = "";
    /** True: everyone; false: only people in the contacts. */
    boolean everyone;
    final List<Person> exceptions = new ArrayList<>();
    final List<Call> calls = new ArrayList<>();

    boolean isOn() {
        return startedAt > 0;
    }

    boolean isActive(long now) {
        return isOn() && now < until;
    }

    boolean isExpired(long now) {
        return isOn() && now >= until;
    }

    /**
     * What to do with an incoming call.
     *
     * @param contactName the caller's contact name, or null/"" when the number isn't saved
     */
    Decision decide(String number, String contactName, long now) {
        if (!isActive(now)) return Decision.PASS;
        boolean known = contactName != null && !contactName.trim().isEmpty();
        if (isException(number, contactName)) return Decision.PASS;
        if (!known && !everyone) return Decision.PASS;
        boolean hidden = CallerInfo.kind(number) == CallerInfo.Kind.HIDDEN;
        Call last = hidden ? null : lastFrom(number);
        if (last != null && !last.rang && now - last.at < REPEAT_MS) return Decision.PASS_REPEAT;
        if (text.isEmpty() || hidden || !CallerInfo.textable(number) || textedAlready(number)) return Decision.DECLINE;
        return Decision.DECLINE_AND_TEXT;
    }

    boolean isException(String number, String contactName) {
        for (Person p : exceptions) {
            if (!p.number.isEmpty() && CallerInfo.same(p.number, number)) return true;
            if (contactName != null && !p.name.isEmpty() && p.name.equalsIgnoreCase(contactName.trim())) return true;
        }
        return false;
    }

    private Call lastFrom(String number) {
        for (int i = calls.size() - 1; i >= 0; i--) {
            if (CallerInfo.same(calls.get(i).number, number)) return calls.get(i);
        }
        return null;
    }

    boolean textedAlready(String number) {
        for (Call c : calls) if (c.texted && CallerInfo.same(c.number, number)) return true;
        return false;
    }

    /** Remembers a call the window dealt with. {@code rang}: it was let through as a repeat call. */
    Call record(String number, String name, long at, boolean rang) {
        Call c = new Call(number, name, at);
        c.rang = rang;
        calls.add(c);
        return c;
    }

    int declinedCount() {
        int n = 0;
        for (Call c : calls) if (!c.rang) n++;
        return n;
    }

    /**
     * "I declined 3 calls and texted them: Ravi, Priya and 98765 43210." / "No calls came in." —
     * plus anyone let through because they called twice.
     */
    String summary(boolean tamil) {
        Map<String, String> declined = new LinkedHashMap<>();
        Map<String, Boolean> texted = new LinkedHashMap<>();
        List<String> rang = new ArrayList<>();
        for (Call c : calls) {
            String who = c.name.isEmpty() ? (c.number.isEmpty() ? (tamil ? "மறைக்கப்பட்ட எண்" : "a private number") : CallerInfo.spoken(c.number)) : c.name;
            String key = c.name.isEmpty() ? CallerInfo.key(c.number) : c.name.toLowerCase(Locale.ROOT);
            if (c.rang) {
                if (!rang.contains(who)) rang.add(who);
                continue;
            }
            declined.put(key, who);
            if (c.texted) texted.put(key, true);
        }
        int count = declinedCount();
        if (count == 0 && rang.isEmpty()) return tamil ? "அந்த நேரத்தில் எந்த அழைப்பும் வரவில்லை." : "No calls came in.";
        StringBuilder sb = new StringBuilder();
        if (count > 0) {
            List<String> names = new ArrayList<>(declined.values());
            if (tamil) {
                sb.append(count).append(" அழைப்புகளை நிராகரித்தேன் (").append(join(names, true)).append(")");
                sb.append(texted.isEmpty() ? "." : ", " + (texted.size() == declined.size() ? "அனைவருக்கும்" : texted.size() + " பேருக்கு") + " மெசேஜ் அனுப்பினேன்.");
            } else {
                sb.append("I declined ").append(count == 1 ? "1 call" : count + " calls");
                if (texted.isEmpty()) {
                    sb.append(", from ").append(join(names, false)).append(".");
                } else if (texted.size() == declined.size()) {
                    sb.append(" and texted ").append(declined.size() == 1 ? "them" : "them all").append(": ").append(join(names, false)).append(".");
                } else {
                    sb.append(", from ").append(join(names, false)).append(", and texted ").append(texted.size()).append(" of them.");
                }
            }
        }
        if (!rang.isEmpty()) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(tamil ? join(rang, true) + " மீண்டும் அழைத்ததால் ஒலிக்க விட்டேன்."
                    : join(rang, false) + " called twice, so I let " + (rang.size() == 1 ? "that call" : "those calls") + " ring.");
        }
        return sb.toString();
    }

    static String join(List<String> parts, boolean tamil) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + (tamil ? " மற்றும் " : " and ") + parts.get(parts.size() - 1);
    }

    // ---------------------------------------------------------------- stored form

    private static final String F = "\u001F";
    private static final String R = "\u001E";
    private static final String U = "\u001D";

    String encode() {
        if (!isOn()) return "";
        StringBuilder ex = new StringBuilder();
        for (Person p : exceptions) {
            if (ex.length() > 0) ex.append(R);
            ex.append(safe(p.name)).append(U).append(safe(p.number)).append(U).append(p.hidden ? 1 : 0);
        }
        StringBuilder cs = new StringBuilder();
        for (Call c : calls) {
            if (cs.length() > 0) cs.append(R);
            cs.append(safe(c.number)).append(U).append(safe(c.name)).append(U).append(c.at).append(U)
                    .append(c.texted ? 1 : 0).append(U).append(c.rang ? 1 : 0);
        }
        return "v1" + F + startedAt + F + until + F + (untilSpoken ? 1 : 0) + F + safe(text) + F + (everyone ? 1 : 0)
                + F + ex + F + cs;
    }

    static DeclineSession decode(String s) {
        DeclineSession d = new DeclineSession();
        if (s == null || !s.startsWith("v1" + F)) return d;
        String[] f = s.split(F, -1);
        if (f.length < 8) return d;
        try {
            d.startedAt = Long.parseLong(f[1]);
            d.until = Long.parseLong(f[2]);
            d.untilSpoken = "1".equals(f[3]);
            d.text = f[4];
            d.everyone = "1".equals(f[5]);
            if (!f[6].isEmpty()) {
                for (String p : f[6].split(R, -1)) {
                    String[] x = p.split(U, -1);
                    if (x.length >= 2) d.exceptions.add(new Person(x[0], x[1], x.length >= 3 && "1".equals(x[2])));
                }
            }
            if (!f[7].isEmpty()) {
                for (String p : f[7].split(R, -1)) {
                    String[] x = p.split(U, -1);
                    if (x.length < 5) continue;
                    Call c = new Call(x[0], x[1], Long.parseLong(x[2]));
                    c.texted = "1".equals(x[3]);
                    c.rang = "1".equals(x[4]);
                    d.calls.add(c);
                }
            }
        } catch (NumberFormatException e) {
            return new DeclineSession();
        }
        return d;
    }

    private static String safe(String s) {
        return s == null ? "" : s.replace(F, " ").replace(R, " ").replace(U, " ");
    }
}
