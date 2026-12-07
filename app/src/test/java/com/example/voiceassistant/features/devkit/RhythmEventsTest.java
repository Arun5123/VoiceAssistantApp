package com.example.voiceassistant.features.devkit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class RhythmEventsTest {
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 13); // a Friday

    private static long at(int month, int day, int h, int m) {
        return LocalDateTime.of(2026, month, day, h, m).atZone(IST).toInstant().toEpochMilli();
    }

    @Test
    public void payloadIsTakenFromTheSpokenText() {
        assertEquals("Hello World", Payload.extract("Base64 encode Hello World"));
        assertEquals("Hello World", Payload.extract("encode Hello World in base64"));
        assertEquals("aGVsbG8=", Payload.extract("base 64 decode aGVsbG8="));
        assertEquals("hello%20world", Payload.extract("URL decode hello%20world"));
        assertEquals("say \"hi\" now", Payload.extract("json escape say \"hi\" now"));
        assertEquals("Hello World", Payload.extract("Jason escape this text: Hello World"));
        assertEquals("", Payload.extract("base64 encode"));
        assertEquals("Hello", Payload.extract("please base64 encode \"Hello\""));
    }

    @Test
    public void breaksStayInsideWorkHours() {
        // Friday 11:00 + 50 min
        assertEquals(at(11, 13, 11, 50), Rhythm.nextBreak(at(11, 13, 11, 0), 50, IST));
        // Friday 17:30 + 50 min is after 6 pm: Monday 9:00 + 50 min
        assertEquals(at(11, 16, 9, 50), Rhythm.nextBreak(at(11, 13, 17, 30), 50, IST));
        // Saturday: Monday
        assertEquals(at(11, 16, 9, 50), Rhythm.nextBreak(at(11, 14, 12, 0), 50, IST));
        // Monday 7:00: that day's start plus the interval
        assertEquals(at(11, 16, 9, 50), Rhythm.nextBreak(at(11, 16, 7, 0), 50, IST));
        // an interval below 20 minutes is raised to 20
        assertEquals(at(11, 13, 11, 20), Rhythm.nextBreak(at(11, 13, 11, 0), 5, IST));
        assertTrue(Rhythm.breakSay(0).en.contains("stretch"));
        assertTrue(Rhythm.breakSay(1).en.contains("twenty"));
    }

    @Test
    public void morningNoteIsWeekdaysAtQuarterPastNine() {
        assertEquals(at(11, 13, 9, 15), Rhythm.nextMorning(at(11, 13, 7, 0), IST));
        assertEquals(at(11, 16, 9, 15), Rhythm.nextMorning(at(11, 13, 9, 15), IST));
        assertEquals(at(11, 16, 9, 15), Rhythm.nextMorning(at(11, 14, 12, 0), IST));
    }

    @Test
    public void eventsAlertsAndLists() {
        long now = at(11, 13, 10, 0);
        DevEvents.Event dep = DevEvents.create(1, "deploy", "orders service", at(11, 13, 16, 0), now);
        assertEquals(0, dep.fired);
        assertEquals(at(11, 13, 15, 30), DevEvents.nextAlert(Arrays.asList(dep)));
        assertTrue(DevEvents.due(Arrays.asList(dep), now).isEmpty());
        List<DevEvents.Due> due = DevEvents.due(Arrays.asList(dep), at(11, 13, 15, 30));
        assertEquals(1, due.size());
        assertEquals(0, due.get(0).index);
        assertEquals("Heads up: the deploy (orders service) is in 30 minutes, at 4:00 PM. Time to check your build and the rollback plan.",
                DevEvents.alertSay(dep, 0, at(11, 13, 15, 30), IST).en);
        assertEquals("Heads up: the deploy (orders service) is in 5 minutes, at 4:00 PM.", DevEvents.alertSay(dep, 1, at(11, 13, 15, 55), IST).en);
        List<DevEvents.Event> after = DevEvents.markGiven(Arrays.asList(dep), at(11, 13, 15, 31));
        assertEquals(1, after.get(0).fired);
        assertEquals(at(11, 13, 15, 55), DevEvents.nextAlert(after));
        // an alert already in the past when the event is added is not given late
        DevEvents.Event soon = DevEvents.create(2, "deploy", "", at(11, 13, 10, 20), now);
        assertEquals(1, soon.fired);
        DevEvents.Event rel = DevEvents.create(3, "release", "v2.3", at(11, 16, 17, 0), now);
        assertEquals(0, rel.fired);
        assertEquals(at(11, 15, 17, 0), DevEvents.nextAlert(Arrays.asList(rel)));
        assertEquals("Heads up: the release (v2.3) is tomorrow at 5:00 PM.", DevEvents.alertSay(rel, 0, at(11, 15, 17, 0), IST).en);
        List<DevEvents.Event> back = DevEvents.decode(DevEvents.encode(Arrays.asList(dep, rel)));
        assertEquals(2, back.size());
        assertEquals("v2.3", back.get(1).text);
        assertEquals(rel.at, back.get(1).at);
        String list = DevEvents.list(Arrays.asList(rel, dep), now, IST).en;
        assertEquals("Coming up: deploy (orders service) today at 4:00 PM and release (v2.3) Monday at 5:00 PM.", list.replace("Monday 16 November", "Monday"));
        assertTrue(DevEvents.list(new ArrayList<>(), now, IST).en.startsWith("No deploys"));
        assertTrue(DevEvents.added(dep, IST, TODAY, false).en.startsWith("Noted: deploy (orders service) today at 4:00 PM. I'll remind you 30 minutes before and 5 minutes before."));
        assertTrue(DevEvents.added(dep, IST, TODAY, true).en.contains("You didn't say a time"));
    }

    @Test
    public void onCallAndEndOfDay() {
        LocalDate fri = LocalDate.of(2026, 11, 20);
        assertTrue(Rhythm.onCallSet(TODAY, fri, TODAY).en.startsWith("Noted: you're on call until Friday 20 November."));
        assertTrue(Rhythm.onCallSet(LocalDate.of(2026, 11, 16), fri, TODAY).en.contains("from Monday until Friday 20 November"));
        assertTrue(Rhythm.onCallStatus(null, null, TODAY).en.startsWith("You're not on call"));
        assertTrue(Rhythm.onCallStatus(TODAY, fri, TODAY).en.contains("until Friday 20 November, 8 days including today"));
        assertTrue(Rhythm.onCallStatus(TODAY.minusDays(3), TODAY, TODAY).en.contains("ends today"));
        assertTrue(Rhythm.onCallStatus(TODAY.minusDays(9), TODAY.minusDays(2), TODAY).en.startsWith("You're not on call"));
        assertEquals(at(11, 20, 9, 30), Rhythm.onCallHandover(fri, IST));
        Say s = Rhythm.endOfDay(Arrays.asList(new WorkLog.Entry(1, 0, 90, "fixed login bug")), Arrays.asList("review ravi's pr"), Arrays.asList("write docs"), 1, "standup at 10:00 AM", null, 1);
        assertEquals("Today you logged fixed login bug, 1 hour 30 minutes in total. You finished review ravi's pr. Still open: write docs and 1 more. They carry over to tomorrow. 1 blocker is still noted. Tomorrow's first meeting is standup at 10:00 AM. Good work today.", s.en);
        Say empty = Rhythm.endOfDay(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), 0, null, null, 0);
        assertEquals("Nothing was logged today. No tasks are open. Good work today.", empty.en);
        assertFalse(s.ta.isEmpty());
    }
}
