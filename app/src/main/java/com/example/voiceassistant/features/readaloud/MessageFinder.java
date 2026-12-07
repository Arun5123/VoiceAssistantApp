package com.example.voiceassistant.features.readaloud;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Finds someone's last message among the chat messages Jarvis has seen: the newest one from that
 * person, together with the few they sent just before it in the same chat (people often send one
 * thought as three quick messages). Pure.
 */
final class MessageFinder {
    private MessageFinder() {}

    /** Messages sent within this long before the last one count as the same "last message". */
    static final long BURST_MS = 10 * 60_000L;
    static final int BURST_MAX = 5;

    /** One chat message as seen in a notification. */
    static final class Msg {
        final String sender;
        /** The chat's name: the group's name, or the person for one-to-one chats. */
        final String chat;
        final String pkg;
        final String appName;
        final String text;
        final long time;
        final boolean group;

        Msg(String sender, String chat, String pkg, String appName, String text, long time, boolean group) {
            this.sender = sender == null ? "" : sender.trim();
            this.chat = chat == null ? this.sender : chat.trim();
            this.pkg = pkg == null ? "" : pkg;
            this.appName = appName == null ? "" : appName;
            this.text = text == null ? "" : text.trim();
            this.time = time;
            this.group = group;
        }
    }

    /**
     * @param names the spoken name and any contact names it stands for ("amma", "Lakshmi Kumar")
     * @param app   "whatsapp", "telegram", "sms", ... or null for any app
     * @return the message to read, or null when there is none from that person
     */
    static ReadItem lastFrom(List<String> names, String app, List<Msg> msgs) {
        Msg last = null;
        for (Msg m : msgs) {
            if (m.text.isEmpty() || !fromAnyOf(m, names) || !inApp(m, app)) continue;
            if (last == null || m.time > last.time) last = m;
        }
        if (last == null) return null;
        List<Msg> burst = new ArrayList<>();
        for (Msg m : msgs) {
            if (m.text.isEmpty() || !m.sender.equalsIgnoreCase(last.sender) || !m.chat.equalsIgnoreCase(last.chat)
                    || !m.pkg.equals(last.pkg)) continue;
            if (m.time <= last.time && m.time >= last.time - BURST_MS) burst.add(m);
        }
        burst.sort((a, b) -> Long.compare(a.time, b.time));
        if (burst.size() > BURST_MAX) burst = burst.subList(burst.size() - BURST_MAX, burst.size());
        Set<String> texts = new LinkedHashSet<>();
        for (Msg m : burst) texts.add(m.text);
        StringBuilder sb = new StringBuilder();
        for (String t : texts) {
            if (sb.length() > 0) sb.append(sb.toString().matches("(?s).*[.!?…]$") ? " " : ". ");
            sb.append(t);
        }
        String who = last.group && !last.chat.equalsIgnoreCase(last.sender) ? last.sender + " in " + last.chat : last.sender;
        return new ReadItem(ReadItem.Kind.MESSAGE, who, last.appName, "", sb.toString(), last.time);
    }

    static ReadItem lastFrom(String name, String app, List<Msg> msgs) {
        return lastFrom(Collections.singletonList(name), app, msgs);
    }

    private static boolean fromAnyOf(Msg m, List<String> names) {
        if (names.isEmpty() || (names.size() == 1 && names.get(0) == null)) return true; // "my last message": anyone
        for (String n : names) {
            if (n == null) continue;
            if (sameName(m.sender, n)) return true;
            // A group asked for by name: "read the last message from the family group".
            if (m.group && sameName(m.chat, n.replaceFirst("\\s+group$", ""))) return true;
        }
        return false;
    }

    private static boolean inApp(Msg m, String app) {
        if (app == null) return true;
        String pkg = m.pkg.toLowerCase(Locale.ROOT);
        String name = m.appName.toLowerCase(Locale.ROOT);
        switch (app) {
            case "whatsapp": return pkg.startsWith("com.whatsapp");
            case "telegram": return pkg.contains("telegram");
            case "sms": return pkg.contains("messaging") || pkg.contains("mms") || name.equals("messages");
            default: return name.contains(app) || pkg.contains(app);
        }
    }

    /** Whole-word match either way: "ravi" ~ "Ravi Kumar", "ravi kumar" ~ "Ravi"; emoji and marks ignored. */
    static boolean sameName(String sender, String asked) {
        String s = plain(sender);
        String a = plain(asked);
        if (s.isEmpty() || a.isEmpty()) return false;
        return (" " + s + " ").contains(" " + a + " ") || (" " + a + " ").contains(" " + s + " ");
    }

    private static String plain(String s) {
        if (s == null) return "";
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }
}
