package com.example.voiceassistant.features.digest;

import com.example.voiceassistant.features.briefing.BriefingText;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Turns a {@link DigestData} into about thirty seconds of speech: unread messages grouped by
 * person, missed calls, today's meetings, bills due, the weather and the day's Thirukkural.
 * Sections that would run over the budget are dropped (the greeting always stays). Pure Java.
 */
public final class DigestText {
    private DigestText() {}

    /** About 30 seconds: English TTS speaks ~2.5 words a second; Tamil words are longer. */
    public static final int MAX_WORDS_EN = 85;
    public static final int MAX_WORDS_TA = 58;
    private static final int MAX_PEOPLE = 4;
    private static final Pattern COUNT_SUFFIX = Pattern.compile("(?i)\\s*[(:]?\\s*\\d+\\s+(?:new\\s+)?messages?\\s*\\)?\\s*$");

    /** A person or group with their unread count, newest-first order kept. */
    public static final class Sender {
        public final String name;
        public final boolean group;
        public int count;

        Sender(String name, boolean group, int count) {
            this.name = name;
            this.group = group;
            this.count = count;
        }
    }

    public static String compose(DigestData d, boolean tamil) {
        List<String> sections = new ArrayList<>();
        sections.add(greeting(d.hour, d.ownerName, tamil));
        sections.add(messages(d, tamil));
        sections.add(calls(d, tamil));
        sections.add(meetings(d, tamil));
        sections.add(bills(d.bills, tamil));
        sections.add(d.weather);
        sections.add(kural(d, tamil));
        return BriefingText.fit(sections, tamil ? MAX_WORDS_TA : MAX_WORDS_EN);
    }

    static String greeting(int hour, String name, boolean tamil) {
        String n = name == null || name.trim().isEmpty() ? "" : name.trim();
        if (tamil) {
            String g = hour >= 4 && hour < 12 ? "காலை வணக்கம்" : hour >= 12 && hour < 17 ? "மதிய வணக்கம்" : "மாலை வணக்கம்";
            return g + (n.isEmpty() ? "" : " " + n) + "! இன்றைய சுருக்கம் இதோ.";
        }
        String g = hour >= 4 && hour < 12 ? "Good morning" : hour >= 12 && hour < 17 ? "Good afternoon" : "Good evening";
        return g + (n.isEmpty() ? "" : ", " + n) + "! Here's your digest.";
    }

    // ------------------------------------------------------------------ messages

    /** Notes grouped by person (or group chat), in the order first seen; counts added up. */
    public static List<Sender> group(List<DigestData.Note> notes) {
        Map<String, Sender> byKey = new LinkedHashMap<>();
        for (DigestData.Note n : notes) {
            boolean isGroup = !n.group.isEmpty();
            String name = cleanName(isGroup ? n.group : n.sender);
            if (name.isEmpty()) continue;
            String key = (isGroup ? "g:" : "p:") + name.toLowerCase(Locale.ROOT);
            Sender s = byKey.get(key);
            if (s == null) byKey.put(key, new Sender(name, isGroup, n.count));
            else s.count += n.count;
        }
        return new ArrayList<>(byKey.values());
    }

    static String cleanName(String raw) {
        if (raw == null) return "";
        return COUNT_SUFFIX.matcher(raw.trim()).replaceAll("").trim();
    }

