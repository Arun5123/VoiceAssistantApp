package com.example.voiceassistant.features.missed;

import com.example.voiceassistant.features.focusfilter.AwayWindow;
import com.example.voiceassistant.features.focusfilter.Entry;
import com.example.voiceassistant.features.focusfilter.FocusReport;
import com.example.voiceassistant.features.focusfilter.Importance;
import com.example.voiceassistant.utils.Conversation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * "What happened while I was driving / in the meeting / asleep": one spoken answer for the stretch
 * the user was away, most important first. Urgent things (someone calling again and again, a contact
 * writing "urgent"), then missed calls (contacts first), people who messaged (grouped, with their
 * latest line), emails from real people, bank debits and OTPs, calendar alerts, and finally how many
 * promotions and group chats were left out. Pure ranking and text, so it is unit-tested.
 */
final class CatchUp {
    private CatchUp() {}

    static final long REPEAT_MS = 10 * 60_000L;
    private static final int MAX_PEOPLE = 3;
    private static final int LINE_WORDS = 8;

    /** The spoken answer; {@code callers} are the missed callers since {@link Report#since}. */
    static String text(Conversation c, Report r, List<CallDigest.Caller> callers) {
        List<Entry> events = dedupe(r.events);
        List<String> parts = new ArrayList<>();

        Set<String> urgentCallers = repeatCallers(r.calls, r.since);
        String urgent = urgent(c, callers, urgentCallers, events);
        if (!urgent.isEmpty()) parts.add(urgent);
        if (!callers.isEmpty()) parts.add(calls(c, callers, urgentCallers));
        else if (!r.canSeeCalls) {
            String logged = loggedCalls(c, events);
            if (!logged.isEmpty()) parts.add(logged);
        }
        String people = people(c, events);
        if (!people.isEmpty()) parts.add(people);
        String emails = emails(c, events);
        if (!emails.isEmpty()) parts.add(emails);
        String money = moneyAndCodes(c, events);
        if (!money.isEmpty()) parts.add(money);
        String calendar = calendar(c, events);
        if (!calendar.isEmpty()) parts.add(calendar);
        String held = held(c, events);

        String lead = lead(c, r);
        if (parts.isEmpty()) {
            String none = c.t(lead + ", முக்கியமானது எதுவும் வரவில்லை.", lead + ", nothing important came in.");
            return held.isEmpty() ? capital(none) : capital(none) + " " + held;
        }
        return capital(lead + ": ") + String.join(" ", parts) + (held.isEmpty() ? "" : " " + held);
    }

    /** "While you were driving, since 4:10 PM", "Since 2 PM". */
    static String lead(Conversation c, Report r) {
        String at = Summary.time(r, r.since);
        switch (r.sinceKind) {
            case AwayWindow.DRIVING:
                return c.t("நீங்கள் டிரைவ் செய்தபோது (" + at + " முதல்)", "while you were driving, since " + at);
            case AwayWindow.MEETING:
                return c.t("உங்கள் மீட்டிங் நேரத்தில் (" + at + " முதல்)", "while you were in the meeting, since " + at);
            case AwayWindow.FOCUS:
                return c.t("ஃபோகஸ் நேரத்தில் (" + at + " முதல்)", "while you were focusing, since " + at);
            case AwayWindow.DND:
                return c.t("தொந்தரவு செய்யாதே இருந்தபோது (" + at + " முதல்)", "while Do Not Disturb was on, since " + at);
            case AwayWindow.SCREEN_OFF:
                return c.t(at + " முதல் நீங்கள் போனை வைத்திருந்தபோது", "since you put the phone down at " + at);
            default:
                return c.t(at + " முதல்", "since " + at);
        }
    }

    // ------------------------------------------------------------------ urgent

