package com.example.voiceassistant.features.lockscreen;

import com.example.voiceassistant.services.NotificationReaderService;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The lock-screen answer to "any messages?", "any messages from Amma?", "did Ravi reply?", "any
 * emails?" and "what did I miss?": how many and who from, never what they say. Pure apart from
 * {@link #fromItems}, which only reads the notification reader's items.
 */
public final class LockedMessages {
    private LockedMessages() {}

    private static final int MAX_NAMES = 4;

    /** One unread chat or email as the lock screen may mention it. */
    public static final class Notice {
        final String sender;
        final String app;
        final int count;
        final boolean mail;
        final boolean group;

        public Notice(String sender, String app, int count, boolean mail, boolean group) {
            this.sender = sender == null ? "" : sender.trim();
            this.app = app == null ? "" : app.trim();
            this.count = Math.max(1, count);
            this.mail = mail;
            this.group = group;
        }
    }

    private static final Pattern FROM = Pattern.compile("\\b(?:from|by) ([a-z][a-z .']{0,40}?)(?: (?:on|in) (?:whatsapp|telegram|sms|gmail|email|outlook))?(?: today| yet| now)?$");
    private static final Pattern DID = Pattern.compile("^(?:did|has) ([a-z][a-z .']{0,30}?) (?:message|messaged|text|texted|whatsapp|whatsapped|email|emailed|mail|mailed|"
            + "ping|pinged|write to|wrote to|reply|replied|respond|responded|answer|answered)\\b");
    private static final Pattern MAIL_WORD = Pattern.compile("\\b(?:e-?mails?|mails?|inbox|gmail|outlook)\\b");
    private static final Pattern CHAT_ONLY = Pattern.compile("\\b(?:messages?|texts?|whatsapps?|chats?|msgs?)\\b");

    /** The person asked about ("any messages from Amma" -> "amma"), or null for everyone. */
    public static String personAskedAbout(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT);
        Matcher m = FROM.matcher(c);
        if (m.find()) return clean(m.group(1));
        m = DID.matcher(c);
        if (m.find()) return clean(m.group(1));
        return null;
    }

    private static String clean(String name) {
        String n = name.trim().replaceFirst("^(?:my|the)\\s+", "").trim();
        return n.isEmpty() || n.matches("(?:i|you|we|they)(?: .*)?") || n.matches("(?:anyone|anybody|someone|somebody|everyone|whatsapp|telegram|gmail|email|outlook)") ? null : n;
    }

    /** What the question is about. */
    enum Scope { ALL, CHATS, MAIL }

    static Scope scope(String command) {
        String c = command == null ? "" : command.toLowerCase(Locale.ROOT);
        if (MAIL_WORD.matcher(c).find()) return Scope.MAIL;
        if (CHAT_ONLY.matcher(c).find()) return Scope.CHATS;
        return Scope.ALL;
    }

    private static final Pattern APP_NAMED = Pattern.compile("\\b(whatsapp|telegram|signal|instagram|teams)\\b");

    /** BUG-22: "any new Telegram messages" is about that app only; null when the question names no chat app. */
    static String appAskedAbout(String command) {
        Matcher m = APP_NAMED.matcher(command == null ? "" : command.toLowerCase(Locale.ROOT));
        return m.find() ? m.group(1) : null;
    }

    /** The spoken answer: counts and names only, ending with an offer to read after the unlock. */
    public static String answer(String command, List<Notice> notices, boolean tamil) {
        Scope scope = scope(command);
        String who = personAskedAbout(command);
        String appFilter = appAskedAbout(command);
        List<Notice> kept = new ArrayList<>();
        for (Notice n : notices) {
            if (appFilter != null && !n.app.toLowerCase(Locale.ROOT).contains(appFilter)) continue;
            if (scope == Scope.MAIL && !n.mail) continue;
            if (scope == Scope.CHATS && n.mail) continue;
            if (who != null && !sameName(n.sender, who)) continue;
            kept.add(n);
        }
        String noun = scope == Scope.MAIL ? (tamil ? "மின்னஞ்சல்" : "email") : (tamil ? "செய்தி" : "message");
        if (kept.isEmpty()) {
            if (who != null) {
                String name = title(who);
                return tamil ? name + " இடமிருந்து புதிதாக எதுவும் இல்லை." : "Nothing new from " + name + ".";
            }
            if (appFilter != null) {
                String shown = Character.toUpperCase(appFilter.charAt(0)) + appFilter.substring(1);
                return tamil ? shown + " இல் புதிதாக எதுவும் இல்லை." : "Nothing new on " + shown + ".";
            }
            return tamil ? "புதிய " + noun + " எதுவும் இல்லை." : "No new " + noun + "s.";
        }
        int total = 0;
        for (Notice n : kept) total += n.count;
        if (who != null) {
            Notice first = kept.get(0);
            String name = displayName(first, tamil);
            String app = first.app.isEmpty() ? "" : (tamil ? " (" + first.app + ")" : " on " + first.app);
            return tamil
                    ? "ஆம், " + name + " இடமிருந்து " + total + " " + noun + app + ". அன்லாக் செய்தால் படித்துக் காட்டுகிறேன்."
                    : "Yes, " + plural(total, noun) + " from " + name + app + ". Unlock your phone and I'll read "
                    + (total == 1 ? "it" : "them") + " to you.";
        }
        List<Notice> chats = new ArrayList<>();
        List<Notice> mails = new ArrayList<>();
        for (Notice n : kept) (n.mail ? mails : chats).add(n);
        StringBuilder sb = new StringBuilder();
        if (!chats.isEmpty()) sb.append(part(chats, tamil ? "செய்தி" : "message", tamil));
        if (!mails.isEmpty()) {
            if (sb.length() > 0) sb.append(tamil ? " மேலும் " : " Also ");
            String mailPart = part(mails, tamil ? "மின்னஞ்சல்" : "email", tamil);
            sb.append(sb.length() > 0 && !tamil ? Character.toLowerCase(mailPart.charAt(0)) + mailPart.substring(1) : mailPart);
        }
        sb.append(tamil ? " அன்லாக் செய்தால் படித்துக் காட்டுகிறேன்." : " Unlock your phone if you'd like me to read them.");
        return sb.toString().trim();
    }

    private static String part(List<Notice> list, String noun, boolean tamil) {
        Map<String, Integer> bySender = new LinkedHashMap<>();
        int total = 0;
        for (Notice n : list) {
            String name = displayName(n, tamil);
            bySender.merge(name, n.count, Integer::sum);
            total += n.count;
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, Integer> e : bySender.entrySet()) {
            if (names.size() == MAX_NAMES) break;
            names.add(tamil ? e.getKey() + " (" + e.getValue() + ")" : e.getValue() + " from " + e.getKey());
        }
        int others = bySender.size() - names.size();
        if (others > 0) names.add(tamil ? "மேலும் " + others + " பேர்" : others == 1 ? "one more person" : others + " more people");
        if (tamil) return total + " புதிய " + noun + ": " + String.join(", ", names) + ".";
        if (bySender.size() == 1) {
            return "You have " + plural(total, noun) + " from " + bySender.keySet().iterator().next() + ".";
        }
        return "You have " + plural(total, noun) + ": " + join(names) + ".";
    }

    private static String displayName(Notice n, boolean tamil) {
        String s = n.sender.isEmpty() ? (tamil ? "ஒருவர்" : "someone") : n.sender;
        if (n.group) return tamil ? s + " குழு" : "the " + s + " group";
        return s;
    }

    private static String plural(int n, String noun) {
        return (n == 1 ? "one " + noun : n + " " + noun + "s");
    }

    private static String join(List<String> parts) {
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
    }

    private static String title(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.split("\\s+")) {
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    /** "Amma" matches "Amma ❤️" and "Ravi" matches "Ravi Kumar"; whole words only. */
    static boolean sameName(String sender, String asked) {
        if (sender == null || asked == null) return false;
        String s = " " + sender.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim() + " ";
        String a = asked.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
        return !a.isEmpty() && s.contains(" " + a + " ");
    }

    /** Unread chat and email notifications as lock-screen notices (other notifications are left out). */
    public static List<Notice> fromItems(List<NotificationReaderService.Item> items) {
        List<Notice> out = new ArrayList<>();
        if (items == null) return out;
        for (NotificationReaderService.Item i : items) {
            if (i == null || i.packageName == null || !NotificationReaderService.isMessagingApp(i.packageName)) continue;
            boolean mail = i.packageName.equals("com.google.android.gm") || i.packageName.equals("com.microsoft.office.outlook");
            int count = i.unreadCount;
            if (count == 0) {
                for (NotificationReaderService.Message m : i.messages) if (!m.fromMe) count++;
            }
            String sender = i.groupChat && !i.conversationTitle.isEmpty() ? i.conversationTitle : i.title;
            out.add(new Notice(sender, i.appName, count, mail, i.groupChat));
        }
        return out;
    }
}
