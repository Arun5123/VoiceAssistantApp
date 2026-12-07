package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class CommsCommandTest {
    private static CommsCommand.Kind kind(String s) {
        CommsCommand c = CommsCommand.parse(s);
        return c == null ? null : c.kind;
    }

    @Test
    public void callLog() {
        assertEquals(CommsCommand.Kind.WHO_CALLED, kind("who called me today"));
        assertEquals(CommsCommand.Kind.WHO_CALLED, kind("did anyone call me"));
        assertEquals(CommsCommand.Kind.MISSED_CALLS, kind("any missed calls"));
        assertEquals(CommsCommand.Kind.MISSED_CALLS, kind("do i have any missed calls"));
        assertEquals(CommsCommand.Kind.MISSED_CALLS, kind("did i miss any calls"));
        assertEquals(CommsCommand.Kind.CALL_LOG, kind("read my call log"));
        assertEquals(CommsCommand.Kind.CALL_LOG, kind("jarvis show me my recent calls please"));
        assertEquals(CommsCommand.Kind.CALL_BACK_MISSED, kind("call back the last missed call"));
        assertEquals(CommsCommand.Kind.CALL_BACK_MISSED, kind("call the last missed call back"));
        assertEquals(CommsCommand.Kind.CALL_BACK_MISSED, kind("return the missed call"));
    }

    @Test
    public void callLogPeople() {
        CommsCommand c = CommsCommand.parse("when did i last talk to ravi");
        assertEquals(CommsCommand.Kind.LAST_TALK, c.kind);
        assertEquals("ravi", c.name);
        c = CommsCommand.parse("when did amma last call me");
        assertEquals(CommsCommand.Kind.LAST_TALK, c.kind);
        assertEquals("amma", c.name);
        c = CommsCommand.parse("how many times did amma call today");
        assertEquals(CommsCommand.Kind.CALL_COUNT, c.kind);
        assertEquals("amma", c.name);
        c = CommsCommand.parse("how many calls from ravi kumar today");
        assertEquals(CommsCommand.Kind.CALL_COUNT, c.kind);
        assertEquals("ravi kumar", c.name);
    }

    @Test
    public void ordinaryCallsAreNotStolen() {
        assertNull(kind("call ravi"));
        assertNull(kind("call amma on whatsapp"));
        assertNull(kind("ring the doctor"));
        assertNull(kind("what is a call log"));
    }

    @Test
    public void otp() {
        assertEquals(CommsCommand.Kind.OTP, kind("what's my otp"));
        assertEquals(CommsCommand.Kind.OTP, kind("what is the otp"));
        assertEquals(CommsCommand.Kind.OTP, kind("read the otp"));
        assertEquals(CommsCommand.Kind.OTP, kind("did i get an otp"));
        assertEquals(CommsCommand.Kind.OTP, kind("tell me the verification code"));
        assertEquals(CommsCommand.Kind.OTP_REPEAT, kind("repeat the otp"));
        assertEquals(CommsCommand.Kind.OTP_REPEAT, kind("say the otp again"));
        assertNull(kind("what is an otp"));
        assertNull(kind("what does otp mean"));
        assertNull(kind("what is code"));
        assertNull(kind("what is the pin code of madurai"));
    }

    @Test
    public void contactNumber() {
        CommsCommand c = CommsCommand.parse("what's amma's number");
        assertEquals(CommsCommand.Kind.CONTACT_NUMBER, c.kind);
        assertEquals("amma", c.name);
        c = CommsCommand.parse("what is ravi kumar's phone number");
        assertEquals("ravi kumar", c.name);
        c = CommsCommand.parse("tell me the number of my wife");
        assertEquals(CommsCommand.Kind.CONTACT_NUMBER, c.kind);
        assertEquals("my wife", c.name);
        assertNull(kind("what's my number"));
        assertNull(kind("what is avogadro's number"));
        assertNull(kind("what is the police number"));
        assertNull(kind("what is the customer care number of airtel"));
        assertNull(kind("what is the number of days until diwali"));
        assertNull(kind("what's the number of people in india"));
        assertNull(kind("tell me the number of days left"));
    }

    @Test
    public void saveContact() {
        CommsCommand c = CommsCommand.parse("save a new contact ravi 98765 43210");
        assertEquals(CommsCommand.Kind.SAVE_CONTACT, c.kind);
        assertEquals("ravi", c.name);
        assertEquals("9876543210", c.number);
        c = CommsCommand.parse("save contact ravi kumar with number 9876543210");
        assertEquals("ravi kumar", c.name);
        c = CommsCommand.parse("save 98765 43210 as murugan");
        assertEquals("murugan", c.name);
        c = CommsCommand.parse("add priya's number 91 98765 43210");
        assertEquals("priya", c.name);
        assertEquals("919876543210", c.number);
        assertNull(kind("save a new contact ravi"));
    }

    @Test
    public void modes() {
        assertEquals(CommsCommand.Kind.DRIVING_ON, kind("i'm driving"));
        assertEquals(CommsCommand.Kind.DRIVING_ON, kind("driving mode on"));
        assertEquals(CommsCommand.Kind.DRIVING_ON, kind("turn on driving mode"));
        CommsCommand c = CommsCommand.parse("i'm in a meeting until 4 pm");
        assertEquals(CommsCommand.Kind.BUSY_ON, c.kind);
        assertEquals("meeting", c.reason);
        assertEquals("4 pm", c.until);
        c = CommsCommand.parse("busy mode for 2 hours");
        assertEquals(CommsCommand.Kind.BUSY_ON, c.kind);
        assertEquals("busy", c.reason);
        assertEquals("2 hours", c.until);
        c = CommsCommand.parse("i am busy");
        assertEquals(CommsCommand.Kind.BUSY_ON, c.kind);
        assertEquals("", c.until);
        assertEquals(CommsCommand.Kind.MODE_OFF, kind("driving mode off"));
        assertEquals(CommsCommand.Kind.MODE_OFF, kind("turn off busy mode"));
        assertEquals(CommsCommand.Kind.MODE_OFF_SOFT, kind("i'm back"));
        assertEquals(CommsCommand.Kind.MODE_STATUS, kind("is driving mode on"));
        assertEquals(CommsCommand.Kind.MODE_SUMMARY, kind("who messaged me while i was driving"));
        assertNull(kind("i'm busy with work today"));
        assertNull(kind("schedule a meeting at 4 pm"));
    }
}
