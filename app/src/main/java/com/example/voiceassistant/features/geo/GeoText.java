package com.example.voiceassistant.features.geo;

import java.util.List;
import java.util.Locale;

/** What Jarvis says about place reminders, in English and Tamil. Pure Java. */
final class GeoText {
    private GeoText() {}

    /** "call my mom" → "call your mom" (Jarvis speaks to the user). */
    static String second(String task) {
        if (task == null) return "";
        return task.replaceAll("\\bi am\\b", "you are")
                .replaceAll("\\bmyself\\b", "yourself")
                .replaceAll("\\bmy\\b", "your")
                .replaceAll("\\bmine\\b", "yours")
                .replaceAll("\\bme\\b", "you")
                .replaceAll("\\bi\\b", "you");
    }

    /** "when you reach home" / "when you leave the office" / "when you leave" (place unknown). */
    static String when(String placeKey, boolean arrive) {
        if (placeKey == null || placeKey.isEmpty()) return arrive ? "when you get there" : "when you leave";
        return (arrive ? "when you reach " : "when you leave ") + PlaceNames.label(placeKey);
    }

    static String whenTamil(String placeKey, boolean arrive) {
        String label = PlaceNames.label(placeKey);
        return arrive ? PlaceNames.tamilTo(placeKey, label) + " சென்றதும்" : PlaceNames.tamilFrom(placeKey, label) + " கிளம்பும்போது";
    }

    /** "You've reached home." / "You're leaving the office." */
    static String event(String placeKey, String label, boolean arrive) {
        String l = label == null || label.isEmpty() ? PlaceNames.label(placeKey) : label;
        return arrive ? "You've reached " + l + "." : "You're leaving " + l + ".";
    }

    static String eventTamil(String placeKey, String label, boolean arrive) {
        String l = label == null || label.isEmpty() ? PlaceNames.label(placeKey) : label;
        return arrive ? PlaceNames.tamilTo(placeKey, l) + " வந்துவிட்டீர்கள்." : PlaceNames.tamilFrom(placeKey, l) + " கிளம்புகிறீர்கள்.";
    }

    /** "Reminder: buy milk." / "Reminders: buy milk, and water the plants." */
    static String tasks(List<PlaceReminder> due) {
        StringBuilder sb = new StringBuilder(due.size() == 1 ? "Reminder: " : "Reminders: ");
        for (int i = 0; i < due.size(); i++) {
            if (i > 0) sb.append(i == due.size() - 1 ? ", and " : ", ");
            sb.append(second(due.get(i).task));
        }
        return sb.append('.').toString();
    }

    static String tasksTamil(List<PlaceReminder> due) {
        StringBuilder sb = new StringBuilder("நினைவூட்டல்: ");
        for (int i = 0; i < due.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(second(due.get(i).task));
        }
        return sb.append('.').toString();
    }

    /** One line per reminder for "what are my place reminders". */
    static String list(List<PlaceReminder> items, boolean tamil) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            PlaceReminder r = items.get(i);
            if (i > 0) sb.append(tamil ? "; " : i == items.size() - 1 ? "; and " : "; ");
            if (tamil) {
                sb.append(whenTamil(r.placeKey, r.arrive)).append(", ").append(second(r.task));
            } else {
                sb.append(when(r.placeKey, r.arrive)).append(", ").append(second(r.task));
            }
        }
        return sb.append('.').toString();
    }

    /** "Anna Nagar, Chennai, Tiruvallur, Tamil Nadu, 600040, India" → "Anna Nagar, Chennai, Tiruvallur". */
    static String shortName(String displayName) {
        if (displayName == null) return "";
        StringBuilder sb = new StringBuilder();
        int parts = 0;
        for (String p : displayName.split(",")) {
            String s = p.trim();
            if (s.isEmpty() || s.matches("\\d[\\d ]*")) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(s);
            if (++parts == 3) break;
        }
        return sb.toString();
    }

    /**
     * Said after saving a place: for a looked-up town or suburb, that the reminder comes anywhere in
     * that area; for a vague "here" fix, how accurate it was; else "".
     */
    static String precisionNote(SavedPlace p, boolean tamil) {
        if (p == null) return "";
        if (p.area > 0) {
            String size = p.radius() >= 1000
                    ? String.format(Locale.ROOT, "%d km", Math.round(p.radius() / 1000f))
                    : String.format(Locale.ROOT, "%d metres", Math.round(p.radius() / 50f) * 50);
            return tamil ? " அந்தப் பகுதிக்குள் சுமார் " + size + " எல்லைக்குள் எங்கே வந்தாலும் நினைவூட்டுவேன்."
                    : " That's an area, so I'll remind you anywhere within about " + size + " of its middle.";
        }
        return accuracyNote(p.accuracy, tamil);
    }

    /** "about 300 metres" for an imprecise fix, else "". */
    static String accuracyNote(float accuracyMeters, boolean tamil) {
        if (accuracyMeters <= 100) return "";
        long m = Math.round(accuracyMeters / 50.0) * 50;
        return tamil ? " இடம் சுமார் " + m + " மீட்டர் துல்லியம் மட்டுமே, அதனால் நினைவூட்டல் சற்று முன்னோ பின்னோ வரலாம்."
                : String.format(Locale.ROOT, " The position is only accurate to about %d metres, so the reminder may come a little early or late.", m);
    }
}
