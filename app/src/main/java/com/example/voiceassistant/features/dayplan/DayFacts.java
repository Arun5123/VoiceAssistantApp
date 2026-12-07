package com.example.voiceassistant.features.dayplan;

import java.util.ArrayList;
import java.util.List;

/** Everything the planner knows about the day, gathered by {@link DayData} (or built by hand in tests). */
public final class DayFacts {
    /** Dated today: calendar events, reminders, medicine doses, tasks due, bills due, birthdays. */
    public final List<Slot> today = new ArrayList<>();
    /** Dated tomorrow. */
    public final List<Slot> tomorrow = new ArrayList<>();
    /** Open tasks without a date (urgent first), and anything else with no time. */
    public final List<Slot> anytime = new ArrayList<>();
    public int tasksDoneToday;
    public boolean wroteDiaryToday;
    /** One spoken weather sentence in the reply language, or null. */
    public String weatherEn, weatherTa;
    /** What could not be read ("calendar", "messages"), spoken once so a quiet day is not mistaken for an empty one. */
    public final List<String> unavailable = new ArrayList<>();
}
