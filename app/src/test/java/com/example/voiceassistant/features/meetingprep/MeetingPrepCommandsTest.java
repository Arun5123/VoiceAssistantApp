package com.example.voiceassistant.features.meetingprep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MeetingPrepCommandsTest {
    @Test
    public void phrases() {
        assertEquals(MeetingPrepCommands.Type.OFF, MeetingPrepCommands.parse("turn off meeting prep"));
        assertEquals(MeetingPrepCommands.Type.OFF, MeetingPrepCommands.parse("Stop the meeting preparation"));
        assertEquals(MeetingPrepCommands.Type.ON, MeetingPrepCommands.parse("turn on meeting prep"));
        assertEquals(MeetingPrepCommands.Type.ON, MeetingPrepCommands.parse("prep me before meetings"));
        assertEquals(MeetingPrepCommands.Type.STATUS, MeetingPrepCommands.parse("is meeting prep on?"));
        assertEquals(MeetingPrepCommands.Type.NOW, MeetingPrepCommands.parse("prep me for my next meeting"));
        assertEquals(MeetingPrepCommands.Type.NOW, MeetingPrepCommands.parse("prepare me for the meeting"));
        assertEquals(MeetingPrepCommands.Type.NOW, MeetingPrepCommands.parse("meeting prep now"));
        assertEquals(MeetingPrepCommands.Type.NOW, MeetingPrepCommands.parse("brief me for my next meeting"));
        assertNull(MeetingPrepCommands.parse("what meetings do I have today"));
        assertNull(MeetingPrepCommands.parse("schedule a meeting with Ravi at 3"));
        assertNull(MeetingPrepCommands.parse("brief me"));
    }
}
