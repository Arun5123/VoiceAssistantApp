package com.example.voiceassistant.features.health;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Step goal maths and words (pure Java): progress towards the daily goal, the 6:50 PM nudge when
 * under 60% ("You're at 4,200 steps. A 40 minute walk would get you to your 8,000 goal."), and the
 * weekly summary from the daily history ({epoch day -> steps}).
 */
final class StepGoal {
    private StepGoal() {}

    static final int MIN_GOAL = 1000;
    static final int MAX_GOAL = 50000;
    /** The evening nudge only when under this share of the goal. */
    static final double NUDGE_SHARE = 0.6;
    /** A brisk walk is about 100 steps a minute. */
    static final int STEPS_PER_MINUTE = 100;

    private static final Pattern THOUSAND = Pattern.compile("\\b(\\d{1,2}(?:\\.\\d)?)\\s*(?:thousand|k)\\b");
    private static final Pattern NUMBER = Pattern.compile("\\b(\\d{3,6})\\b");

    /** The goal said in {@code text} ("8000", "8 thousand", "10k"), or -1. */
    static int parseGoal(String text) {
        if (text == null) return -1;
        String t = NumberWords.toDigits(text.toLowerCase(Locale.ROOT).replaceAll("(?<=\\d),(?=\\d)", ""));
        Matcher k = THOUSAND.matcher(t);
        if (k.find()) return (int) Math.round(Double.parseDouble(k.group(1)) * 1000);
        Matcher m = NUMBER.matcher(t);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    static String n(long steps) {
        return String.format(Locale.ROOT, "%,d", steps);
    }

    /** " That's 53% of your 8,000 goal." / " You've reached your 8,000 goal!" ("" without a goal). */
    static String progress(long steps, int goal, boolean tamil) {
        if (goal <= 0) return "";
        if (steps >= goal) {
            return tamil ? " இன்றைய " + n(goal) + " அடி இலக்கை எட்டிவிட்டீர்கள்!" : " You've reached your " + n(goal) + " goal!";
        }
        long pct = steps * 100 / goal;
        return tamil ? " இது உங்கள் " + n(goal) + " இலக்கில் " + pct + "%." : " That's " + pct + "% of your " + n(goal) + " goal.";
    }

    static boolean shouldNudge(long steps, int goal) {
        return goal > 0 && steps < goal * NUDGE_SHARE;
    }

    /** Minutes of brisk walking for the rest of the goal, rounded up to 5. */
    static int walkMinutes(long steps, int goal) {
        long left = Math.max(0, goal - steps);
        int minutes = (int) Math.ceil(left / (double) STEPS_PER_MINUTE);
        return Math.max(5, (minutes + 4) / 5 * 5);
    }

    /** "You're at 4,200 steps. A 40 minute walk would get you to your 8,000 goal." */
    static String nudge(long steps, int goal, boolean tamil) {
        int minutes = walkMinutes(steps, goal);
        if (tamil) {
            return minutes > 60
                    ? "இன்று இதுவரை " + n(steps) + " அடிகள். ஒரு மணி நேர நடை உங்கள் " + n(goal) + " இலக்கை நெருங்க உதவும்."
                    : "இன்று இதுவரை " + n(steps) + " அடிகள். " + minutes + " நிமிட நடை உங்கள் " + n(goal) + " இலக்கை எட்ட உதவும்.";
        }
        return minutes > 60
                ? "You're at " + n(steps) + " steps today. An hour's walk would get you most of the way to your " + n(goal) + " goal."
                : "You're at " + n(steps) + " steps today. A " + minutes + " minute walk would get you to your " + n(goal) + " goal.";
    }

    /** The last seven days (today included) from the history. */
    static final class Week {
        int days;        // days with a count
        long total;
        long average;
        int hit;         // days at or over the goal
        long bestDay = -1;
        long best;
    }

    static Week week(Map<Long, Long> history, long today, int goal) {
        Week w = new Week();
        for (long d = today - 6; d <= today; d++) {
            Long s = history.get(d);
            if (s == null || s < 0) continue;
            w.days++;
            w.total += s;
            if (goal > 0 && s >= goal) w.hit++;
            if (s > w.best) {
                w.best = s;
                w.bestDay = d;
            }
        }
        w.average = w.days == 0 ? 0 : w.total / w.days;
        return w;
    }

    private static final String[] DAYS_EN = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
    private static final String[] DAYS_TA = {"திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி", "ஞாயிறு"};

    /** "In the last 7 days you walked about 38,400 steps, around 5,500 a day. You reached your 8,000 goal on 2 days..." */
    static String weekText(Week w, long today, int goal, boolean tamil) {
        if (w.days == 0) {
            return tamil ? "இந்த வாரத்துக்கான அடி எண்ணிக்கை என்னிடம் இல்லை. \"how many steps today\" என்று கேட்கும்போது கணக்கு சேமிக்கிறேன்."
                    : "I don't have step counts for this week yet. I keep a count each day I read the step counter.";
        }
        int dow = LocalDate.ofEpochDay(w.bestDay).getDayOfWeek().getValue() - 1;
        String bestName = w.bestDay == today ? (tamil ? "இன்று" : "today") : tamil ? DAYS_TA[dow] : DAYS_EN[dow];
        StringBuilder sb = new StringBuilder();
        if (tamil) {
            sb.append("கடந்த 7 நாட்களில் சுமார் ").append(n(w.total)).append(" அடிகள், தினமும் சராசரி ").append(n(w.average)).append(".");
            if (goal > 0) sb.append(" ").append(n(goal)).append(" இலக்கை ").append(w.hit).append(" நாட்கள் எட்டினீர்கள்.");
            sb.append(" அதிகம் ").append(bestName).append(", ").append(n(w.best)).append(" அடிகள்.");
            if (w.days < 7) sb.append(" (").append(w.days).append(" நாட்களின் கணக்கு மட்டுமே உள்ளது.)");
            return sb.toString();
        }
        sb.append("In the last 7 days you walked about ").append(n(w.total)).append(" steps, around ").append(n(w.average)).append(" a day.");
        if (goal > 0) {
            sb.append(w.hit == 0 ? " You didn't reach your " + n(goal) + " goal on any day."
                    : " You reached your " + n(goal) + " goal on " + (w.hit == 1 ? "1 day." : w.hit + " days."));
        }
        sb.append(" Your best was ").append(bestName).append(", with ").append(n(w.best)).append(" steps.");
        if (w.days < 7) sb.append(" I only have counts for ").append(w.days).append(w.days == 1 ? " day." : " of those days.");
        return sb.toString();
    }
}