    static String messages(DigestData d, boolean tamil) {
        if (!d.canSeeNotes) return null;
        List<Sender> people = group(d.notes);
        if (people.isEmpty()) return tamil ? "படிக்காத செய்திகள் இல்லை." : "No unread messages.";
        int total = 0;
        for (Sender s : people) total += s.count;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_PEOPLE, people.size()); i++) {
            Sender s = people.get(i);
            if (tamil) {
                parts.add(s.group ? s.name + " குழுவில் " + s.count : s.name + " " + s.count);
            } else if (s.group) {
                parts.add(count(s.count) + " in the " + s.name + " group");
            } else {
                parts.add(count(s.count) + " from " + s.name);
            }
        }
        int others = people.size() - parts.size();
        if (tamil) {
            return total + " படிக்காத செய்திகள்: " + BriefingText.join(parts, true)
                    + (others > 0 ? ", மேலும் " + others + " பேர்." : ".");
        }
        if (others > 0) parts.add(others == 1 ? "one more person" : others + " others");
        return "You have " + total + " unread " + (total == 1 ? "message" : "messages") + ": "
                + BriefingText.join(parts, false) + ".";
    }

    // ------------------------------------------------------------------ calls

    static String calls(DigestData d, boolean tamil) {
        if (!d.canSeeCalls) return null;
        if (d.missedCalls.isEmpty()) return tamil ? "தவறிய அழைப்புகள் இல்லை." : "No missed calls.";
        Map<String, int[]> byWho = new LinkedHashMap<>();
        Map<String, String> label = new LinkedHashMap<>();
        for (DigestData.Call c : d.missedCalls) {
            String who = !c.name.isEmpty() ? c.name : "";
            String key = !who.isEmpty() ? "n:" + who.toLowerCase(Locale.ROOT) : "u:" + digits(c.number);
            int[] n = byWho.get(key);
            if (n == null) {
                byWho.put(key, new int[]{1});
                label.put(key, who);
            } else {
                n[0]++;
            }
        }
        List<String> parts = new ArrayList<>();
        int unknown = 0;
        for (Map.Entry<String, int[]> e : byWho.entrySet()) {
            String who = label.get(e.getKey());
            if (who.isEmpty()) {
                unknown += e.getValue()[0];
                continue;
            }
            int n = e.getValue()[0];
            if (parts.size() < MAX_PEOPLE) {
                parts.add(tamil ? who + (n > 1 ? " (" + n + " முறை)" : "") : who + (n == 2 ? " twice" : n > 2 ? " " + n + " times" : ""));
            }
        }
        if (unknown > 0) {
            parts.add(tamil ? "தெரியாத எண்ணிலிருந்து " + unknown
                    : unknown == 1 ? "an unknown number" : unknown + " from unknown numbers");
        }
        int total = d.missedCalls.size();
        if (tamil) return total + " தவறிய அழைப்புகள்: " + BriefingText.join(parts, true) + ".";
        return (total == 1 ? "A missed call from " : "Missed calls from ") + BriefingText.join(parts, false) + ".";
    }

    private static String digits(String number) {
        String d = number == null ? "" : number.replaceAll("\\D", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    // ------------------------------------------------------------------ meetings

    static String meetings(DigestData d, boolean tamil) {
        if (!d.canSeeCalendar) return null;
        if (d.meetings.isEmpty()) return tamil ? "இன்று கூட்டங்கள் எதுவும் இல்லை." : "No meetings today.";
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(3, d.meetings.size()); i++) {
            DigestData.Meeting m = d.meetings.get(i);
            if (tamil) parts.add(m.hour < 0 ? "நாள் முழுவதும் " + m.title : BriefingText.at(m.hour, m.minute, true) + " " + m.title);
            else parts.add(m.hour < 0 ? m.title + ", all day" : m.title + " " + BriefingText.at(m.hour, m.minute, false));
        }
        int more = d.meetings.size() - parts.size();
        if (tamil) {
            return "இன்றைய கூட்டங்கள்: " + BriefingText.join(parts, true) + "." + (more > 0 ? " மேலும் " + more + " உள்ளன." : "");
        }
        if (more > 0) parts.add(more + " more");
        return (d.meetings.size() == 1 ? "One meeting today: " : "Meetings today: ") + BriefingText.join(parts, false) + ".";
    }

    // ------------------------------------------------------------------ bills

    static String bills(List<DigestData.Bill> bills, boolean tamil) {
        if (bills.isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(3, bills.size()); i++) {
            DigestData.Bill b = bills.get(i);
            String when = when(b.daysLeft, tamil);
            String amount = b.amount > 0 ? rupees(b.amount, tamil) : "";
            if (tamil) parts.add(b.name + (amount.isEmpty() ? "" : " " + amount) + (when.isEmpty() ? "" : " " + when));
            else parts.add(b.name + (amount.isEmpty() ? "" : " of " + amount) + (when.isEmpty() ? "" : " " + when));
        }
        if (tamil) return "கட்ட வேண்டிய பில்கள்: " + BriefingText.join(parts, true) + ".";
        return (bills.size() == 1 ? "Bill due: " : "Bills due: ") + BriefingText.join(parts, false) + ".";
    }

    static String when(int daysLeft, boolean tamil) {
        if (daysLeft < 0) return "";
        if (daysLeft == 0) return tamil ? "இன்று" : "today";
        if (daysLeft == 1) return tamil ? "நாளை" : "tomorrow";
        return tamil ? daysLeft + " நாட்களில்" : "in " + daysLeft + " days";
    }

    static String rupees(double amount, boolean tamil) {
        long r = Math.round(amount);
        String n = String.format(Locale.ROOT, "%,d", r);
        return tamil ? n + " ரூபாய்" : n + " rupees";
    }

    // ------------------------------------------------------------------ Thirukkural

    static String kural(DigestData d, boolean tamil) {
        if (d.kuralNumber <= 0) return null;
        if (tamil) {
            String lines = d.kuralLines.replaceAll("[.\\s]+$", "");
            return lines.isEmpty() ? null : "இன்றைய திருக்குறள்: " + lines + ".";
        }
        String meaning = firstSentence(d.kuralMeaning, 24);
        return meaning.isEmpty() ? null : "Today's Thirukkural, number " + d.kuralNumber + ", says: " + meaning;
    }

    /** The first sentence, cut to {@code maxWords} words, ending in a full stop. */
    static String firstSentence(String text, int maxWords) {
        if (text == null) return "";
        String t = text.trim();
        if (t.isEmpty()) return "";
        int dot = t.indexOf(". ");
        if (dot > 0) t = t.substring(0, dot + 1);
        String[] words = t.split("\\s+");
        if (words.length > maxWords) {
            t = String.join(" ", java.util.Arrays.copyOf(words, maxWords)).replaceAll("[,;:]$", "");
        }
        t = t.replaceAll("[.\\s]+$", "");
        return t + ".";
    }

    private static String count(int n) {
        return n == 1 ? "one" : String.valueOf(n);
    }

    /** A short notification body when Jarvis couldn't speak (busy all morning). */
    public static String notification(DigestData d, boolean tamil) {
        List<String> parts = new ArrayList<>();
        parts.add(messages(d, tamil));
        parts.add(calls(d, tamil));
        parts.add(meetings(d, tamil));
        parts.add(bills(d.bills, tamil));
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(p);
        }
        return sb.toString();
    }
}
