package com.example.voiceassistant.assist;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;
import com.example.voiceassistant.utils.TimeParser;

import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * "Add a meeting with Ravi tomorrow at 3 pm to my calendar", "Mark on the calendar on 18
 * December, I have a doctor appointment" (asks the time, or all day), "What's on my calendar today?"
 */
public final class CalendarFlow {
    private static final Pattern CALENDAR = TextMatcher.keywords("calendar", "schedule", "appointment", "meeting",
            "event", "agenda", "காலெண்டர்", "நிகழ்வு", "சந்திப்பு", "அட்டவணை");
    private static final Pattern QUERY = TextMatcher.keywords("what's on", "whats on", "what is on", "my schedule",
            "my calendar", "my agenda", "any meetings", "do i have", "என்ன நிகழ்வு", "நிகழ்வுகள்");
    private static final Pattern ADD = TextMatcher.keywords("add", "schedule", "create", "set up", "book", "put",
            "mark", "note", "save", "block", "fix", "i have", "i've got", "i have got", "there is", "சேர்", "வை",
            "உருவாக்கு", "குறி", "குறித்து");
    private static final Pattern ALL_DAY = TextMatcher.keywords("all day", "whole day", "full day", "no time",
            "any time", "நாள் முழுவதும்", "முழு நாள்");
    private static final String[] TITLE_FILLERS = {"add", "schedule", "create", "set", "up", "book", "put", "mark",
            "note", "save", "block", "fix", "i", "i've", "have", "got", "there", "is", "that", "a", "an", "the", "to",
            "my", "calendar", "in", "on", "at", "for", "event", "please", "down", "it", "சேர்", "காலெண்டரில்", "வை",
            "குறி", "குறித்து"};

    private CalendarFlow() {}

    public static boolean matches(String command) {
        return TextMatcher.contains(command, CALENDAR);
    }

    public static void handle(Conversation c, String command) {
        if (!CalendarHelper.hasPermission(c.context())) {
            c.reply(c.t("காலெண்டர் அனுமதி இல்லை. ஆப்பைத் திறந்து அனுமதி கொடுங்கள்.",
                    "I don't have permission to use your calendar yet. Please allow it in the app."));
            return;
        }
        if (TextMatcher.contains(command, QUERY) || !TextMatcher.contains(command, ADD)) {
            listDay(c, command);
        } else {
            add(c, command);
        }
    }

    private static void listDay(Conversation c, String command) {
        long now = System.currentTimeMillis();
        long day = DateParser.parseDay(command, now);
        long from = DateParser.midnight(day >= 0 ? day : now);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(from);
        end.add(Calendar.DAY_OF_MONTH, 1);
        long to = end.getTimeInMillis();
        String dayName = daysFromToday(from, now) == 0 ? c.t("இன்று", "today") : describeDay(c, from);
        android.content.Context ctx = c.context().getApplicationContext();
        // The calendar provider is a database: read it off the main thread.
        new Thread(() -> {
            List<CalendarHelper.Event> events = CalendarHelper.events(ctx, from, to);
            MainThread.get().post(() -> speakDay(c, dayName, events));
        }, "calendar-day").start();
    }

    private static void speakDay(Conversation c, String dayName, List<CalendarHelper.Event> events) {
        if (events.isEmpty()) {
            c.reply(c.t(dayName + " காலெண்டரில் எதுவும் இல்லை.", "Your calendar is clear " + dayName + "."));
            return;
        }
        StringBuilder sb = new StringBuilder(c.t(dayName + " " + events.size() + " நிகழ்வுகள். ",
                "You have " + events.size() + " event" + (events.size() == 1 ? "" : "s") + " " + dayName + ". "));
        for (CalendarHelper.Event e : events.subList(0, Math.min(6, events.size()))) {
            sb.append(e.allDay ? c.t("நாள் முழுவதும்", "All day") : time(e.start)).append(", ").append(e.title).append(". ");
        }
        if (events.size() > 6) sb.append(c.t("இன்னும் " + (events.size() - 6) + " உள்ளன.", "And " + (events.size() - 6) + " more."));
        c.reply(sb.toString().trim());
    }

    private static void add(Conversation c, String command) {
        long now = System.currentTimeMillis();
        long start = DateParser.parseDateTime(command, now);
        long day = DateParser.parseDay(command, now);
        String title = TextMatcher.stripWords(DateParser.stripDateWords(TimeParser.stripTimePhrases(command)), TITLE_FILLERS);
        final String finalTitle = title.isEmpty() ? c.t("நிகழ்வு", "Event") : capitalize(title);
        if (start >= 0) {
            confirm(c, finalTitle, start, false);
        } else if (day >= 0) {
            askTime(c, finalTitle, day, DateParser.namesWeekday(command));
        } else {
            c.ask(c.t("எந்த நாள், எந்த நேரம்?", "Sure. What day and time?"), reply -> {
                long when = DateParser.parseDateTime(reply, System.currentTimeMillis());
                long onDay = DateParser.parseDay(reply, System.currentTimeMillis());
                if (when >= 0) {
                    confirm(c, finalTitle, when, false);
                } else if (onDay >= 0) {
                    askTime(c, finalTitle, onDay, DateParser.namesWeekday(reply));
                } else if (c.isNo(reply)) {
                    c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, I didn't add it."));
                } else {
                    return false; // not a date: something else they asked for
                }
                return true;
            });
        }
    }

