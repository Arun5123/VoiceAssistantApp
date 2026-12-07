package com.example.voiceassistant.features.routines;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Exactly one of the three features claims each phrase; others are left to built-ins / other features. */
public class RoutineFeaturesMatchTest {
    private final RecurringReminderFeature recurring = new RecurringReminderFeature();
    private final ReminderListFeature list = new ReminderListFeature();
    private final HourlyTimeFeature hourly = new HourlyTimeFeature();

    private String who(String command) {
        StringBuilder sb = new StringBuilder();
        if (recurring.matches(command)) sb.append("recurring");
        if (list.matches(command)) sb.append("list");
        if (hourly.matches(command)) sb.append("hourly");
        return sb.length() == 0 ? "none" : sb.toString();
    }

    @Test
    public void routing() {
        assertEquals("recurring", who("remind me to take my bp tablet every day at 8 am"));
        assertEquals("recurring", who("every monday at 9 am remind me to submit the report"));
        assertEquals("recurring", who("remind me every month on the 5th to pay rent"));
        assertEquals("recurring", who("remind me every weekday at 7 pm to call home"));
        assertEquals("recurring", who("remind me every 3 hours to stand up"));
        assertEquals("recurring", who("remind me every day at 6 pm to water the plants"));
        assertEquals("list", who("what are my reminders"));
        assertEquals("list", who("list my reminders"));
        assertEquals("list", who("cancel the bp tablet reminder"));
        assertEquals("list", who("delete all reminders"));
        assertEquals("list", who("cancel my daily reminder"));
        assertEquals("hourly", who("announce the time every hour"));
        assertEquals("hourly", who("stop hourly announcements"));
        // Left to the built-in reminder, the water feature, or the time/stop commands.
        assertEquals("none", who("remind me to call ravi at 6 pm"));
        assertEquals("none", who("remind me every hour to drink water"));
        assertEquals("none", who("remind me to drink water every 2 hours"));
        assertEquals("none", who("set a reminder"));
        assertEquals("none", who("what time is it"));
        assertEquals("none", who("stop"));
        assertEquals("recurring", who("set a daily reminder at 9 pm to clear the table"));
        assertEquals("none", who("stop announcements"));
        assertEquals("none", who("what is a weekly magazine"));
    }
}
