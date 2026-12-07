package com.example.voiceassistant.features.briefing;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pure sentence building for the daily briefing (no Android imports, unit-tested). */
public final class BriefingText {
    /** Roughly 45 seconds of speech: English TTS ~2.5 words/s; Tamil words are longer. */
    public static final int MAX_WORDS_EN = 110;
    public static final int MAX_WORDS_TA = 75;

    static final String[] MONTHS_EN = {"January", "February", "March", "April", "May", "June", "July",
            "August", "September", "October", "November", "December"};
    static final String[] MONTHS_TA = {"ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை",
            "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்"};
    static final String[] WEEKDAYS_EN = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    static final String[] WEEKDAYS_TA = {"திங்கட்கிழமை", "செவ்வாய்க்கிழமை", "புதன்கிழமை", "வியாழக்கிழமை",
            "வெள்ளிக்கிழமை", "சனிக்கிழமை", "ஞாயிற்றுக்கிழமை"};

    /** A timed item (calendar event or reminder). hour < 0 means all day / no time. */
    public static final class Item {
        public final String title;
        public final int hour;
        public final int minute;

        public Item(String title, int hour, int minute) {
            this.title = title;
            this.hour = hour;
            this.minute = minute;
        }
    }

    private BriefingText() {}

    public static String greeting(int hour, boolean tamil) {
        if (hour < 12 && hour >= 4) return tamil ? "காலை வணக்கம்!" : "Good morning!";
        if (hour >= 12 && hour < 17) return tamil ? "மதிய வணக்கம்!" : "Good afternoon!";
        return tamil ? "மாலை வணக்கம்!" : "Good evening!";
    }

    /** "Friday, 30 October" / "அக்டோபர் 30, வெள்ளிக்கிழமை". */
    public static String dayMonth(LocalDate d, boolean tamil, boolean withWeekday) {
        int w = d.getDayOfWeek().getValue() - 1;
        int m = d.getMonthValue() - 1;
        if (tamil) {
            return MONTHS_TA[m] + " " + d.getDayOfMonth() + (withWeekday ? ", " + WEEKDAYS_TA[w] : "");
        }
        return (withWeekday ? WEEKDAYS_EN[w] + ", " : "") + d.getDayOfMonth() + " " + MONTHS_EN[m];
    }

    public static String datePhrase(LocalDate d, boolean tamil) {
        return tamil ? "இன்று " + dayMonth(d, true, true) + "." : "Today is " + dayMonth(d, false, true) + ".";
    }

    public static String weekday(DayOfWeek day, boolean tamil) {
        return (tamil ? WEEKDAYS_TA : WEEKDAYS_EN)[day.getValue() - 1];
    }

