package com.example.voiceassistant.features.devkit;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** The developer's working rhythm: work hours, break reminders, the morning task note, on-call dates, the day wrap-up. Pure Java. */
public final class Rhythm {
    private Rhythm() {}

    public static final int WORK_START_HOUR = 9;
    public static final int WORK_END_HOUR = 18;
    public static final LocalTime MORNING_TASKS = LocalTime.of(9, 15);
    public static final LocalTime ONCALL_START = LocalTime.of(9, 0);
    public static final LocalTime ONCALL_HANDOVER = LocalTime.of(9, 30);

    static boolean weekday(LocalDate d) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    static LocalDate nextWeekday(LocalDate d) {
        LocalDate n = d.plusDays(1);
        while (!weekday(n)) n = n.plusDays(1);
        return n;
    }

    static long millis(LocalDateTime t, ZoneId zone) {
        return t.atZone(zone).toInstant().toEpochMilli();
    }

    /** The next break reminder after {@code after}: {@code intervalMin} later, but only inside Monday to Friday 9 to 6. */
    public static long nextBreak(long after, int intervalMin, ZoneId zone) {
        int interval = Math.max(20, intervalMin);
        ZonedDateTime t = Instant.ofEpochMilli(after).atZone(zone).plusMinutes(interval);
        LocalDate d = t.toLocalDate();
        if (weekday(d) && !t.toLocalTime().isBefore(LocalTime.of(WORK_START_HOUR, 0)) && !t.toLocalTime().isAfter(LocalTime.of(WORK_END_HOUR, 0))) return t.toInstant().toEpochMilli();
        // before the start of a working day: that day's start plus one interval; otherwise the next working day's
        LocalDate day = weekday(d) && t.toLocalTime().isBefore(LocalTime.of(WORK_START_HOUR, 0)) ? d : nextWeekday(d);
        return millis(LocalDateTime.of(day, LocalTime.of(WORK_START_HOUR, 0)).plusMinutes(interval), zone);
    }

    /** Alternates a stretch and an eye rest. */
    public static Say breakSay(int index) {
        if (index % 2 == 0) {
            return new Say("Break time. Stand up, roll your shoulders and stretch your back for a minute.", "ஓய்வு நேரம். எழுந்து நின்று, தோள்களைச் சுழற்றி, முதுகை ஒரு நிமிடம் நீட்டுங்கள்.");
        }
        return new Say("Eye break. Look at something twenty feet away for twenty seconds, and drink some water.", "கண்களுக்கு ஓய்வு. இருபது அடி தூரத்தில் உள்ள ஒன்றை இருபது விநாடி பாருங்கள், கொஞ்சம் தண்ணீர் குடியுங்கள்.");
    }

    /** The next morning task note strictly after {@code after}: weekdays at 9:15. */
    public static long nextMorning(long after, ZoneId zone) {
        ZonedDateTime t = Instant.ofEpochMilli(after).atZone(zone);
        LocalDate d = t.toLocalDate();
        for (int i = 0; i < 8; i++) {
            LocalDate day = d.plusDays(i);
            if (!weekday(day)) continue;
            long at = millis(LocalDateTime.of(day, MORNING_TASKS), zone);
            if (at > after) return at;
        }
        return -1;
    }

    public static long onCallStart(LocalDate from, ZoneId zone) {
        return millis(LocalDateTime.of(from, ONCALL_START), zone);
    }

    public static long onCallHandover(LocalDate to, ZoneId zone) {
        return millis(LocalDateTime.of(to, ONCALL_HANDOVER), zone);
    }

    /** Everything that can wake the app, to pick the earliest from. Values are millis, -1 for none. */
    public static long earliest(long... times) {
        long best = -1;
        for (long t : times) if (t >= 0 && (best < 0 || t < best)) best = t;
        return best;
    }

    // ------------------------------------------------------------------ on call

    public static Say onCallSet(LocalDate from, LocalDate to, LocalDate today) {
        Say a = DevDates.say(from, today);
        Say b = DevDates.say(to, today);
        boolean started = !from.isAfter(today);
        String en = started ? "Noted: you're on call until " + b.en + ". I'll remind you about the handover that morning."
                : "Noted: you're on call from " + a.en + " until " + b.en + ". I'll remind you when it starts and about the handover.";
        String ta = started ? "குறித்துக்கொண்டேன்: " + b.ta + " வரை நீங்கள் on-call. அன்று காலை handover பற்றி நினைவூட்டுவேன்."
                : "குறித்துக்கொண்டேன்: " + a.ta + " முதல் " + b.ta + " வரை நீங்கள் on-call. தொடங்கும்போதும் handover-க்கும் நினைவூட்டுவேன்.";
        return new Say(en, ta);
    }