    /** The day is known ("on 18 December"): asks the time, or "all day". */
    private static void askTime(Conversation c, String title, long day, boolean weekdayNamed) {
        c.ask(c.t(describeDay(c, day) + " எத்தனை மணிக்கு? அல்லது 'நாள் முழுவதும்' என்று சொல்லுங்கள்.",
                "What time on " + describeDay(c, day) + "? Or say all day.").replace("on today", "today")
                .replace("on tomorrow", "tomorrow"), reply -> {
            if (TextMatcher.contains(reply, ALL_DAY)) {
                confirm(c, title, day, true);
                return true;
            }
            // "at 3" on a named day is 3 PM, not 3 in the morning.
            long at = DateParser.atTimeOnDay(day, reply, weekdayNamed, System.currentTimeMillis());
            if (at < 0) {
                if (c.isNo(reply)) {
                    c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, I didn't add it."));
                    return true;
                }
                return false;
            }
            confirm(c, title, at, false);
            return true;
        });
    }

    private static void confirm(Conversation c, String title, long start, boolean allDay) {
        String when = allDay ? c.t(describeDay(c, start) + " நாள் முழுவதும்", describeDay(c, start) + ", all day")
                : c.t(describeDay(c, start) + " " + time(start), describeDay(c, start) + " at " + time(start));
        long now = System.currentTimeMillis();
        boolean past = allDay ? daysFromToday(start, now) < 0 : start < now;
        String note = past ? c.t("அந்த நேரம் ஏற்கனவே கடந்துவிட்டது. ", "Just so you know, that's already passed. ") : "";
        c.ask(note + c.t(when + " '" + title + "' காலெண்டரில் சேர்க்கட்டுமா?", "Shall I add \"" + title + "\" on " + when + " to your calendar?")
                .replace("on today", "today").replace("on tomorrow", "tomorrow"), reply -> {
            if (c.isYes(reply)) {
                android.content.Context ctx = c.context().getApplicationContext();
                new Thread(() -> {
                    boolean ok = allDay ? CalendarHelper.addAllDayEvent(ctx, title, start)
                            : CalendarHelper.addEvent(ctx, title, start);
                    MainThread.get().post(() -> c.reply(!ok ? c.t("மன்னிக்கவும், காலெண்டரில் சேர்க்க முடியவில்லை.", "Sorry, I couldn't add it to your calendar.")
                            : allDay ? c.t("காலெண்டரில் சேர்த்தேன், முந்தைய நாள் மாலை 6 மணிக்கு நினைவூட்டுவேன்.",
                                    "Done, it's on your calendar. I'll remind you at 6 PM the evening before.")
                            : c.t("காலெண்டரில் சேர்த்தேன், 15 நிமிடம் முன் நினைவூட்டுவேன்.", "Done, it's on your calendar. I'll remind you 15 minutes before.")));
                }, "calendar-add").start();
            } else if (c.isNo(reply)) {
                c.reply(c.t("சரி, சேர்க்கவில்லை.", "Okay, I didn't add it."));
            } else {
                return false;
            }
            return true;
        });
    }

    /** Whole calendar days from today to {@code millis} (local time; right across years and leap days). */
    static long daysFromToday(long millis, long nowMillis) {
        ZoneId zone = ZoneId.systemDefault();
        return ChronoUnit.DAYS.between(Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate(),
                Instant.ofEpochMilli(millis).atZone(zone).toLocalDate());
    }

    private static String describeDay(Conversation c, long millis) {
        return describeDay(c.tamil(), millis, System.currentTimeMillis());
    }

    /** "today", "tomorrow", "Friday 18 December", with the year when it is far off ("Monday 5 January 2027"). */
    static String describeDay(boolean tamil, long millis, long nowMillis) {
        long diff = daysFromToday(millis, nowMillis);
        if (diff == 0) return tamil ? "இன்று" : "today";
        if (diff == 1) return tamil ? "நாளை" : "tomorrow";
        LocalDate d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate today = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault()).toLocalDate();
        boolean withYear = d.getYear() != today.getYear() && Math.abs(diff) > 60;
        return new SimpleDateFormat(withYear ? "EEEE d MMMM yyyy" : "EEEE d MMMM",
                tamil ? new Locale("ta", "IN") : Locale.ENGLISH).format(new Date(millis));
    }

    private static String time(long millis) {
        return new SimpleDateFormat("h:mm a", Locale.ENGLISH).format(new Date(millis));
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
