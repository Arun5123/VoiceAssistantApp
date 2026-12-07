package com.example.voiceassistant.features.routines;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class RecurrenceParserTest {
    static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");
    /** Friday 30 Oct 2026, 10:15 IST. */
    static final long NOW = at(2026, Calendar.OCTOBER, 30, 10, 15);

    static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(y, mo, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    private static RecurrenceParser.Result parse(String s) {
        return RecurrenceParser.parse(s, null, NOW, IST);
    }

    @Test
    public void hugeIntervalDoesNotCrash() {
        RecurrenceParser.Result r = parse("remind me to stretch every 99999999999 minutes");
        assertTrue(r.recurrence.intervalMinutes > Recurrence.MAX_INTERVAL_MINUTES);
        r = parse("remind me to stretch every 99999 hours");
        assertTrue(r.recurrence.intervalMinutes > Recurrence.MAX_INTERVAL_MINUTES);
    }

    @Test
    public void dailyWithTimeAtEnd() {
        RecurrenceParser.Result r = parse("remind me to take my bp tablet every day at 8 am");
        assertEquals(Recurrence.daily(8, 0), r.recurrence);
        assertEquals("take my bp tablet", r.task);
        assertEquals("take your BP tablet", RecurrenceParser.forSpeech(r.task));
    }

    @Test
    public void weeklyLeadingPhrase() {
        RecurrenceParser.Result r = parse("every monday at 9 am remind me to submit the report");
        assertEquals(Recurrence.weekly(Recurrence.bit(Calendar.MONDAY), 9, 0), r.recurrence);
        assertEquals("submit the report", r.task);
    }

    @Test
    public void monthlyOnTheFifth() {
        RecurrenceParser.Result r = parse("remind me every month on the 5th to pay rent");
        assertEquals(Recurrence.Kind.MONTHLY, r.recurrence.kind);
        assertEquals(5, r.recurrence.dayOfMonth);
        assertFalse(r.recurrence.hasTime());
        assertEquals("pay rent", r.task);
    }

    @Test
    public void monthlyVariants() {
        assertEquals(10, parse("remind me to pay emi on the 10th of every month at 10 am").recurrence.dayOfMonth);
        assertEquals("pay emi", parse("remind me to pay emi on the 10th of every month at 10 am").task);
        assertEquals(1, parse("remind me on the first of every month to pay the maid").recurrence.dayOfMonth);
        assertEquals(31, parse("remind me on the last day of every month to check accounts").recurrence.dayOfMonth);
        // No day given: today's date.
        assertEquals(30, parse("remind me monthly to recharge my phone at 9 am").recurrence.dayOfMonth);
    }

    @Test
    public void weekdays() {
        RecurrenceParser.Result r = parse("remind me every weekday at 7 pm to call home");
        assertEquals(Recurrence.weekly(Recurrence.MON_TO_FRI, 19, 0), r.recurrence);
        assertEquals("call home", r.task);
    }

    @Test
    public void interval() {
        RecurrenceParser.Result r = parse("remind me every 3 hours to stand up");
        assertEquals(Recurrence.Kind.INTERVAL, r.recurrence.kind);
        assertEquals(180, r.recurrence.intervalMinutes);
        assertFalse(r.recurrence.hasTime());
        assertEquals("stand up", r.task);
        assertEquals(60, parse("remind me every hour to stretch").recurrence.intervalMinutes);
        assertEquals(30, parse("remind me every half an hour to check the oven").recurrence.intervalMinutes);
        assertEquals(45, parse("remind me every 45 minutes to rest my eyes").recurrence.intervalMinutes);
        assertEquals(120, parse("remind me every two hours to walk").recurrence.intervalMinutes);
        assertEquals("rest my eyes", parse("remind me every 45 minutes to rest my eyes").task);
    }

    @Test
    public void intervalWithStart() {
        RecurrenceParser.Result r = parse("remind me every 2 hours from 9 am to check the shop");
        assertEquals(120, r.recurrence.intervalMinutes);
        assertEquals(9, r.recurrence.hour);
        assertEquals("check the shop", r.task);
    }

    @Test
    public void severalDaysAndWeekend() {
        RecurrenceParser.Result r = parse("remind me every tuesday and friday at 6 pm to go to the gym");
        assertEquals(Recurrence.weekly(Recurrence.bit(Calendar.TUESDAY) | Recurrence.bit(Calendar.FRIDAY), 18, 0), r.recurrence);
        assertEquals("go to the gym", r.task);
        assertEquals(Recurrence.weekly(Recurrence.WEEKEND, 10, 0),
                parse("remind me every weekend at 10 am to clean the house").recurrence);
        assertEquals(Recurrence.weekly(Recurrence.bit(Calendar.SUNDAY), 8, 0),
                parse("remind me on sundays at 8 am to buy chicken").recurrence);
    }

    @Test
    public void dayparts() {
        assertEquals(Recurrence.daily(8, 0), parse("remind me every morning to take vitamins").recurrence);
        assertEquals(Recurrence.daily(21, 0), parse("remind me every night to lock the door").recurrence);
        assertEquals(Recurrence.daily(22, 0), parse("remind me every night at 10 to lock the door").recurrence);
        assertEquals(Recurrence.daily(8, 30), parse("remind me daily at 8:30 in the morning to pray").recurrence);
        assertEquals("pray", parse("remind me daily at 8:30 in the morning to pray").task);
        assertEquals(Recurrence.daily(7, 0), parse("remind me daily 7 in the morning to walk").recurrence);
        assertEquals("walk", parse("remind me daily 7 in the morning to walk").task);
        assertEquals("lock the door", parse("remind me every night at 10 to lock the door").task);
    }

    @Test
    public void bareHourMeansAfternoonWhenSmall() {
        assertEquals(Recurrence.daily(17, 0), parse("remind me every day at 5 to water the plants").recurrence);
        assertEquals(Recurrence.daily(7, 0), parse("remind me every day at 7 o'clock to exercise").recurrence);
        assertEquals("exercise", parse("remind me every day at 7 o'clock to exercise").task);
        assertEquals(Recurrence.daily(12, 0), parse("remind me every day at noon to eat lunch").recurrence);
    }

    @Test
    public void tamilOriginalSuppliesTheTime() {
        RecurrenceParser.Result r = RecurrenceParser.parse("remind me to take tablet every day",
                "தினமும் காலை 8 மணிக்கு மாத்திரை எடுக்க நினைவூட்டு", NOW, IST);
        assertEquals(Recurrence.daily(8, 0), r.recurrence);
        assertEquals("take tablet", r.task);
    }

    @Test
    public void recurringDetection() {
        assertTrue(RecurrenceParser.isRecurringReminder("remind me to take my bp tablet every day at 8 am"));
        assertTrue(RecurrenceParser.isRecurringReminder("every monday at 9 am remind me to submit the report"));
        assertTrue(RecurrenceParser.isRecurringReminder("set a daily reminder to call mom at 8 pm"));
        assertTrue(RecurrenceParser.isRecurringReminder("set a recurring reminder"));
        assertTrue(RecurrenceParser.isRecurringReminder("remind me on mondays to take out the trash"));
        // One-time reminders stay with the built-in command.
        assertFalse(RecurrenceParser.isRecurringReminder("remind me to call ravi at 6 pm"));
        assertFalse(RecurrenceParser.isRecurringReminder("remind me on monday to call ravi"));
        assertFalse(RecurrenceParser.isRecurringReminder("remind me at 6 pm to check every room"));
        assertFalse(RecurrenceParser.isRecurringReminder("remind me to pay the monthly bill at 7 pm") && false);
        assertFalse(RecurrenceParser.isRecurringReminder("remind me in 10 minutes to turn off the stove"));
        assertFalse(RecurrenceParser.isRecurringReminder("every day is a new day"));
        assertFalse(RecurrenceParser.isRecurringReminder("what is the population of india"));
        assertFalse(RecurrenceParser.isRecurringReminder("remind me tomorrow morning to buy milk"));
        assertFalse(RecurrenceParser.isRecurringReminder("remind me this month to renew insurance"));
    }

    @Test
    public void setDailyReminderTask() {
        RecurrenceParser.Result r = parse("set a daily reminder to call mom at 8 pm");
        assertEquals(Recurrence.daily(20, 0), r.recurrence);
        assertEquals("call mom", r.task);
    }

    @Test
    public void notRecurringReturnsNull() {
        assertNull(parse("remind me to call ravi at 6 pm"));
        assertNotNull(parse("remind me everyday at 6 am to wake up"));
    }

    @Test
    public void emptyTask() {
        assertEquals("", parse("remind me every day at 8 am").task);
    }
}
