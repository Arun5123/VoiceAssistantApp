package com.example.voiceassistant.features.companion;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.Source;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** What Jarvis says about the saved messages: grouped counts, one message at a time, the promotional list. Pure text. */
public final class CompanionReport {
    private CompanionReport() {}

    /** "new" = not yet read out; "today" = everything that came since midnight. */
    public enum Scope { NEW, TODAY }

    private static final int SENDERS_SHOWN = 3;
    private static final int PROMO_GROUPS_SHOWN = 8;

    private static String n(int count, String one, String many) {
        return count + " " + (count == 1 ? one : many);
    }

    /**
     * Counts by source (Gmail by account) with who sent them; promotions counted, not read.
     *
     * @param names false on a locked phone: counts only
     */
    public static String summary(List<MsgRecord> messages, int promoCount, Scope scope, boolean tamil, boolean names) {
        if (messages.isEmpty() && promoCount == 0) {
            return scope == Scope.TODAY ? (tamil ? "இன்று எதுவும் வரவில்லை." : "Nothing came in today.")
                    : tamil ? "புதிதாக எதுவும் இல்லை." : "Nothing new.";
        }
        StringBuilder sb = new StringBuilder();
        if (!messages.isEmpty()) {
            int total = messages.size();
            if (tamil) sb.append(scope == Scope.TODAY ? "இன்று " + total + " செய்திகள் வந்தன. " : "புதிய செய்திகள் " + total + ". ");
            else sb.append(scope == Scope.TODAY ? n(total, "message", "messages") + " came in today. "
                    : "You have " + n(total, "new message", "new messages") + ". ");
            for (Map.Entry<String, List<MsgRecord>> e : groups(messages).entrySet()) {
                List<MsgRecord> g = e.getValue();
                String label = tamil ? tamilLabel(g.get(0)) : e.getKey();
                sb.append(label).append(", ").append(g.size());
                if (names) sb.append(": ").append(senders(g, tamil));
                sb.append(". ");
            }
        }
        if (promoCount > 0) {
            sb.append(tamil ? "மேலும் " + promoCount + " விளம்பர செய்திகள் உள்ளன, அவற்றைப் படிக்கவில்லை."
                    : "Also " + n(promoCount, "promotional message", "promotional messages") + ", which I'm not reading.");
        }
        return sb.toString().trim();
    }

    /** Group label ("WhatsApp", "Gmail, arun at gmail.com", "SMS") to its messages, in source order. */
    static Map<String, List<MsgRecord>> groups(List<MsgRecord> messages) {
        Map<String, List<MsgRecord>> out = new LinkedHashMap<>();
        for (Source s : Source.values()) {
            Map<String, List<MsgRecord>> byAccount = new TreeMap<>();
            for (MsgRecord r : messages) {
                if (r.source != s) continue;
                byAccount.computeIfAbsent(r.account, k -> new ArrayList<>()).add(r);
            }
            for (Map.Entry<String, List<MsgRecord>> e : byAccount.entrySet()) {
                String label = s.english + (e.getKey().isEmpty() ? "" : ", " + spokenAccount(e.getKey()));
                out.put(label, e.getValue());
            }
        }
        return out;
    }

    private static String tamilLabel(MsgRecord first) {
        return first.source.tamil + (first.account.isEmpty() ? "" : ", " + spokenAccount(first.account));
    }

    static String spokenAccount(String account) {
        return account.replace("@", " at ");
    }

