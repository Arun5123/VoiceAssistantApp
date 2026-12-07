package com.example.voiceassistant.features.focusfilter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.timetools.FocusPlan;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

public class FocusCommandTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private static long at(int day, int h, int m) {
        return LocalDateTime.of(2026, 11, day, h, m).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static FocusCommand.Action action(String s, boolean on) {
        FocusCommand c = FocusCommand.parse(s, on);
        return c == null ? null : c.action;
    }

    @Test
    public void turnsOn() {
        String[] yes = {"focus mode for 2 hours", "focus mode till 4", "start focus mode until 5 pm", "turn on focus mode for an hour",
                "only important notifications", "only important notifications till 5 pm", "just tell me the important messages",
                "important notifications only", "turn on the notification filter", "filter my notifications for an hour",
                "hold my notifications", "jarvis only important notifications please", "focus mode for the next 3 hours",
                "priority mode on", "focus mode for 50 minutes", "start focus mode for 2 hours"};
        for (String s : yes) assertEquals(s, FocusCommand.Action.ON, action(s, false));
        assertEquals("2 hours", FocusCommand.parse("focus mode for 2 hours", false).end);
        assertEquals("4", FocusCommand.parse("focus mode till 4", false).end);
        assertEquals("", FocusCommand.parse("only important notifications", false).end);
    }

    @Test
    public void leavesPomodoroAndBusyModeAlone() {
        String[] no = {"start a focus session", "start focus mode for 50 minutes", "start focus mode", "stop focus mode",
                "i'm in a meeting till 4", "busy mode on", "read my notifications", "what are my notifications",
                "how long is left in my focus session", "camera focus", "is there anything important in the news"};
        for (String s : no) assertNull(s, FocusCommand.parse(s, false));
        // and the pomodoro still owns its own phrases
        assertEquals(FocusPlan.Action.START, FocusPlan.parse("start a focus session"));
    }

    @Test
    public void stopsOnlyWhileOnForFocusWords() {
        assertEquals(FocusCommand.Action.OFF, action("stop focus mode", true));
        assertEquals(FocusCommand.Action.OFF, action("focus mode off", true));
        assertEquals(FocusCommand.Action.OFF, action("turn off the notification filter", false));
        assertEquals(FocusCommand.Action.OFF, action("show all notifications again", false));
        assertNull(FocusCommand.parse("end focus", false));
    }

    @Test
    public void statusAndSoFar() {
        assertEquals(FocusCommand.Action.STATUS, action("is focus mode on", false));
        assertEquals(FocusCommand.Action.STATUS, action("is the notification filter still on", false));
        assertEquals(FocusCommand.Action.SO_FAR, action("anything important so far", true));
        assertNull(FocusCommand.parse("anything important so far", false));
    }

    @Test
    public void endTimes() {
        long now = at(10, 13, 5); // 1:05 PM
        assertEquals(at(10, 15, 5), FocusCommand.endAt("2 hours", now, ZONE));
        assertEquals(at(10, 14, 5), FocusCommand.endAt("an hour", now, ZONE));
        assertEquals(at(10, 16, 0), FocusCommand.endAt("4", now, ZONE));
        assertEquals(at(10, 16, 30), FocusCommand.endAt("4:30", now, ZONE));
        assertEquals(at(10, 17, 0), FocusCommand.endAt("5 pm", now, ZONE));
        assertEquals(at(10, 16, 0), FocusCommand.endAt("four", now, ZONE));
        assertEquals(at(11, 9, 0), FocusCommand.endAt("9 am", now, ZONE));
        assertEquals(at(10, 23, 0), FocusCommand.endAt("11", now, ZONE));
        assertEquals(-1, FocusCommand.endAt("whenever", now, ZONE));
    }

    @Test
    public void minutesAloneArePomodoro() {
        assertEquals(false, FocusCommand.hasHoursOrClock("50 minutes"));
        assertEquals(true, FocusCommand.hasHoursOrClock("an hour and a half"));
        assertEquals(true, FocusCommand.hasHoursOrClock("4"));
        assertEquals(true, FocusCommand.hasHoursOrClock("noon"));
    }
}
