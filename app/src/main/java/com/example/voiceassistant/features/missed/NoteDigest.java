package com.example.voiceassistant.features.missed;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Unread notifications grouped by app, busiest app first, with who wrote in the messaging apps.
 * Missed-call notifications from the dialer are left out (the call log covers them), and so are
 * Jarvis's own.
 */
final class NoteDigest {
    private NoteDigest() {}

    static final class App {
        final String pkg;
        final String name;
        int count;
        final List<String> senders = new ArrayList<>();

        App(String pkg, String name) {
            this.pkg = pkg;
            this.name = name;
        }

        boolean messaging() {
            return MESSAGING.containsKey(pkg);
        }

        /** The word "read my ___ notifications" understands for this app, or null. */
        String commandWord() {
            return MESSAGING.get(pkg);
        }
    }

    /** Messaging apps and the name the notification reader understands in "read my X notifications". */
    private static final Map<String, String> MESSAGING = new LinkedHashMap<>();

    static {
        MESSAGING.put("com.whatsapp", "whatsapp");
        MESSAGING.put("com.whatsapp.w4b", "whatsapp");
        MESSAGING.put("org.telegram.messenger", "telegram");
        MESSAGING.put("com.instagram.android", "instagram");
        MESSAGING.put("com.microsoft.teams", "teams");
        MESSAGING.put("com.google.android.apps.messaging", "messages");
        MESSAGING.put("com.samsung.android.messaging", "messages");
        MESSAGING.put("org.thoughtcrime.securesms", "signal");
        MESSAGING.put("com.facebook.orca", "facebook");
        MESSAGING.put("com.google.android.gm", "gmail");
        MESSAGING.put("com.microsoft.office.outlook", "outlook");
    }

    private static final Set<String> SKIP = new HashSet<>(Arrays.asList(
            "com.example.voiceassistant", "android", "com.android.systemui",
            "com.samsung.android.dialer", "com.google.android.dialer", "com.android.dialer",
            "com.android.server.telecom", "com.samsung.android.incallui", "com.android.phone"));

    /** Summary lines like "3 new messages" or "5 messages from 2 chats" aren't senders. */
    private static final Pattern NOT_A_SENDER = Pattern.compile(
            "(?i)^(?:\\d+\\s+(?:new\\s+)?(?:messages?|notifications?|chats?|emails?)\\b.*|whatsapp|new messages?|you|me)$");
    private static final Pattern COUNT_SUFFIX = Pattern.compile("(?i)\\s*[(:]?\\s*\\d+\\s+(?:new\\s+)?messages?\\s*\\)?\\s*$");

    static List<App> group(List<Report.Note> notes) {
        Map<String, App> byPkg = new LinkedHashMap<>();
        for (Report.Note n : notes) {
            if (n.pkg.isEmpty() || SKIP.contains(n.pkg)) continue;
            App app = byPkg.get(n.pkg);
            if (app == null) {
                app = new App(n.pkg, n.app);
                byPkg.put(n.pkg, app);
            }
            app.count++;
            String who = sender(n.title, n.app);
            if (app.messaging() && !who.isEmpty() && !containsIgnoreCase(app.senders, who)) app.senders.add(who);
        }
        List<App> out = new ArrayList<>(byPkg.values());
        out.sort((a, b) -> Integer.compare(b.count, a.count)); // stable: ties keep arrival order
        return out;
    }

    static int total(List<App> apps) {
        int n = 0;
        for (App a : apps) n += a.count;
        return n;
    }

    /** "Ravi (3 messages)" -> "Ravi"; "" for summary titles. */
    static String sender(String title, String appName) {
        String t = title == null ? "" : COUNT_SUFFIX.matcher(title.trim()).replaceAll("").trim();
        if (t.isEmpty() || t.equalsIgnoreCase(appName) || NOT_A_SENDER.matcher(t).matches()) return "";
        return t;
    }

    private static boolean containsIgnoreCase(List<String> list, String s) {
        for (String x : list) if (x.toLowerCase(Locale.ROOT).equals(s.toLowerCase(Locale.ROOT))) return true;
        return false;
    }
}