    public static Say onCallStatus(LocalDate from, LocalDate to, LocalDate today) {
        if (from == null || to == null || to.isBefore(today)) {
            return new Say("You're not on call. Say, for example, I'm on call this week.", "நீங்கள் on-call இல்லை. சொல்ல, எ.கா. \"I'm on call this week\".");
        }
        if (from.isAfter(today)) {
            Say a = DevDates.say(from, today);
            Say b = DevDates.say(to, today);
            return new Say("Your on-call starts " + a.en + " and ends " + b.en + ".", "உங்கள் on-call " + a.ta + " தொடங்கி " + b.ta + " முடிகிறது.");
        }
        long days = to.toEpochDay() - today.toEpochDay();
        Say b = DevDates.say(to, today);
        String en = days == 0 ? "You're on call today, and it ends today." : "You're on call until " + b.en + ", " + (days + 1) + " days including today.";
        String ta = days == 0 ? "இன்று நீங்கள் on-call, இன்றே முடிகிறது." : b.ta + " வரை நீங்கள் on-call, இன்று உட்பட " + (days + 1) + " நாட்கள்.";
        return new Say(en, ta);
    }

    // ------------------------------------------------------------------ end of the work day

    /** Wrap-up: what was logged today, what was finished, what is still open, tomorrow's first meeting. */
    public static Say endOfDay(List<WorkLog.Entry> today, List<String> doneToday, List<String> open, int openMore, String firstMeetingTomorrow, String firstMeetingTomorrowTa, int blockers) {
        List<String> en = new ArrayList<>();
        List<String> ta = new ArrayList<>();
        if (today.isEmpty() && doneToday.isEmpty()) {
            en.add("Nothing was logged today");
            ta.add("இன்று எதுவும் பதிவாகவில்லை");
        } else {
            List<String> t = new ArrayList<>();
            for (WorkLog.Entry e : today.subList(0, Math.min(4, today.size()))) t.add(e.text);
            int mins = 0;
            for (WorkLog.Entry e : today) mins += e.minutes;
            if (!t.isEmpty()) {
                en.add("Today you logged " + WorkLog.join(t, false) + (today.size() > 4 ? " and " + (today.size() - 4) + " more" : "") + (mins > 0 ? ", " + WorkLog.duration(mins).en + " in total" : ""));
                ta.add("இன்று பதிவு செய்தவை: " + WorkLog.join(t, true) + (today.size() > 4 ? " மேலும் " + (today.size() - 4) : "") + (mins > 0 ? ", மொத்தம் " + WorkLog.duration(mins).ta : ""));
            }
            if (!doneToday.isEmpty()) {
                en.add("You finished " + WorkLog.join(doneToday, false));
                ta.add("முடித்தவை: " + WorkLog.join(doneToday, true));
            }
        }
        if (open.isEmpty()) {
            en.add("No tasks are open");
            ta.add("திறந்த வேலைகள் இல்லை");
        } else {
            en.add("Still open: " + WorkLog.join(open, false) + (openMore > 0 ? " and " + openMore + " more" : "") + ". They carry over to tomorrow");
            ta.add("இன்னும் திறந்தவை: " + WorkLog.join(open, true) + (openMore > 0 ? " மேலும் " + openMore : "") + ". அவை நாளைக்குத் தொடரும்");
        }
        if (blockers > 0) {
            en.add(blockers + (blockers == 1 ? " blocker is" : " blockers are") + " still noted");
            ta.add(blockers + " தடைகள் இன்னும் குறிக்கப்பட்டுள்ளன");
        }
        if (firstMeetingTomorrow != null) {
            en.add("Tomorrow's first meeting is " + firstMeetingTomorrow);
            ta.add("நாளைய முதல் கூட்டம் " + (firstMeetingTomorrowTa == null ? firstMeetingTomorrow : firstMeetingTomorrowTa));
        }
        return new Say(String.join(". ", en) + ". Good work today.", String.join(". ", ta) + ". இன்று நன்றாகச் செய்தீர்கள்.");
    }

    public static Say breaksOn(int minutes) {
        return new Say("Okay, I'll nudge you every " + minutes + " minutes while you work, weekdays between 9 and 6, alternating a stretch and an eye break. Say stop break reminders to end it.",
                "சரி, வேலை நேரத்தில், வார நாட்களில் 9 முதல் 6 வரை, ஒவ்வொரு " + minutes + " நிமிடத்துக்கும் நினைவூட்டுவேன்; stretch, கண் ஓய்வு மாறி மாறி. நிறுத்த \"stop break reminders\" என்று சொல்லுங்கள்.");
    }
}
