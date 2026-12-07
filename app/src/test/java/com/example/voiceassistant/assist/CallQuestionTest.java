package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** BUG-34: the "Shall I answer or reject?" question must not take another command as a "no". */
public class CallQuestionTest {
    /** "Rejected.": a call question open while the user asks something else must pass the command on. */
    @Test
    public void aCallQuestionIsNotAnsweredByAnAlarmCommand() {
        assertEquals(CallAnnouncer.Choice.OTHER, CallAnnouncer.choice("cancel my 6 am alarm", false, true));
        assertEquals(CallAnnouncer.Choice.OTHER, CallAnnouncer.choice("stop the timer for 5 minutes", false, true));
        assertEquals(CallAnnouncer.Choice.OTHER, CallAnnouncer.choice("set an alarm for 7 am", false, false));
        // real answers are unchanged
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("no", false, true));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("cancel", false, true));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("reject it", false, false));
        assertEquals(CallAnnouncer.Choice.ANSWER, CallAnnouncer.choice("yes please", true, false));
        assertEquals(CallAnnouncer.Choice.REJECT, CallAnnouncer.choice("no i'm busy tell him i will call back", false, true));
    }
}
