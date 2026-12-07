package com.example.voiceassistant.features.routines;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * When a recurring reminder repeats: daily, on some weekdays, monthly on a date, or every N minutes
 * inside the 8 AM - 10 PM window. Pure Java so the date maths is unit-tested.
 */
public final class Recurrence {
    public enum Kind { DAILY, WEEKLY, MONTHLY, INTERVAL }

    /** Interval reminders only ring between these hours (inclusive of 22:00 itself). */
    public static final int WINDOW_START_HOUR = 8;
    public static final int WINDOW_END_HOUR = 22;
    public static final int MIN_INTERVAL_MINUTES = 15;
    public static final int MAX_INTERVAL_MINUTES = 12 * 60;

    /** Bit (dayOfWeek - 1) per Calendar.SUNDAY..SATURDAY. */
    public static final int MON_TO_FRI = bit(Calendar.MONDAY) | bit(Calendar.TUESDAY)
            | bit(Calendar.WEDNESDAY) | bit(Calendar.THURSDAY) | bit(Calendar.FRIDAY);
    public static final int WEEKEND = bit(Calendar.SATURDAY) | bit(Calendar.SUNDAY);
    public static final int ALL_DAYS = MON_TO_FRI | WEEKEND;

    public final Kind kind;
    /** WEEKLY: days bit mask. */
    public final int days;
    /** MONTHLY: 1-31 (short months use their last day). */
    public final int dayOfMonth;
    /** INTERVAL: minutes between reminders. */
    public final int intervalMinutes;
    /** Clock time; -1 when not given (INTERVAL: then it starts from now). */
    public final int hour;
    public final int minute;

    private Recurrence(Kind kind, int days, int dayOfMonth, int intervalMinutes, int hour, int minute) {
        this.kind = kind;
        this.days = days;
        this.dayOfMonth = dayOfMonth;
        this.intervalMinutes = intervalMinutes;
        this.hour = hour;
        this.minute = minute;
    }

    public static Recurrence daily(int hour, int minute) {
        return new Recurrence(Kind.DAILY, 0, 0, 0, hour, minute);
    }

    public static Recurrence weekly(int days, int hour, int minute) {
        if (days == ALL_DAYS) return daily(hour, minute);
        return new Recurrence(Kind.WEEKLY, days, 0, 0, hour, minute);
    }

    public static Recurrence monthly(int dayOfMonth, int hour, int minute) {
        return new Recurrence(Kind.MONTHLY, 0, dayOfMonth, 0, hour, minute);
    }

    /** Every {@code minutes}, starting at hour:minute when given (else from now). */
    public static Recurrence interval(int minutes, int hour, int minute) {
        return new Recurrence(Kind.INTERVAL, 0, 0, minutes, hour, minute);
    }

    public static int bit(int calendarDayOfWeek) {
        return 1 << (calendarDayOfWeek - 1);
    }

    public boolean hasTime() {
        return hour >= 0;
    }

    public Recurrence withTime(int h, int m) {
        return new Recurrence(kind, days, dayOfMonth, intervalMinutes, h, m);
    }

    // ------------------------------------------------------------------ scheduling

    /** First ring strictly after {@code now}. */
    public long first(long now, TimeZone tz) {
        if (kind == Kind.INTERVAL) {
            if (hasTime()) {
                // "every 2 hours from 9 am": start at the next 9 AM, or continue today's series.
                Calendar c = at(now, tz, hour, minute);
                if (c.getTimeInMillis() > now) return c.getTimeInMillis();
                return nextAfter(c.getTimeInMillis(), now, tz);
            }
            return inWindow(now + intervalMinutes * 60_000L, tz, windowStart());
        }
        return nextAfter(now, now, tz);
    }

    /**
     * The ring after {@code previous} that is later than {@code now}. Calendar kinds ignore
     * {@code previous}; interval reminders count from it so "every 3 hours" stays evenly spaced.
     */
    public long nextAfter(long previous, long now, TimeZone tz) {
        switch (kind) {
            case DAILY: {
                Calendar c = at(now, tz, hour, minute);
                if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 1);
                return c.getTimeInMillis();
            }
            case WEEKLY: {
                Calendar c = at(now, tz, hour, minute);
                for (int i = 0; i < 8; i++) {
                    if (c.getTimeInMillis() > now && (days & bit(c.get(Calendar.DAY_OF_WEEK))) != 0) {
                        return c.getTimeInMillis();
                    }
                    c.add(Calendar.DAY_OF_MONTH, 1);
                }
                return -1;
            }
            case MONTHLY: {
                for (int i = 0; i < 14; i++) {
                    Calendar c = Calendar.getInstance(tz);
                    c.setTimeInMillis(now);
                    c.set(Calendar.DAY_OF_MONTH, 1);
                    c.add(Calendar.MONTH, i);
                    c.set(Calendar.DAY_OF_MONTH, Math.min(dayOfMonth, c.getActualMaximum(Calendar.DAY_OF_MONTH)));
                    c.set(Calendar.HOUR_OF_DAY, hour);
                    c.set(Calendar.MINUTE, minute);
                    c.set(Calendar.SECOND, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    if (c.getTimeInMillis() > now) return c.getTimeInMillis();
                }
                return -1;
            }
            default: {
                long step = intervalMinutes * 60_000L;
                // After a long gap (phone off for days) start a fresh series instead of looping.
                long t = now - previous > 24 * 3_600_000L ? now : previous;
                long next = inWindow(t + step, tz, windowStart());
                while (next <= now) next = inWindow(next + step, tz, windowStart());
                return next;
            }
        }
    }

