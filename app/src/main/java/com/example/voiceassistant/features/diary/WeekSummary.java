package com.example.voiceassistant.features.diary;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "How was my week?": one spoken paragraph from the week's diary entries, like "Mostly good this
 * week. Tuesday was stressful — you mentioned work. Thursday was lovely — you talked about family."
 * Pure (no Android), so it is tested on the JVM.
 */
final class WeekSummary {
    private WeekSummary() {}

    private static final String[] DAYS_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAYS_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};

    /** One calendar day of entries. */
    static final class Day {
        final int weekday; // Calendar.SUNDAY..SATURDAY
        final List<Diary.Entry> entries = new ArrayList<>();

        Day(int weekday) {
            this.weekday = weekday;
        }

        double score() {
            double sum = 0;
            for (Diary.Entry e : entries) sum += e.score;
            return sum / entries.size();
        }

        String text() {
            StringBuilder sb = new StringBuilder();
            for (Diary.Entry e : entries) sb.append(e.text).append(' ');
            return sb.toString();
        }
    }

    static String summarise(List<Diary.Entry> entries, boolean tamil) {
        if (entries.isEmpty()) {
            return tamil ? "இந்த வாரம் டைரியில் எதுவும் எழுதவில்லை. இரவு 'என் நாளைக் குறித்துக்கொள்' என்று சொல்லுங்கள்."
                    : "You haven't written in your diary this week. Tell me about your day in the evening and I'll keep track.";
        }
        List<Day> days = byDay(entries);
        double sum = 0;
        for (Day d : days) sum += d.score();
        double avg = sum / days.size();
        Day worst = null, best = null;
        for (Day d : days) {
            if (d.score() <= 2.5 && (worst == null || d.score() < worst.score())) worst = d;
            if (d.score() >= 3.5 && (best == null || d.score() > best.score())) best = d;
        }
        StringBuilder sb = new StringBuilder();
        if (tamil) {
            sb.append(avg >= 3.5 ? "இந்த வாரம் பெரும்பாலும் நல்லபடியாக இருந்தது." : avg >= 2.6 ? "இந்த வாரம் கலவையாக இருந்தது."
                    : "இந்த வாரம் கொஞ்சம் கடினமாக இருந்தது.");
        } else {
            sb.append(avg >= 3.5 ? "Mostly good this week." : avg >= 2.6 ? "A mixed week." : "It's been a tough week.");
        }
        if (worst != null) sb.append(' ').append(line(worst, false, tamil));
        if (best != null) sb.append(' ').append(line(best, true, tamil));
        if (worst != null && avg < 3.5) {
            sb.append(' ').append(tamil ? "இந்த வார இறுதியில் கொஞ்சம் ஓய்வெடுங்கள்." : "Go easy on yourself this weekend.");
        }
        return sb.toString();
    }

    /** "Tuesday was stressful — you mentioned work." */
    private static String line(Day d, boolean good, boolean tamil) {
        List<String> topics = MoodWords.topics(d.text());
        String topic = topics.isEmpty() ? null : MoodWords.topicName(topics.get(0), tamil);
        String day = tamil ? DAYS_TA[d.weekday - 1] : DAYS_EN[d.weekday - 1];
        if (tamil) {
            String how = good ? " நல்ல நாள்" : " கடினமான நாள்";
            return day + how + (topic == null ? "." : " — " + topic + " பற்றி சொன்னீர்கள்.");
        }
        String how = good ? (d.score() >= 4.5 ? "great" : "a good day") : lowAdjective(MoodWords.firstLowWord(d.text()));
        return day + " was " + how + (topic == null ? "." : " — you mentioned " + topic + ".");
    }

    /** "stressed" -> "stressful", "tired" -> "tiring"; otherwise "hard". */
    static String lowAdjective(String word) {
        if (word == null) return "hard";
        switch (word) {
            case "stressed": case "stress": case "stressful": case "tense": case "tension": case "hectic": case "overwhelmed":
                return "stressful";
            case "tired": case "exhausted": case "drained":
                return "tiring";
            case "sad": case "lonely": case "crying": case "cried": case "depressed": case "miserable":
                return "a sad day";
            case "sick": case "fever": case "headache": case "pain": case "unwell": case "hurt":
                return "rough";
            case "angry": case "frustrated": case "annoyed": case "irritated": case "upset":
                return "frustrating";
            case "worried": case "anxious": case "scared": case "afraid":
                return "worrying";
            default:
                return "hard";
        }
    }

    private static List<Day> byDay(List<Diary.Entry> entries) {
        Map<String, Day> days = new LinkedHashMap<>();
        Calendar cal = Calendar.getInstance();
        for (Diary.Entry e : entries) {
            cal.setTimeInMillis(e.at);
            String key = cal.get(Calendar.YEAR) + "-" + cal.get(Calendar.DAY_OF_YEAR);
            Day d = days.get(key);
            if (d == null) days.put(key, d = new Day(cal.get(Calendar.DAY_OF_WEEK)));
            d.entries.add(e);
        }
        return new ArrayList<>(days.values());
    }
}
