package com.example.voiceassistant.features.meetingprep;

import com.example.voiceassistant.features.briefing.BriefingText;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * What Jarvis says before a meeting: the event (title, time, who, where) and the related recent
 * messages and emails, each short. Pure Java.
 */
public final class MeetingPrepText {
    private MeetingPrepText() {}

    private static final int MAX_PEOPLE = 3;
    private static final int MAX_QUOTE_WORDS = 18;

    /** "In 10 minutes: ..." when it's close, else "Your next meeting: ..." ("prep me" may be hours ahead). */
    public static String compose(MeetingMatcher.Meeting m, List<MeetingMatcher.Hit> hits, long now, boolean tamil) {
        StringBuilder sb = new StringBuilder(event(m, now, tamil));
        if (hits.isEmpty()) {
            if (!m.attendees.isEmpty()) {
                sb.append(' ').append(tamil ? "அவர்களிடமிருந்து சமீபத்திய செய்திகள் எதுவும் இல்லை." : "Nothing recent from them in your messages.");
            }
            return sb.toString();
        }
        sb.append(' ').append(tamil ? "தொடர்புடையவை:" : hits.size() == 1 ? "One related message." : "Related messages.");
        for (MeetingMatcher.Hit h : hits) sb.append(' ').append(item(h.item, now, tamil));
        return sb.toString().trim();
    }

    static String event(MeetingMatcher.Meeting m, long now, boolean tamil) {
        long mins = Math.max(0, Math.round((m.start - now) / 60_000.0));
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(m.start);
        String at = BriefingText.at(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), tamil);
        String title = m.title.isEmpty() ? (tamil ? "ஒரு கூட்டம்" : "a meeting") : m.title;
        List<String> who = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_PEOPLE, m.attendees.size()); i++) who.add(firstName(m.attendees.get(i)));
        int more = m.attendees.size() - who.size();
        if (tamil) {
            String when = mins <= 15 ? mins + " நிமிடங்களில்" : at;
            StringBuilder sb = new StringBuilder(when + ": " + title);
            if (!who.isEmpty()) sb.append(", ").append(BriefingText.join(who, true)).append(more > 0 ? " மற்றும் " + more + " பேருடன்" : " உடன்");
            if (!m.location.isEmpty()) sb.append(", இடம் ").append(m.location);
            return sb.append('.').toString();
        }
        if (more > 0) who.add(more == 1 ? "one more" : more + " others");
        StringBuilder sb = new StringBuilder(mins <= 15 ? "In " + (mins == 1 ? "a minute" : mins + " minutes") + ": " + title + ", " + at
                : "Your next meeting: " + title + ", " + at);
        if (!who.isEmpty()) sb.append(", with ").append(BriefingText.join(who, false));
        if (!m.location.isEmpty() && !m.location.startsWith("http")) sb.append(", at ").append(m.location);
        else if (m.location.startsWith("http")) sb.append(", online");
        return sb.append('.').toString();
    }

    static String item(MeetingMatcher.Item it, long now, boolean tamil) {
        String quote = quote(it.text);
        String ago = ago(now - it.time, tamil);
        String app = it.app.isEmpty() ? "" : it.app;
        if (tamil) {
            return it.sender + (app.isEmpty() ? "" : " (" + app + ")") + (ago.isEmpty() ? "" : ", " + ago) + ": \"" + quote + "\"";
        }
        String head = it.email ? "An email from " + it.sender : it.sender + (app.isEmpty() ? "" : " on " + app);
        return head + (ago.isEmpty() ? "" : ", " + ago) + ": \"" + quote + "\"";
    }

    static String quote(String text) {
        String t = text.replaceAll("\\s+", " ").trim();
        String[] w = t.split(" ");
        if (w.length > MAX_QUOTE_WORDS) t = String.join(" ", java.util.Arrays.copyOf(w, MAX_QUOTE_WORDS)) + "...";
        return t;
    }

    static String ago(long ms, boolean tamil) {
        if (ms < 0) return "";
        long min = ms / 60_000;
        if (min < 2) return tamil ? "இப்போது" : "just now";
        if (min < 60) return tamil ? min + " நிமிடங்கள் முன்" : min + " minutes ago";
        long h = min / 60;
        if (h < 24) return tamil ? h + " மணி நேரம் முன்" : (h == 1 ? "an hour ago" : h + " hours ago");
        long d = h / 24;
        return tamil ? (d == 1 ? "நேற்று" : d + " நாட்கள் முன்") : (d == 1 ? "yesterday" : d + " days ago");
    }

    static String firstName(String name) {
        String n = name == null ? "" : name.trim();
        int sp = n.indexOf(' ');
        return sp > 0 ? n.substring(0, sp) : n;
    }

    /** The first attendee's first name to offer an email search for, or "". */
    public static String mainPerson(MeetingMatcher.Meeting m, List<MeetingMatcher.Hit> hits) {
        if (!m.attendees.isEmpty()) return firstName(m.attendees.get(0));
        for (MeetingMatcher.Hit h : hits) if (!h.person.isEmpty()) return firstName(h.person);
        return "";
    }
}