    /** Interval series restart each morning at 8 AM, or at the spoken start time ("from 9 am"). */
    private int windowStart() {
        return hasTime() ? hour * 60 + minute : WINDOW_START_HOUR * 60;
    }

    /** Moves a time outside start-22:00 to the next day's start. */
    static long inWindow(long t, TimeZone tz, int startMinutes) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(t);
        int minutes = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (minutes >= startMinutes && minutes <= WINDOW_END_HOUR * 60) return t;
        Calendar start = at(t, tz, startMinutes / 60, startMinutes % 60);
        if (minutes >= startMinutes) start.add(Calendar.DAY_OF_MONTH, 1);
        return start.getTimeInMillis();
    }

    private static Calendar at(long day, TimeZone tz, int h, int m) {
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(day);
        c.set(Calendar.HOUR_OF_DAY, Math.max(h, 0));
        c.set(Calendar.MINUTE, Math.max(m, 0));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    // ------------------------------------------------------------------ storage

    public String encode() {
        return kind.name() + ";" + days + ";" + dayOfMonth + ";" + intervalMinutes + ";" + hour + ";" + minute;
    }

    /** Null when the text is not a valid encoding. */
    public static Recurrence decode(String s) {
        if (s == null) return null;
        String[] p = s.split(";");
        if (p.length != 6) return null;
        try {
            return new Recurrence(Kind.valueOf(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                    Integer.parseInt(p[3]), Integer.parseInt(p[4]), Integer.parseInt(p[5]));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ speech

    private static final String[] DAY_EN = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private static final String[] DAY_TA = {"ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி"};

    /** "every day at 8 AM", "every Monday and Thursday at 9 AM", "every 3 hours between 8 AM and 10 PM". */
    public String describe() {
        String time = hasTime() ? " at " + timeEn(hour, minute) : "";
        switch (kind) {
            case DAILY:
                return "every day" + time;
            case WEEKLY:
                if (days == MON_TO_FRI) return "every weekday" + time;
                if (days == WEEKEND) return "every Saturday and Sunday" + time;
                return "every " + join(dayNames(DAY_EN), " and ") + time;
            case MONTHLY:
                return "on the " + ordinal(dayOfMonth) + " of every month" + time;
            default:
                String every = intervalEn(intervalMinutes);
                if (hasTime()) return every + " from " + timeEn(hour, minute) + " until 10 PM";
                return every + " between 8 AM and 10 PM";
        }
    }

    /** Tamil form of {@link #describe()}. */
    public String describeTamil() {
        String time = hasTime() ? " " + timeTa(hour, minute) + "க்கு" : "";
        switch (kind) {
            case DAILY:
                return "தினமும்" + time;
            case WEEKLY:
                if (days == MON_TO_FRI) return "திங்கள் முதல் வெள்ளி வரை தினமும்" + time;
                return "ஒவ்வொரு " + join(dayNames(DAY_TA), ", ") + " கிழமையும்" + time;
            case MONTHLY:
                return "ஒவ்வொரு மாதமும் " + dayOfMonth + "ஆம் தேதி" + time;
            default:
                String every = intervalMinutes % 60 == 0
                        ? (intervalMinutes == 60 ? "ஒவ்வொரு மணி நேரமும்" : "ஒவ்வொரு " + intervalMinutes / 60 + " மணி நேரத்திற்கும்")
                        : "ஒவ்வொரு " + intervalMinutes + " நிமிடத்திற்கும்";
                String from = hasTime() ? timeTa(hour, minute) : "காலை 8 மணி";
                return from + " முதல் இரவு 10 மணி வரை " + every;
        }
    }

    private String[] dayNames(String[] names) {
        java.util.List<String> out = new java.util.ArrayList<>();
        // Week order Monday..Sunday reads naturally.
        int[] order = {Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
                Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY};
        for (int d : order) if ((days & bit(d)) != 0) out.add(names[d - 1]);
        return out.toArray(new String[0]);
    }

    private static String join(String[] parts, String last) {
        if (parts.length <= 1) return parts.length == 0 ? "" : parts[0];
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(i == parts.length - 1 ? last : ", ");
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    static String intervalEn(int minutes) {
        if (minutes == 60) return "every hour";
        if (minutes == 30) return "every half an hour";
        if (minutes % 60 == 0) return "every " + minutes / 60 + " hours";
        if (minutes > 60) return "every " + minutes / 60 + " hours " + minutes % 60 + " minutes";
        return "every " + minutes + " minutes";
    }

    /** "8 AM", "7:30 PM", "12 PM". */
    public static String timeEn(int h, int m) {
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return h12 + (m > 0 ? String.format(java.util.Locale.ROOT, ":%02d", m) : "") + (h < 12 ? " AM" : " PM");
    }

    /** "காலை 8 மணி", "மாலை 7:30 மணி". */
    public static String timeTa(int h, int m) {
        String part = h >= 4 && h < 12 ? "காலை" : h >= 12 && h < 16 ? "மதியம்" : h >= 16 && h < 19 ? "மாலை" : "இரவு";
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return part + " " + h12 + (m > 0 ? String.format(java.util.Locale.ROOT, ":%02d", m) : "") + " மணி";
    }

    public static String ordinal(int n) {
        if (n % 100 >= 11 && n % 100 <= 13) return n + "th";
        switch (n % 10) {
            case 1: return n + "st";
            case 2: return n + "nd";
            case 3: return n + "rd";
            default: return n + "th";
        }
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Recurrence && ((Recurrence) o).encode().equals(encode());
    }

    @Override
    public int hashCode() {
        return encode().hashCode();
    }

    @Override
    public String toString() {
        return encode();
    }
}
