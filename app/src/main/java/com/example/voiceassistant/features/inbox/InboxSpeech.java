package com.example.voiceassistant.features.inbox;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** What Jarvis says about an inbox, in English or Tamil. Short, warm, newest first. Pure. */
final class InboxSpeech {
    private InboxSpeech() {}

    static final int PEOPLE_IN_SUMMARY = 5;
    static final int GROUPS_IN_SUMMARY = 3;
    static final int PROMOS_LISTED = 10;
    private static final int MAX_TEXT = 140;

    /** Counts, then people newest first, then groups (without the promotions question). */
    static String summary(InboxDigest d, boolean ta) {
        String app = d.app.label(ta);
        int p = d.people.size();
        int g = d.groups.size();
        StringBuilder b = new StringBuilder();
        if (p == 0 && g == 0) {
            b.append(ta ? app + "-இல் யாரும் உங்கள் பதிலுக்காகக் காத்திருக்கவில்லை."
                    : "Nobody on " + app + " is waiting for a reply.");
        } else {
            if (ta) {
                b.append(app).append("-இல் ");
                if (p > 0) b.append(p).append(" பேர்");
                if (p > 0 && g > 0) b.append(", ");
                if (g > 0) b.append(g).append(" குழு");
                b.append(" உங்கள் பதிலுக்காகக் காத்திருக்கிறார்கள்.");
            } else {
                b.append("On ").append(app).append(", ");
                if (p > 0) b.append(count(p, "person", "people"));
                if (p > 0 && g > 0) b.append(" and ");
                if (g > 0) b.append(count(g, "group", "groups"));
                b.append(p + g == 1 ? " is" : " are").append(" waiting for a reply.");
            }
        }
        if (d.mutedGroups > 0) {
            b.append(' ').append(ta ? d.mutedGroups + " மியூட் செய்த குழுக்களிலும் புதிய செய்திகள் உள்ளன."
                    : count(d.mutedGroups, "muted group has", "muted groups have") + " new messages too.");
        }
        for (int i = 0; i < Math.min(p, PEOPLE_IN_SUMMARY); i++) b.append(' ').append(line(d.people.get(i), d.app, ta));
        if (p > PEOPLE_IN_SUMMARY) {
            int more = p - PEOPLE_IN_SUMMARY;
            b.append(' ').append(ta ? "இன்னும் " + more + " பேர்." : "And " + count(more, "more person", "more people") + ".");
        }
        for (int i = 0; i < Math.min(g, GROUPS_IN_SUMMARY); i++) b.append(' ').append(line(d.groups.get(i), d.app, ta));
        if (g > GROUPS_IN_SUMMARY) {
            int more = g - GROUPS_IN_SUMMARY;
            b.append(' ').append(ta ? "இன்னும் " + more + " குழுக்கள்." : "And " + count(more, "more group", "more groups") + ".");
        }
        if (!d.followUps.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (InboxItem f : d.followUps) names.add(FollowUpWriter.firstName(f.name()));
            b.append(' ').append(ta ? join(names, true) + " உங்கள் கேள்விக்கு இன்னும் பதில் சொல்லவில்லை."
                    : join(names, false) + (names.size() == 1 ? " hasn't" : " haven't") + " answered your last message yet.");
        }
        return b.toString().trim();
    }

    /** "You also have 14 promotional messages, want me to list them?" (null when there are none). */
    static String promoQuestion(InboxDigest d, boolean ta) {
        int n = d.promos.size();
        if (n == 0) return null;
        boolean only = d.people.isEmpty() && d.groups.isEmpty() && d.followUps.isEmpty();
        if (ta) return (only ? "" : "மேலும் ") + n + " விளம்பர " + (d.app.email ? "மின்னஞ்சல்கள்" : "செய்திகள்")
                + " உள்ளன. பட்டியலிடட்டுமா?";
        String what = d.app.email ? count(n, "promotional email", "promotional emails") : count(n, "promotional message", "promotional messages");
        return (only ? "You have " : "You also have ") + what + ", want me to list them?";
    }

    /** "Zomato, Swiggy, HDFC Bank and 4 more." */
    static String promoList(InboxDigest d, boolean ta) {
        Set<String> names = new LinkedHashSet<>();
        for (ListRow r : d.promos) names.add(r.title.replace(" (channel)", ""));
        List<String> shown = new ArrayList<>();
        for (String n : names) {
            if (shown.size() >= PROMOS_LISTED) break;
            shown.add(n);
        }
        int more = names.size() - shown.size();
        if (more > 0) shown.add(ta ? "இன்னும் " + more : more + " more");
        return (ta ? "விளம்பரங்கள்: " : "They're from ") + join(shown, ta) + ".";
    }

