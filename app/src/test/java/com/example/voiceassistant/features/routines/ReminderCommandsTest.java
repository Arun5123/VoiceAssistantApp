package com.example.voiceassistant.features.routines;

import static com.example.voiceassistant.features.routines.RecurrenceParserTest.IST;
import static com.example.voiceassistant.features.routines.RecurrenceParserTest.NOW;
import static com.example.voiceassistant.features.routines.RecurrenceParserTest.at;
import static com.example.voiceassistant.features.routines.ReminderCommands.Action;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class ReminderCommandsTest {
    private static ReminderCommands.Item routine(int id, String text, Recurrence r) {
        return new ReminderCommands.Item(true, id, text, r.hour, r.minute, r.first(NOW, IST), r.describe(), r.describeTamil());
    }

    private static ReminderCommands.Item once(int id, String text, long at) {
        Calendar c = Calendar.getInstance(IST);
        c.setTimeInMillis(at);
        return new ReminderCommands.Item(false, id, text, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), at,
                ReminderCommands.oneTimeWhen(at, NOW, IST, false), ReminderCommands.oneTimeWhen(at, NOW, IST, true));
    }

    private final List<ReminderCommands.Item> items = Arrays.asList(
            routine(1, "take my bp tablet", Recurrence.daily(8, 0)),
            routine(2, "pay rent", Recurrence.monthly(5, 9, 0)),
            once(3, "call ravi", at(2026, Calendar.OCTOBER, 30, 18, 0)),
            routine(4, "take my sugar tablets", Recurrence.daily(21, 0)));

    @Test
    public void classify() {
        assertEquals(Action.LIST, ReminderCommands.classify("what are my reminders"));
        assertEquals(Action.LIST, ReminderCommands.classify("list my reminders"));
        assertEquals(Action.LIST, ReminderCommands.classify("do i have any reminders"));
        assertEquals(Action.LIST, ReminderCommands.classify("show reminders"));
        assertEquals(Action.LIST, ReminderCommands.classify("my reminders"));
        assertEquals(Action.CANCEL, ReminderCommands.classify("cancel the bp tablet reminder"));
        assertEquals(Action.CANCEL, ReminderCommands.classify("stop reminding me to stand up"));
        assertEquals(Action.CANCEL, ReminderCommands.classify("delete the reminder for rent"));
        assertEquals(Action.CANCEL, ReminderCommands.classify("cancel my reminder"));
        assertEquals(Action.CANCEL_ALL, ReminderCommands.classify("delete all reminders"));
        assertEquals(Action.CANCEL_ALL, ReminderCommands.classify("cancel all my reminders"));
        assertEquals(Action.CANCEL_ALL, ReminderCommands.classify("clear my reminders"));
        assertEquals(Action.HOURLY_ON, ReminderCommands.classify("announce the time every hour"));
        assertEquals(Action.HOURLY_ON, ReminderCommands.classify("tell me the time every hour"));
        assertEquals(Action.HOURLY_ON, ReminderCommands.classify("turn on hourly time announcements"));
        assertEquals(Action.HOURLY_OFF, ReminderCommands.classify("stop hourly announcements"));
        assertEquals(Action.HOURLY_OFF, ReminderCommands.classify("stop announcing the time every hour"));
        assertEquals(Action.HOURLY_OFF, ReminderCommands.classify("turn off the hourly chime"));
        // Not ours.
        assertEquals(Action.NONE, ReminderCommands.classify("remind me to call ravi at 6 pm"));
        assertEquals(Action.NONE, ReminderCommands.classify("set a reminder"));
        assertEquals(Action.NONE, ReminderCommands.classify("reminder"));
        assertEquals(Action.NONE, ReminderCommands.classify("what is the meaning of reminder"));
        assertEquals(Action.NONE, ReminderCommands.classify("how do you spell reminders"));
        assertEquals(Action.NONE, ReminderCommands.classify("translate reminder to tamil"));
        assertEquals(Action.NONE, ReminderCommands.classify("remind me every hour to drink water"));
        assertEquals(Action.NONE, ReminderCommands.classify("remind me every day at 8 am to take my tablet"));
        assertEquals(Action.NONE, ReminderCommands.classify("what time is it"));
        assertEquals(Action.NONE, ReminderCommands.classify("delete all notes"));
        assertEquals(Action.NONE, ReminderCommands.classify("stop"));
        // Review fixes: setting a reminder about clearing/cancelling is not a cancel; plain "stop announcements" is not ours.
        assertEquals(Action.NONE, ReminderCommands.classify("set a reminder to clear the table"));
        assertEquals(Action.NONE, ReminderCommands.classify("set a monthly reminder to cancel netflix"));
        assertEquals(Action.CANCEL, ReminderCommands.classify("cancel the reminder i set for rent"));
        assertEquals(Action.NONE, ReminderCommands.classify("stop announcements"));
        assertEquals(Action.HOURLY_OFF, ReminderCommands.classify("stop the time announcements"));
    }

    @Test
    public void cancelQuery() {
        assertEquals("bp tablet", ReminderCommands.cancelQuery("cancel the bp tablet reminder"));
        assertEquals("stand up", ReminderCommands.cancelQuery("stop reminding me to stand up"));
        assertEquals("rent", ReminderCommands.cancelQuery("delete the reminder for rent"));
        assertEquals("", ReminderCommands.cancelQuery("cancel my reminder"));
        assertEquals("6 pm", ReminderCommands.cancelQuery("cancel the 6 pm reminder"));
    }

    @Test
    public void matching() {
        List<ReminderCommands.Item> m = ReminderCommands.match(items, "bp tablet");
        assertEquals(1, m.size());
        assertEquals(1, m.get(0).id);
        // "tablet" alone matches both tablet reminders (stem match on "tablets").
        assertEquals(2, ReminderCommands.match(items, "tablet").size());
        assertEquals(2, ReminderCommands.match(items, "rent").get(0).id);
        assertEquals(3, ReminderCommands.match(items, "6 pm").get(0).id);
        assertEquals(1, ReminderCommands.match(items, "6 pm").size());
        assertTrue(ReminderCommands.match(items, "gym").isEmpty());
        assertEquals(4, ReminderCommands.match(items, "").size());
    }

    @Test
    public void choice() {
        assertEquals(0, ReminderCommands.choice("the first one", 3));
        assertEquals(1, ReminderCommands.choice("second", 3));
        assertEquals(1, ReminderCommands.choice("number two", 3));
        assertEquals(2, ReminderCommands.choice("3", 3));
        assertEquals(2, ReminderCommands.choice("the last one", 3));
        assertEquals(-2, ReminderCommands.choice("both of them", 2));
        assertEquals(-1, ReminderCommands.choice("the sugar one", 3));
    }

    @Test
    public void yesNoForDeletes() {
        assertTrue(ReminderCommands.isDeleteYes("yes cancel it"));
        assertTrue(ReminderCommands.isDeleteYes("ok"));
        assertTrue(ReminderCommands.isDeleteYes("delete them"));
        assertFalse(ReminderCommands.isDeleteYes("no keep it"));
        assertFalse(ReminderCommands.isDeleteYes("don't cancel"));
        assertTrue(ReminderCommands.isDeleteNo("no"));
        assertTrue(ReminderCommands.isDeleteNo("leave it"));
        assertFalse(ReminderCommands.isDeleteNo("yes"));
    }

    @Test
    public void listSpeech() {
        List<ReminderCommands.Item> sorted = ReminderCommands.sorted(items);
        assertEquals(3, sorted.get(0).id);   // today 6 PM comes first
        String s = ReminderCommands.listSpeech(sorted, true, false, null);
        assertTrue(s, s.startsWith("You have 4 reminders. Call ravi, today at 6 PM. Take your sugar tablets, every day at 9 PM."));
        assertTrue(s, s.contains("Take your BP tablet, every day at 8 AM."));
        assertTrue(s, s.endsWith("Hourly time announcements are on."));
        assertEquals("You have no reminders.", ReminderCommands.listSpeech(Arrays.asList(), false, false, null));
    }

    @Test
    public void oneTimeWhen() {
        assertEquals("today at 6 PM", ReminderCommands.oneTimeWhen(at(2026, Calendar.OCTOBER, 30, 18, 0), NOW, IST, false));
        assertEquals("tomorrow at 7:30 AM", ReminderCommands.oneTimeWhen(at(2026, Calendar.OCTOBER, 31, 7, 30), NOW, IST, false));
        assertEquals("on 3 November at 9 AM", ReminderCommands.oneTimeWhen(at(2026, Calendar.NOVEMBER, 3, 9, 0), NOW, IST, false));
        assertEquals("நாளை காலை 7:30 மணிக்கு", ReminderCommands.oneTimeWhen(at(2026, Calendar.OCTOBER, 31, 7, 30), NOW, IST, true));
    }

    @Test
    public void hourly() {
        assertEquals(at(2026, Calendar.OCTOBER, 30, 11, 0), ReminderCommands.nextAnnouncement(NOW, IST));
        assertEquals(at(2026, Calendar.OCTOBER, 31, 7, 0),
                ReminderCommands.nextAnnouncement(at(2026, Calendar.OCTOBER, 30, 22, 0), IST));
        assertEquals(at(2026, Calendar.OCTOBER, 30, 7, 0),
                ReminderCommands.nextAnnouncement(at(2026, Calendar.OCTOBER, 30, 2, 0), IST));
        assertEquals(15, ReminderCommands.announcedHour(at(2026, Calendar.OCTOBER, 30, 15, 0) + 40_000, IST));
        assertEquals(15, ReminderCommands.announcedHour(at(2026, Calendar.OCTOBER, 30, 14, 59) + 30_000, IST));
        assertEquals("It's 3 PM.", ReminderCommands.hourlySpeech(15, false));
        assertEquals("It's 7 AM.", ReminderCommands.hourlySpeech(7, false));
        assertEquals("It's 12 noon.", ReminderCommands.hourlySpeech(12, false));
        assertEquals("இப்போது மதியம் 3 மணி.", ReminderCommands.hourlySpeech(15, true));
        assertFalse(ReminderCommands.isAnnouncedHour(23));
        assertTrue(ReminderCommands.isAnnouncedHour(22));
    }

    @Test
    public void cancelNamingAnOwnReminderIsThatReminder() {
        java.util.List<ReminderCommands.Item> items = java.util.Arrays.asList(
                new ReminderCommands.Item(false, 1, "drink water", 12, 5, 0L, "today at 12:05 PM", ""),
                new ReminderCommands.Item(true, 2, "take my BP tablet", 8, 0, 0L, "every day at 8 AM", ""));
        assertTrue(ReminderCommands.cancelsOneOf("cancel the reminder to drink water", items));
        assertTrue(ReminderCommands.cancelsOneOf("delete the bp tablet reminder", items));
        // No such reminder saved: the water-reminder feature keeps the command.
        assertFalse(ReminderCommands.cancelsOneOf("cancel the reminder to drink water", items.subList(1, 2)));
        assertFalse(ReminderCommands.cancelsOneOf("stop water reminders", new java.util.ArrayList<>()));
        assertFalse(ReminderCommands.cancelsOneOf("remind me to drink water", items));
        assertFalse(ReminderCommands.cancelsOneOf("cancel all reminders", items));
    }
}