    /** "Ravi 2, Amma, Kumar and 2 more". */
    static String senders(List<MsgRecord> group, boolean tamil) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (MsgRecord r : group) counts.merge(displayName(r), 1, Integer::sum);
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> b.getValue() - a.getValue());
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<String, Integer> e : sorted) {
            if (shown == SENDERS_SHOWN) break;
            if (shown > 0) sb.append(", ");
            sb.append(e.getKey());
            if (e.getValue() > 1) sb.append(' ').append(e.getValue());
            shown++;
        }
        int more = sorted.size() - shown;
        if (more > 0) sb.append(tamil ? ", மேலும் " + more + " பேர்" : ", and " + more + " more");
        return sb.toString();
    }

    /** The sender as said aloud: a group message is "Group: Person" in the saved sender, here just the chat when it is a group. */
    static String displayName(MsgRecord r) {
        if (r.source.isWhatsApp() && !r.thread.isEmpty() && !r.thread.equalsIgnoreCase(r.sender)) return r.thread;
        return r.who().isEmpty() ? "unknown" : r.who();
    }

    /** By source, then sender, then time. */
    public static List<MsgRecord> readOrder(List<MsgRecord> messages) {
        List<MsgRecord> out = new ArrayList<>(messages);
        Comparator<MsgRecord> bySource = Comparator.comparingInt(r -> r.source.ordinal());
        out.sort(bySource.thenComparing(r -> displayName(r).toLowerCase(Locale.ROOT)).thenComparingLong(r -> r.timeMillis));
        return out;
    }

    /** A short, speakable version of a message's text. */
    public static String gist(String text, int max) {
        if (text == null) return "";
        String t = text.replaceAll("(?i)\\b(?:https?://|www\\.)\\S+", "link").replaceAll("[\\r\\n\\t]+", ". ").replaceAll("\\s+", " ").trim();
        if (t.length() <= max) return t;
        int cut = t.lastIndexOf(' ', max);
        return t.substring(0, cut > max / 2 ? cut : max).trim() + "...";
    }

    /** One message aloud: "Ravi on WhatsApp: ...", "Zomato on Gmail, arun at gmail.com: ...". */
    public static String readLine(MsgRecord r, boolean tamil) {
        String where = r.source.label(tamil) + (r.account.isEmpty() ? "" : ", " + spokenAccount(r.account));
        String body = r.source.isMail() && !r.thread.isEmpty() && r.text.startsWith(r.thread)
                ? r.thread + (r.text.substring(r.thread.length()).trim().isEmpty() ? "" : ". " + gist(r.text.substring(r.thread.length()).trim(), 140))
                : gist(r.text, 200);
        return tamil ? where + ", " + displayName(r) + ": " + body : displayName(r) + " on " + where + ": " + body;
    }

    /**
     * The promotional messages by source then sender, one line of gist each, at most eight senders.
     * Empty string when there are none.
     */
    public static String promoList(List<MsgRecord> promos, boolean tamil) {
        if (promos.isEmpty()) return "";
        Map<String, List<MsgRecord>> bySender = new LinkedHashMap<>();
        for (MsgRecord r : readOrder(promos)) bySender.computeIfAbsent(r.source.ordinal() + "|" + displayName(r), k -> new ArrayList<>()).add(r);
        StringBuilder sb = new StringBuilder();
        sb.append(tamil ? promos.size() + " விளம்பர செய்திகள். " : n(promos.size(), "promotional message", "promotional messages") + ". ");
        Source last = null;
        int shown = 0;
        for (List<MsgRecord> g : bySender.values()) {
            if (shown == PROMO_GROUPS_SHOWN) break;
            MsgRecord first = g.get(0);
            if (first.source != last) {
                sb.append(first.source.label(tamil)).append(": ");
                last = first.source;
            }
            sb.append(displayName(first));
            if (g.size() > 1) sb.append(tamil ? ", " + g.size() + " செய்திகள்" : ", " + g.size() + " messages");
            sb.append(", ").append(gist(g.get(g.size() - 1).text, 60)).append(". ");
            shown++;
        }
        int more = bySender.size() - shown;
        if (more > 0) sb.append(tamil ? "மேலும் " + more + " அனுப்புநர்கள்." : "And " + more + " more senders.");
        return sb.toString().trim();
    }

    /** Sorted copy, for tests and callers that want a stable list. */
    static List<MsgRecord> sortedByTime(List<MsgRecord> in) {
        List<MsgRecord> out = new ArrayList<>(in);
        Collections.sort(out, Comparator.comparingLong(r -> r.timeMillis));
        return out;
    }
}