    /** One line of the summary: "Ravi asked: Are you free tomorrow?", "In Family, Amma said: Dinner at 8." */
    static String line(InboxItem item, InboxApp app, boolean ta) {
        String name = item.name();
        String text = shorten(item.lastMessage());
        if (app.email && item.row.subject != null && !item.row.subject.isEmpty()) {
            String about = shorten(item.row.subject);
            if (ta) return name + " அனுப்பிய மின்னஞ்சல்: " + about + ".";
            return name + " emailed about " + about + (text.isEmpty() ? "." : ": " + text + end(text));
        }
        if (item.group()) {
            String who = item.lastSender();
            if (text.isEmpty()) return ta ? name + " குழுவில் புதிய செய்திகள்." : name + " has new messages.";
            if (who == null) return ta ? name + " குழுவில்: " + text : "In " + name + ": " + text + end(text);
            return ta ? name + " குழுவில் " + who + ": " + text : "In " + name + ", " + who + " " + verb(text) + ": " + text + end(text);
        }
        if (text.isEmpty() || isMedia(text)) {
            return ta ? name + " ஒரு " + (text.isEmpty() ? "செய்தி" : "படம் அல்லது குரல் செய்தி") + " அனுப்பியிருக்கிறார்."
                    : name + " sent you " + (text.isEmpty() ? (item.row.unread > 1 ? item.row.unread + " messages" : "a message")
                    : mediaName(text)) + ".";
        }
        if (ta) return name + ": " + text;
        return name + " " + verb(text) + ": " + text + end(text);
    }

    /** What the opened chat says, before the replies: "Ravi wrote: hi. Are you free tomorrow?" */
    static String opened(InboxItem item, InboxApp app, boolean ta) {
        String name = item.name();
        if (item.role == InboxItem.Role.FOLLOW_UP) {
            String mine = shorten(item.myLast == null ? item.row.preview : item.myLast);
            return ta ? name + "-க்கு நீங்கள் எழுதியது: " + mine + ". இன்னும் பதில் இல்லை."
                    : "You wrote to " + name + ": " + mine + end(mine) + " No answer yet.";
        }
        List<String> parts = new ArrayList<>();
        String lastWho = null;
        int from = Math.max(0, item.latest.size() - 3);
        StringBuilder b = new StringBuilder();
        if (item.latest.isEmpty()) return line(item, app, ta);
        for (int i = from; i < item.latest.size(); i++) {
            ChatReader.Message m = item.latest.get(i);
            String t = shorten(m.text);
            if (item.group() && m.sender != null && !m.sender.equals(lastWho)) {
                parts.add(m.sender + (ta ? ": " : " " + verb(t) + ": ") + t + end(t));
                lastWho = m.sender;
            } else {
                parts.add(t + end(t));
            }
        }
        if (item.group()) b.append(ta ? name + " குழுவில்: " : "In " + name + ": ");
        else b.append(ta ? name + ": " : name + " wrote: ");
        b.append(String.join(" ", parts));
        return b.toString();
    }

    /** "One: ... Two: ... Three: ..." then how to answer. */
    static String options(List<String> replies, boolean ta, boolean first) {
        String[] en = {"One", "Two", "Three"};
        String[] tm = {"ஒன்று", "இரண்டு", "மூன்று"};
        StringBuilder b = new StringBuilder(ta ? "பதில்கள். " : "You could say. ");
        for (int i = 0; i < Math.min(3, replies.size()); i++) {
            b.append(ta ? tm[i] : en[i]).append(": ").append(replies.get(i)).append(' ');
        }
        if (first) {
            b.append(ta ? "எதை அனுப்பட்டும்? அல்லது நீங்கள் சொல்வதை அனுப்பலாம், அல்லது \"அடுத்து\" என்று சொல்லுங்கள்."
                    : "Which one? Or tell me what to say, or say next.");
        } else {
            b.append(ta ? "எது?" : "Which one?");
        }
        return b.toString().trim();
    }

    static String verb(String text) {
        return text.trim().endsWith("?") ? "asked" : "said";
    }

    private static String end(String text) {
        String t = text.trim();
        return t.isEmpty() || t.matches(".*[.?!…]$") || t.matches(".*\\p{So}$") ? "" : ".";
    }

    static String shorten(String text) {
        String t = ScreenWords.clean(text);
        if (t.length() <= MAX_TEXT) return t;
        int cut = t.lastIndexOf(' ', MAX_TEXT);
        return t.substring(0, cut > 40 ? cut : MAX_TEXT) + "…";
    }

    static boolean isMedia(String text) {
        return text.toLowerCase(Locale.ROOT).matches("\\[?a photo or voice message\\]?|(?:photo|image|video|voice message|audio|sticker"
                + "|gif|document)(?:\\s*\\(?\\d+:\\d{2}\\)?)?|📷.*|🎤.*|🎥.*");
    }

    private static String mediaName(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        if (t.contains("voice") || t.contains("audio") || t.contains("🎤")) return "a voice message";
        if (t.contains("video") || t.contains("🎥")) return "a video";
        if (t.contains("sticker")) return "a sticker";
        if (t.contains("document")) return "a document";
        if (t.contains("photo or voice")) return "a photo or voice message";
        return "a photo";
    }

    static String count(int n, String one, String many) {
        return n + " " + (n == 1 ? one : many);
    }

    static String join(List<String> names, boolean ta) {
        if (names.isEmpty()) return "";
        if (names.size() == 1) return names.get(0);
        String and = ta ? " மற்றும் " : " and ";
        return String.join(", ", names.subList(0, names.size() - 1)) + and + names.get(names.size() - 1);
    }
}
