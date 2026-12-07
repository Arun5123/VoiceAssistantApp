package com.example.voiceassistant.features.alarms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;

import org.junit.Test;

import java.util.Calendar;

/** BUG-34: alarm questions and the call question that swallowed "cancel my 6 am alarm". */
public class AlarmQueryTest {
    @Test
    public void alarmQuestionsAreMatched() {
        for (String s : new String[]{"what alarms do i have", "which alarms are set", "do i have any alarms", "what is my next alarm",
                "when is my next alarm", "list my alarms", "how many alarms do i have", "any alarms set", "what alarms have i set"}) {
            assertTrue(s, AlarmQuery.matches(s));
        }
        for (String s : new String[]{"set an alarm for 6 am", "cancel my 6 am alarm", "delete the alarm", "what is an alarm clock", "what is the alarm clock invention history",
                "how to set an alarm on an iphone", "wake me up at 6", "show my alarms", "alarm for tomorrow"}) {
            assertFalse(s, AlarmQuery.matches(s));
        }
    }

    @Test
    public void theAlarmFeatureOwnsThemThroughTheRegistry() {
        assertEquals("alarms.list", owner("what alarms do i have"));
        assertEquals("alarms.list", owner("when is my next alarm"));
        assertFalse("alarms.list".equals(owner("cancel my 6 am alarm")));
        assertFalse("alarms.list".equals(owner("set an alarm for 7 am")));
    }

    @Test
    public void nextAlarmSentence() {
        Calendar now = Calendar.getInstance();
        now.set(2026, Calendar.NOVEMBER, 14, 22, 0, 0);
        Calendar at = (Calendar) now.clone();
        at.add(Calendar.DAY_OF_MONTH, 1);
        at.set(Calendar.HOUR_OF_DAY, 6);
        at.set(Calendar.MINUTE, 0);
        assertEquals("Your next alarm is at 6:00 AM tomorrow.", AlarmQuery.sentence(at.getTimeInMillis(), now.getTimeInMillis(), false));
        at.add(Calendar.DAY_OF_MONTH, -1);
        at.set(Calendar.HOUR_OF_DAY, 23);
        assertEquals("Your next alarm is at 11:00 PM today.", AlarmQuery.sentence(at.getTimeInMillis(), now.getTimeInMillis(), false));
        assertTrue(AlarmQuery.sentence(0, now.getTimeInMillis(), false).contains("can't see any alarm"));
        assertTrue(AlarmQuery.sentence(at.getTimeInMillis(), now.getTimeInMillis(), true).contains("அலாரம்"));
        assertTrue(AlarmQuery.limit(false).contains("Shall I open"));
    }

    private static String owner(String s) {
        for (Feature f : FeatureRegistry.all()) if (f.matches(s)) return f.id();
        return "none";
    }
}