    /** "4 PM", "10:30 AM" / "மாலை 4 மணி", "காலை 10:30 மணி". */
    public static String clock(int hour, int minute, boolean tamil) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        String num = minute == 0 ? String.valueOf(h12) : String.format(Locale.ROOT, "%d:%02d", h12, minute);
        if (!tamil) return num + (hour < 12 ? " AM" : " PM");
        String period;
        if (hour < 4) period = "இரவு";
        else if (hour < 12) period = "காலை";
        else if (hour < 16) period = "மதியம்";
        else if (hour < 19) period = "மாலை";
        else period = "இரவு";
        return period + " " + num + " மணி";
    }

    /** "at 4 PM" / "மாலை 4 மணிக்கு". */
    public static String at(int hour, int minute, boolean tamil) {
        return tamil ? clock(hour, minute, true) + "க்கு" : "at " + clock(hour, minute, false);
    }

    /** "a", "a and b", "a, b and c" (Tamil: "a, b மற்றும் c"). */
    public static String join(List<String> parts, boolean tamil) {
        if (parts.isEmpty()) return "";
        if (parts.size() == 1) return parts.get(0);
        String and = tamil ? " மற்றும் " : " and ";
        return String.join(", ", parts.subList(0, parts.size() - 1)) + and + parts.get(parts.size() - 1);
    }

    public static int words(String text) {
        String t = text == null ? "" : text.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    /** Keeps sections in order while they fit in the word budget; the first is always kept. */
    public static String fit(List<String> sections, int maxWords) {
        StringBuilder sb = new StringBuilder();
        int used = 0;
        for (String s : sections) {
            if (s == null || s.trim().isEmpty()) continue;
            int w = words(s);
            if (sb.length() > 0 && used + w > maxWords) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(s.trim());
            used += w;
        }
        return sb.toString();
    }

    /** Calendar events still ahead today; null when there are none. */
    public static String events(List<Item> items, boolean tamil, int max) {
        if (items.isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(max, items.size()); i++) {
            Item it = items.get(i);
            if (tamil) {
                parts.add(it.hour < 0 ? "நாள் முழுவதும் " + it.title : at(it.hour, it.minute, true) + " " + it.title);
            } else {
                parts.add(it.hour < 0 ? it.title + ", all day" : it.title + " " + at(it.hour, it.minute, false));
            }
        }
        int more = items.size() - parts.size();
        if (tamil) {
            return "இன்றைய நிகழ்வுகள்: " + join(parts, true) + "." + (more > 0 ? " மேலும் " + more + " நிகழ்வுகள் உள்ளன." : "");
        }
        return "Coming up today: " + join(parts, false) + (more > 0 ? ", and " + more + " more" : "") + ".";
    }

    public static String calendarClear(boolean tamil) {
        return tamil ? "இன்று காலெண்டரில் வேறு நிகழ்வுகள் இல்லை." : "Your calendar is clear for the rest of today.";
    }

    /** Reminders due later today; null when there are none. */
    public static String reminders(List<Item> items, boolean tamil, int max) {
        if (items.isEmpty()) return null;
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < Math.min(max, items.size()); i++) {
            Item it = items.get(i);
            parts.add(tamil ? at(it.hour, it.minute, true) + " " + it.title : it.title + " " + at(it.hour, it.minute, false));
        }
        int more = items.size() - parts.size();
        if (tamil) {
            return "நினைவூட்டல்கள்: " + join(parts, true) + "." + (more > 0 ? " மேலும் " + more + " உள்ளன." : "");
        }
        return (items.size() == 1 ? "Reminder: " : "Reminders: ") + join(parts, false)
                + (more > 0 ? ", and " + more + " more" : "") + ".";
    }

    /** "It's Ravi's birthday today." / "Today is Kumar's anniversary." ; null when nobody. */
    public static String celebrations(List<String> birthdays, List<String> anniversaries, boolean tamil) {
        List<String> out = new ArrayList<>();
        if (!birthdays.isEmpty()) {
            out.add(tamil ? "இன்று " + join(birthdays, true) + (birthdays.size() == 1 ? " அவர்களின்" : " ஆகியோரின்") + " பிறந்தநாள்."
                    : birthdays.size() == 1 ? "It's " + birthdays.get(0) + "'s birthday today."
                    : "It's the birthday of " + join(birthdays, false) + " today.");
        }
        if (!anniversaries.isEmpty()) {
            out.add(tamil ? "இன்று " + join(anniversaries, true) + (anniversaries.size() == 1 ? " அவர்களின்" : " ஆகியோரின்") + " திருமண நாள்."
                    : anniversaries.size() == 1 ? "It's " + anniversaries.get(0) + "'s anniversary today."
                    : "It's the anniversary of " + join(anniversaries, false) + " today.");
        }
        return out.isEmpty() ? null : String.join(" ", out);
    }

    public static String headlinesQuestion(boolean tamil) {
        return tamil ? "இன்றைய முக்கிய செய்திகளைப் படிக்கட்டுமா?" : "Shall I read today's top headlines?";
    }

    /** Weather answers that ask back ("Which city?") are not worth reading in a briefing. */
    public static boolean usableWeather(String answer) {
        return answer != null && !answer.trim().isEmpty() && !answer.contains("?");
    }
}
