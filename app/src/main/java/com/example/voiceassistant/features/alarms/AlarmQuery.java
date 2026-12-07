package com.example.voiceassistant.features.alarms;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * BUG-34: "what alarms do I have", "when is my next alarm". Pure: the phrase test and the sentence about the next alarm.
 * Android lets an app read only the NEXT alarm (AlarmManager.getNextAlarmClock), never the list of another app's alarms.
 */
final class AlarmQuery {
    private AlarmQuery() {}

    private static final int F = Pattern.CASE_INSENSITIVE;
    private static final Pattern ASK = Pattern.compile("^(?:please )?(?:"
            + "(?:what|which) alarms? (?:do i have|have i (?:set|got)|are (?:set|there|on)|did i (?:set|make))(?: set| on| for (?:tomorrow|today|the morning))?"
            + "|do i have any alarms?(?: set| on| for (?:tomorrow|today|the morning))?"
            + "|(?:are there|any) alarms? (?:set|on)(?: for (?:tomorrow|today|the morning))?"
            + "|(?:what(?:'s| is)|when(?:'s| is)) my next alarm"
            + "|(?:what|when) is the next alarm(?: set)?"
            + "|(?:list|tell me|read out|read) (?:all )?my alarms?"
            + "|how many alarms (?:do i have|have i set|are set)"
            + ")(?: please)?$", F);

    static boolean matches(String command) {
        return command != null && ASK.matcher(command.trim()).matches();
    }

    /** The next alarm in a sentence ("Your next alarm is at 6:00 AM tomorrow."), or the honest line when none is set. */
    static String sentence(long triggerMillis, long now, boolean tamil) {
        if (triggerMillis <= 0) {
            return tamil ? "எந்த அலாரமும் வைக்கப்படவில்லை என்று காண்கிறேன்."
                    : "I can't see any alarm set.";
        }
        Calendar at = Calendar.getInstance();
        at.setTimeInMillis(triggerMillis);
        Calendar today = Calendar.getInstance();
        today.setTimeInMillis(now);
        String time = new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(at.getTime());
        int days = dayDiff(today, at);
        String day;
        if (days <= 0) day = tamil ? "இன்று" : "today";
        else if (days == 1) day = tamil ? "நாளை" : "tomorrow";
        else day = new SimpleDateFormat("EEEE", Locale.ENGLISH).format(at.getTime());
        return tamil ? "உங்கள் அடுத்த அலாரம் " + day + " " + time + " மணிக்கு."
                : "Your next alarm is at " + time + " " + day + ".";
    }

    private static int dayDiff(Calendar from, Calendar to) {
        Calendar a = (Calendar) from.clone();
        Calendar b = (Calendar) to.clone();
        for (Calendar x : new Calendar[]{a, b}) {
            x.set(Calendar.HOUR_OF_DAY, 12);
            x.set(Calendar.MINUTE, 0);
            x.set(Calendar.SECOND, 0);
            x.set(Calendar.MILLISECOND, 0);
        }
        return (int) Math.round((b.getTimeInMillis() - a.getTimeInMillis()) / 86400000.0);
    }

    static String limit(boolean tamil) {
        return tamil ? " மற்ற அலாரங்களின் பட்டியலை Android என்னைப் படிக்க விடாது. கடிகார ஆப்பைத் திறக்கட்டுமா?"
                : " Android doesn't let me read the full list. Shall I open your alarms?";
    }
}
