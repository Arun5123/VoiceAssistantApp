package com.example.voiceassistant.features.schedmsg;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class SchedMsgCommandTest {
    private static SchedMsgCommand sched(String s) {
        SchedMsgCommand c = SchedMsgCommand.parse(s);
        assertNotNull(s, c);
        assertEquals(s, SchedMsgCommand.Kind.SCHEDULE, c.kind);
        return c;
    }

    @Test
    public void remindAbout() {
        SchedMsgCommand c = sched("remind Ravi in 3 days about the payment");
        assertEquals("ravi", c.person);
        assertEquals("in 3 days", c.when);
        assertEquals(SchedMsgCommand.Content.ABOUT, c.content);
        assertEquals("the payment", c.text);
    }

    @Test
    public void remindAboutTimeLast() {
        SchedMsgCommand c = sched("remind amma about the doctor appointment on friday");
        assertEquals("amma", c.person);
        assertEquals("on friday", c.when);
        assertEquals("the doctor appointment", c.text);
    }

    @Test
    public void sendSaying() {
        SchedMsgCommand c = sched("send Amma a message tomorrow at 9 saying good morning");
        assertEquals("amma", c.person);
        assertEquals("tomorrow at 9", c.when);
        assertEquals(SchedMsgCommand.Content.SAY, c.content);
        assertEquals("good morning", c.text);
    }

    @Test
    public void sendMessageTo() {
        SchedMsgCommand c = sched("send a whatsapp message to ravi tomorrow at 6 pm saying call me");
        assertEquals("ravi", c.person);
        assertEquals("whatsapp", c.app);
        assertEquals("call me", c.text);
    }

    @Test
    public void messageToFollowUp() {
        SchedMsgCommand c = sched("message Ravi on Friday to follow up on the document");
        assertEquals("ravi", c.person);
        assertEquals("on friday", c.when);
        assertEquals(SchedMsgCommand.Content.TO, c.content);
        assertEquals("follow up on the document", c.text);
    }

    @Test
    public void whatsappThat() {
        SchedMsgCommand c = sched("whatsapp priya tonight that i'll be late");
        assertEquals("priya", c.person);
        assertEquals("whatsapp", c.app);
        assertEquals("tonight", c.when);
        assertEquals("i'll be late", c.text);
    }

    @Test
    public void appPhrase() {
        SchedMsgCommand c = sched("text ravi on telegram in 2 hours saying reached");
        assertEquals("telegram", c.app);
        assertEquals("ravi", c.person);
    }

    @Test
    public void timeInsideSayingStays() {
        SchedMsgCommand c = sched("send ravi a message saying the meeting is at 5 tomorrow");
        assertEquals("tomorrow", c.when);
        assertEquals("the meeting is at 5", c.text);
    }

    @Test
    public void scheduleAsks() {
        SchedMsgCommand c = sched("schedule a message to Ravi");
        assertEquals("ravi", c.person);
        assertEquals("", c.when);
        assertEquals(SchedMsgCommand.Content.NONE, c.content);
    }

    @Test
    public void leavesOthersAlone() {
        assertNull(SchedMsgCommand.parse("remind me to call ravi tomorrow"));
        assertNull(SchedMsgCommand.parse("remind me in 3 days about the payment"));
        assertNull(SchedMsgCommand.parse("send a message to ravi"));
        assertNull(SchedMsgCommand.parse("message ravi saying hi"));
        assertNull(SchedMsgCommand.parse("send money to ravi tomorrow"));
        assertNull(SchedMsgCommand.parse("send the report to ravi tomorrow"));
        assertNull(SchedMsgCommand.parse("cancel the message"));
        assertNull(SchedMsgCommand.parse("text everyone tomorrow saying hi"));
        assertNull(SchedMsgCommand.parse("whatsapp amma good morning"));
        assertNull(SchedMsgCommand.parse("remind me every day at 8 to drink water"));
        assertNull(SchedMsgCommand.parse("remind amma every day at 8 to take her tablets"));
    }

    @Test
    public void listAndCancel() {
        assertEquals(SchedMsgCommand.Kind.LIST, SchedMsgCommand.parse("What messages are scheduled?").kind);
        assertEquals(SchedMsgCommand.Kind.LIST, SchedMsgCommand.parse("show my scheduled messages").kind);
        assertEquals(SchedMsgCommand.Kind.LIST, SchedMsgCommand.parse("do i have any scheduled messages").kind);
        SchedMsgCommand c = SchedMsgCommand.parse("cancel the message to Ravi");
        assertEquals(SchedMsgCommand.Kind.CANCEL, c.kind);
        assertEquals("ravi", c.person);
        c = SchedMsgCommand.parse("don't send amma the message");
        assertEquals(SchedMsgCommand.Kind.CANCEL, c.kind);
        assertEquals("amma", c.person);
        c = SchedMsgCommand.parse("cancel all scheduled messages");
        assertEquals(SchedMsgCommand.Kind.CANCEL, c.kind);
        assertEquals("", c.person);
        assertEquals(SchedMsgCommand.Kind.CANCEL, SchedMsgCommand.parse("cancel the scheduled message").kind);
    }
}