    /** Phone keys of callers who missed twice within ten minutes since the start. */
    static Set<String> repeatCallers(List<Report.Call> calls, long since) {
        Map<String, List<Long>> times = new HashMap<>();
        for (Report.Call x : calls) {
            if (x.type != Report.Call.MISSED || x.at < since) continue;
            String k = key(x.number, x.name);
            if (!k.isEmpty()) times.computeIfAbsent(k, z -> new ArrayList<>()).add(x.at);
        }
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, List<Long>> e : times.entrySet()) {
            List<Long> t = e.getValue();
            t.sort(Long::compare);
            for (int i = 1; i < t.size(); i++) if (t.get(i) - t.get(i - 1) <= REPEAT_MS) out.add(e.getKey());
        }
        return out;
    }

    private static String urgent(Conversation c, List<CallDigest.Caller> callers, Set<String> repeat, List<Entry> events) {
        List<String> each = new ArrayList<>();
        for (CallDigest.Caller x : callers) {
            if (!repeat.contains(key(x.number, x.name))) continue;
            String who = who(c, x.name);
            each.add(c.t(who + " " + x.count + " முறை அழைத்தார்", who + " called " + times(x.count)));
        }
        for (Entry e : events) {
            if (e.level != Importance.Level.URGENT || e.isCall()) continue;
            each.add(c.t(e.person() + " அவசரம் என்று எழுதினார்: \"" + e.shortText(LINE_WORDS) + "\"",
                    e.person() + " wrote \"" + e.shortText(LINE_WORDS) + "\""));
        }
        if (each.isEmpty()) return "";
        return c.t("முதலில் அவசரம்: ", "Urgent first: ") + FocusReport.join(c.tamil(), each) + ".";
    }

    // ------------------------------------------------------------------ calls

    /** Contacts first, then unknown numbers; callers already said as urgent get no count again. */
    private static String calls(Conversation c, List<CallDigest.Caller> callers, Set<String> repeat) {
        List<String> named = new ArrayList<>();
        int unknown = 0, total = 0;
        for (CallDigest.Caller x : callers) {
            total += x.count;
            if (x.name.isEmpty()) {
                unknown += x.count;
                continue;
            }
            boolean said = repeat.contains(key(x.number, x.name));
            named.add(said || x.count == 1 ? x.name : c.t(x.name + " (" + x.count + ")", x.name + " " + times(x.count)));
        }
        List<String> listed = new ArrayList<>(named.subList(0, Math.min(MAX_PEOPLE, named.size())));
        if (named.size() > MAX_PEOPLE) listed.add(c.t((named.size() - MAX_PEOPLE) + " பேர்", (named.size() - MAX_PEOPLE) + " others"));
        if (unknown > 0) {
            listed.add(c.t(unknown + " தெரியாத எண்" + (unknown == 1 ? "" : "கள்"),
                    unknown == 1 ? "an unknown number" : unknown + " calls from unknown numbers"));
        }
        String list = FocusReport.join(c.tamil(), listed);
        if (total == 1) return c.t(list + " இடமிருந்து ஒரு மிஸ்டு கால்.", "A missed call from " + list + ".");
        return c.t(list + " இடமிருந்து மிஸ்டு கால்கள்.", "Missed calls from " + list + ".");
    }

    /** Without call-log access: the missed calls Jarvis heard about itself. */
    private static String loggedCalls(Conversation c, List<Entry> events) {
        List<String> who = new ArrayList<>();
        for (Entry e : events) {
            if (!e.isCall() || e.kind == Importance.Kind.REPEAT_CALL && who.contains(e.sender)) continue;
            String name = e.sender.isEmpty() ? c.t("தெரியாத எண்", "an unknown number") : e.sender;
            if (!who.contains(name)) who.add(name);
        }
        if (who.isEmpty()) return "";
        return c.t(FocusReport.join(true, limit(c, who)) + " இடமிருந்து மிஸ்டு கால்.",
                "Missed calls from " + FocusReport.join(false, limit(c, who)) + ".");
    }

    // ------------------------------------------------------------------ people

    /** "Amma: \"call me when you're free\". Ravi sent 3 messages, the last: \"reached?\"." */
    private static String people(Conversation c, List<Entry> events) {
        Map<String, List<Entry>> by = group(events, Importance.Kind.PERSON);
        if (by.isEmpty()) return "";
        List<String> each = new ArrayList<>();
        int i = 0;
        for (List<Entry> list : by.values()) {
            if (i++ >= MAX_PEOPLE) break;
            Entry last = list.get(list.size() - 1);
            String line = last.shortText(LINE_WORDS);
            String who = last.person();
            if (list.size() == 1) {
                each.add(line.isEmpty() ? who : who + ": \"" + line + "\"");
            } else {
                each.add(c.t(who + " " + list.size() + " மெசேஜ்கள், கடைசியாக: \"" + line + "\"",
                        who + " sent " + list.size() + " messages, the last: \"" + line + "\""));
            }
        }
        int more = by.size() - MAX_PEOPLE;
        String lead = by.size() == 1 ? c.t("மெசேஜ்: ", "Message from ") : c.t("மெசேஜ்கள்: ", "Messages from ");
        return lead + String.join("; ", each)
                + (more > 0 ? c.t("; இன்னும் " + more + " பேர்", "; and " + more + " other " + (more == 1 ? "person" : "people")) : "") + ".";
    }

    private static String emails(Conversation c, List<Entry> events) {
        Map<String, List<Entry>> by = group(events, Importance.Kind.EMAIL);
        if (by.isEmpty()) return "";
        if (by.size() == 1) {
            List<Entry> list = by.values().iterator().next();
            Entry last = list.get(list.size() - 1);
            String line = last.shortText(LINE_WORDS);
            String n = list.size() == 1 ? c.t("ஒரு ஈமெயில்", "An email") : c.t(list.size() + " ஈமெயில்கள்", list.size() + " emails");
            return c.t(last.sender + " இடமிருந்து " + n + (line.isEmpty() ? "" : ": \"" + line + "\"") + ".",
                    n + " from " + last.sender + (line.isEmpty() ? "" : ": \"" + line + "\"") + ".");
        }
        List<String> who = new ArrayList<>();
        for (List<Entry> list : by.values()) who.add(list.get(0).sender);
        return c.t(FocusReport.join(true, limit(c, who)) + " இடமிருந்து ஈமெயில்கள்.",
                "Emails from " + FocusReport.join(false, limit(c, who)) + ".");
    }

    // ------------------------------------------------------------------ money, codes, calendar

    private static String moneyAndCodes(Conversation c, List<Entry> events) {
        List<String> each = new ArrayList<>();
        List<String> otpFrom = new ArrayList<>();
        for (Entry e : events) {
            if (e.kind == Importance.Kind.BANK) each.add(FocusReport.money(c.tamil(), e));
            if (e.kind == Importance.Kind.OTP) {
                String from = e.sender.replaceAll("^[A-Za-z]{2}-", "").replaceAll("-[A-Za-z]$", "");
                if (!otpFrom.contains(from)) otpFrom.add(from);
            }
        }
        if (!otpFrom.isEmpty()) {
            each.add(c.t(FocusReport.join(true, otpFrom) + " இடமிருந்து OTP", (otpFrom.size() == 1 ? "an OTP from " : "OTPs from ")
                    + FocusReport.join(false, otpFrom)));
        }
        if (each.isEmpty()) return "";
        return c.t("பணம் மற்றும் குறியீடுகள்: ", "Money and codes: ") + FocusReport.join(c.tamil(), limit(c, each)) + ".";
    }

    private static String calendar(Conversation c, List<Entry> events) {
        List<String> each = new ArrayList<>();
        for (Entry e : events) {
            if (e.kind != Importance.Kind.CALENDAR) continue;
            String what = (e.sender.isEmpty() ? "" : e.sender) + (e.text.isEmpty() ? "" : (e.sender.isEmpty() ? "" : ", ") + e.shortText(LINE_WORDS));
            if (!what.isEmpty() && !each.contains(what)) each.add(what);
        }
        if (each.isEmpty()) return "";
        return c.t("காலண்டர்: ", "Calendar: ") + FocusReport.join(c.tamil(), limit(c, each)) + ".";
    }

    private static String held(Conversation c, List<Entry> events) {
        int n = 0;
        boolean promo = false, groups = false, other = false;
        for (Entry e : events) {
            if (e.important() || e.isCall()) continue;
            n++;
            if (e.kind == Importance.Kind.PROMO) promo = true;
            else if (e.kind == Importance.Kind.GROUP) groups = true;
            else other = true;
        }
        return n == 0 ? "" : FocusReport.heldLine(c.tamil(), n, promo, groups, other);
    }

    // ------------------------------------------------------------------ helpers

    /** Messages of one kind by person, the person who wrote last first. */
    private static Map<String, List<Entry>> group(List<Entry> events, Importance.Kind kind) {
        Map<String, List<Entry>> by = new LinkedHashMap<>();
        for (int i = events.size() - 1; i >= 0; i--) {
            Entry e = events.get(i);
            if (e.kind != kind || e.level == Importance.Level.URGENT) continue;
            by.computeIfAbsent(e.person().toLowerCase(Locale.ROOT), k -> new ArrayList<>()).add(0, e);
        }
        return by;
    }

    /** Oldest first, without the same message twice (notifications are re-posted when they update). */
    static List<Entry> dedupe(List<Entry> events) {
        List<Entry> sorted = new ArrayList<>(events);
        sorted.sort((a, b) -> Long.compare(a.at, b.at));
        List<Entry> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Entry e : sorted) {
            String k = e.isCall() ? e.app + "|" + e.sender + "|" + e.at
                    : e.app + "|" + e.sender.toLowerCase(Locale.ROOT) + "|" + e.text;
            if (seen.add(k)) out.add(e);
        }
        return out;
    }

    private static List<String> limit(Conversation c, List<String> items) {
        if (items.size() <= MAX_PEOPLE) return items;
        List<String> out = new ArrayList<>(items.subList(0, MAX_PEOPLE));
        int more = items.size() - MAX_PEOPLE;
        out.add(c.t("இன்னும் " + more, more + " more"));
        return out;
    }

    private static String who(Conversation c, String name) {
        return name == null || name.isEmpty() ? c.t("ஒரு தெரியாத எண்", "an unknown number") : name;
    }

    private static String times(int n) {
        return n == 2 ? "twice" : n + " times";
    }

    private static String key(String number, String name) {
        String d = CallDigest.PhoneKey.of(number);
        if (d.length() >= 5) return d;
        return name == null || name.isEmpty() ? "" : "name:" + name.toLowerCase(Locale.ROOT);
    }

    private static String capital(String s) {
        if (s.isEmpty() || !Character.isLowerCase(s.charAt(0))) return s;
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
