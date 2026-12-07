package com.example.voiceassistant.features.callguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.TimeZone;

public class CallGuardLogicTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int hour, int minute) {
        Calendar c = Calendar.getInstance(IST);
        c.set(2026, Calendar.NOVEMBER, 10, hour, minute, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    // ---------------------------------------------------------------- caller info

    @Test
    public void kinds() {
        assertEquals(CallerInfo.Kind.MOBILE, CallerInfo.kind("+91 98765 43210"));
        assertEquals(CallerInfo.Kind.MOBILE, CallerInfo.kind("098765 43210"));
        assertEquals(CallerInfo.Kind.LANDLINE, CallerInfo.kind("044 2345 6789"));
        assertEquals(CallerInfo.Kind.TELEMARKETER, CallerInfo.kind("1401234567"));
        assertEquals(CallerInfo.Kind.TOLL_FREE, CallerInfo.kind("1800 123 4567"));
        assertEquals(CallerInfo.Kind.INTERNATIONAL, CallerInfo.kind("+971 50 123 4567"));
        assertEquals(CallerInfo.Kind.INTERNATIONAL, CallerInfo.kind("00966501234567"));
        assertEquals(CallerInfo.Kind.SERVICE, CallerInfo.kind("121"));
        assertEquals(CallerInfo.Kind.HIDDEN, CallerInfo.kind(""));
        assertEquals(CallerInfo.Kind.HIDDEN, CallerInfo.kind(null));
    }

    @Test
    public void whereFrom() {
        assertEquals("Chennai", CallerInfo.city("044 2345 6789"));
        assertEquals("Coimbatore", CallerInfo.city("+91 422 234 5678"));
        assertEquals("Madurai", CallerInfo.city("0452 234 5678"));
        assertNull(CallerInfo.city("+91 98765 43210"));
        assertEquals("the UAE", CallerInfo.country("+971 50 123 4567"));
        assertEquals("Saudi Arabia", CallerInfo.country("00966501234567"));
        assertEquals("the US or Canada", CallerInfo.country("+1 415 555 0100"));
        assertNull(CallerInfo.country("+91 98765 43210"));
    }

    @Test
    public void spamLooking() {
        assertTrue(CallerInfo.spamLooking("1401234567", false, false));
        assertTrue(CallerInfo.spamLooking("+92 300 1234567", false, false));
        assertTrue(CallerInfo.spamLooking("+254 700 123456", false, false));
        assertFalse(CallerInfo.spamLooking("+971 50 123 4567", false, false));
        assertFalse(CallerInfo.spamLooking("+91 98765 43210", false, false));
        assertTrue(CallerInfo.spamLooking("+91 98765 43210", true, false));
        assertTrue(CallerInfo.spamLooking("+91 98765 43210", false, true));
    }

    @Test
    public void introsAreHonest() {
        assertEquals("Unknown number calling, a Chennai landline: 044 2345 6789.", CallerInfo.intro("04423456789", false, false));
        assertEquals("Unknown mobile number calling: 98765 43210.", CallerInfo.intro("+919876543210", false, false));
        assertEquals("Unknown number calling from the UAE.", CallerInfo.intro("+971501234567", false, false));
        assertTrue(CallerInfo.intro("+923001234567", true, false).contains("scam"));
        assertTrue(CallerInfo.intro("1401234567", true, false).contains("telemarketing"));
        assertEquals("A private number is calling.", CallerInfo.intro("", false, false));
        // a mobile number's state is never guessed
        assertFalse(CallerInfo.intro("+919876543210", false, false).contains("Tamil"));
    }

    @Test
    public void numbersCompareAcrossFormats() {
        assertTrue(CallerInfo.same("+91 98765 43210", "098765-43210"));
        assertFalse(CallerInfo.same("98765 43210", "98765 43211"));
        assertFalse(CallerInfo.same("121", "121"));
        assertTrue(CallerInfo.textable("+91 98765 43210"));
        assertFalse(CallerInfo.textable("044 2345 6789"));
        assertFalse(CallerInfo.textable("1401234567"));
    }

    // ---------------------------------------------------------------- decline commands

    @Test
    public void ifAnyoneCalls() {
        DeclineCommand c = DeclineCommand.parse("if anyone calls in the next hour text them i'm in a meeting");
        assertNotNull(c);
        assertEquals(DeclineCommand.Kind.START, c.kind);
        assertEquals("hour", c.window);
        assertEquals("i'm in a meeting", c.text);
        assertFalse(c.everyone);
        assertFalse(c.noText);
    }

    @Test
    public void declineTillExcept() {
        DeclineCommand c = DeclineCommand.parse("decline calls till 5 except amma");
        assertEquals(DeclineCommand.Kind.START, c.kind);
        assertEquals("5", c.window);
        assertEquals(Arrays.asList("amma"), c.exceptions);
        assertEquals("", c.text);
    }

    @Test
    public void declineWithEverythingInOneSentence() {
        DeclineCommand c = DeclineCommand.parse("reject all calls for 30 minutes except amma and ravi and tell them i'm driving");
        assertEquals("30 minutes", c.window);
        assertEquals(Arrays.asList("amma", "ravi"), c.exceptions);
        assertEquals("i'm driving", c.text);
        DeclineCommand d = DeclineCommand.parse("decline calls from everyone until 4 pm without texting");
        assertTrue(d.everyone);
        assertTrue(d.noText);
        assertEquals("4 pm", d.window);
        DeclineCommand e = DeclineCommand.parse("if anybody calls text them that i'm in a meeting till 5");
        assertEquals("5", e.window);
        assertEquals("i'm in a meeting till 5", e.text);
    }

    @Test
    public void stopAndStatus() {
        for (String s : new String[]{"stop declining", "stop declining calls", "turn off auto decline", "take calls again", "stop auto declining"}) {
            DeclineCommand c = DeclineCommand.parse(s);
            assertNotNull(s, c);
            assertEquals(s, DeclineCommand.Kind.STOP, c.kind);
        }
        assertEquals(DeclineCommand.Kind.STATUS, DeclineCommand.parse("am i declining calls").kind);
        assertEquals(DeclineCommand.Kind.STATUS, DeclineCommand.parse("who did you decline").kind);
    }

    @Test
    public void leavesOtherCallCommandsAlone() {
        assertNull(DeclineCommand.parse("call amma"));
        assertNull(DeclineCommand.parse("who called me today"));
        assertNull(DeclineCommand.parse("if ravi calls tell him i'm out"));
        assertNull(DeclineCommand.parse("i'm in a meeting until 4"));
        assertNull(DeclineCommand.parse("reject the invitation"));
        assertNull(DeclineCommand.parse("if anyone calls"));
    }

    @Test
    public void endTimes() {
        long now = at(14, 10);
        assertEquals(now + 3_600_000L, DeclineCommand.resolveEnd("hour", now, IST));
        assertEquals(now + 3_600_000L, DeclineCommand.resolveEnd("the next hour", now, IST));
        assertEquals(now + 30 * 60_000L, DeclineCommand.resolveEnd("30 minutes", now, IST));
        assertEquals(now + 2 * 3_600_000L, DeclineCommand.resolveEnd("two hours", now, IST));
        assertEquals(at(17, 0), DeclineCommand.resolveEnd("5", now, IST));
        assertEquals(at(16, 30), DeclineCommand.resolveEnd("4:30", now, IST));
        assertEquals(at(17, 0), DeclineCommand.resolveEnd("5 pm", now, IST));
        assertEquals(at(18, 0), DeclineCommand.resolveEnd("evening", now, IST));
        assertEquals(-1, DeclineCommand.resolveEnd("whenever", now, IST));
    }

    @Test
    public void callerTextIsHuman() {
        java.util.function.UnaryOperator<String> polish = com.example.voiceassistant.assist.TextPolisher::casual;
        assertEquals("Sorry, I'm in a meeting. I'll call you back.", DeclineCommand.callerText("i'm in a meeting", polish));
        assertEquals(DeclineCommand.DEFAULT_TEXT, DeclineCommand.callerText("", polish));
        String already = DeclineCommand.callerText("sorry busy now will call you back", polish);
        assertFalse(already, already.contains("I'll call you back. I'll"));
        assertTrue(already, already.startsWith("Sorry"));
    }

    // ---------------------------------------------------------------- decisions

    private static DeclineSession window(boolean everyone, String text) {
        DeclineSession s = new DeclineSession();
        s.startedAt = at(14, 0);
        s.until = at(17, 0);
        s.everyone = everyone;
        s.text = text;
        s.exceptions.add(new DeclineSession.Person("Amma", "+91 99999 11111"));
        s.exceptions.add(new DeclineSession.Person("Lakshmi Kumar", "", true));
        return s;
    }

    @Test
    public void contactsOnlyByDefault() {
        DeclineSession s = window(false, "Sorry, I'm in a meeting.");
        long now = at(15, 0);
        assertEquals(DeclineSession.Decision.DECLINE_AND_TEXT, s.decide("+91 98765 43210", "Ravi", now));
        assertEquals(DeclineSession.Decision.PASS, s.decide("+91 98000 00000", null, now));
        assertEquals(DeclineSession.Decision.PASS, s.decide("", null, now));
    }

    @Test
    public void everyoneCoversUnknownNumbersButTextsOnlyMobiles() {
        DeclineSession s = window(true, "Sorry, I'm in a meeting.");
        long now = at(15, 0);
        assertEquals(DeclineSession.Decision.DECLINE_AND_TEXT, s.decide("+91 98000 00000", null, now));
        assertEquals(DeclineSession.Decision.DECLINE, s.decide("044 2345 6789", null, now));
        assertEquals(DeclineSession.Decision.DECLINE, s.decide("", null, now));
    }

    @Test
    public void exceptionsRingThrough() {
        DeclineSession s = window(true, "x");
        long now = at(15, 0);
        assertEquals(DeclineSession.Decision.PASS, s.decide("099999 11111", "Amma", now));
        assertEquals(DeclineSession.Decision.PASS, s.decide("+91 90000 22222", "Lakshmi Kumar", now));
    }

    @Test
    public void textedOncePerNumberAndRepeatCallersGetThrough() {
        DeclineSession s = window(false, "Sorry, busy.");
        long t = at(15, 0);
        assertEquals(DeclineSession.Decision.DECLINE_AND_TEXT, s.decide("9876543210", "Ravi", t));
        s.record("9876543210", "Ravi", t, false).texted = true;
        // tries again two minutes later: may be urgent
        assertEquals(DeclineSession.Decision.PASS_REPEAT, s.decide("+919876543210", "Ravi", t + 120_000));
        s.record("9876543210", "Ravi", t + 120_000, true);
        // later again: declined, not texted twice
        assertEquals(DeclineSession.Decision.DECLINE, s.decide("9876543210", "Ravi", t + 30 * 60_000));
        // after the window
        assertEquals(DeclineSession.Decision.PASS, s.decide("9876543210", "Ravi", at(17, 1)));
    }

    @Test
    public void noTextMeansDeclineOnly() {
        DeclineSession s = window(false, "");
        assertEquals(DeclineSession.Decision.DECLINE, s.decide("9876543210", "Ravi", at(15, 0)));
    }

    @Test
    public void summaryForTheEnd() {
        DeclineSession s = window(true, "Sorry, busy.");
        assertEquals("No calls came in.", s.summary(false));
        s.record("9876543210", "Ravi", at(15, 0), false).texted = true;
        s.record("9123456789", "Priya", at(15, 5), false).texted = true;
        s.record("+91 98000 00000", "", at(15, 9), false).texted = true;
        assertEquals("I declined 3 calls and texted them all: Ravi, Priya and 98000 00000.", s.summary(false));
        s.record("9876543210", "Ravi", at(15, 10), true);
        assertTrue(s.summary(false), s.summary(false).endsWith("Ravi called twice, so I let that call ring."));
        DeclineSession one = window(false, "");
        one.record("9876543210", "Ravi", at(15, 0), false);
        assertEquals("I declined 1 call, from Ravi.", one.summary(false));
    }

    @Test
    public void storedFormRoundTrips() {
        DeclineSession s = window(true, "Sorry, I'm in a meeting.");
        s.untilSpoken = true;
        s.record("9876543210", "Ravi", at(15, 0), false).texted = true;
        s.record("9876543210", "Ravi", at(15, 2), true);
        DeclineSession d = DeclineSession.decode(s.encode());
        assertEquals(s.startedAt, d.startedAt);
        assertEquals(s.until, d.until);
        assertTrue(d.untilSpoken);
        assertTrue(d.everyone);
        assertEquals("Sorry, I'm in a meeting.", d.text);
        assertEquals(2, d.exceptions.size());
        assertTrue(d.exceptions.get(1).hidden);
        assertEquals(2, d.calls.size());
        assertTrue(d.calls.get(0).texted);
        assertTrue(d.calls.get(1).rang);
        assertFalse(DeclineSession.decode("").isOn());
        assertFalse(DeclineSession.decode("garbage").isOn());
        assertEquals("", new DeclineSession().encode());
    }

    // ---------------------------------------------------------------- screening commands

    @Test
    public void screenCommands() {
        assertEquals(ScreenCommand.Kind.ON, ScreenCommand.parse("turn on call screening"));
        assertEquals(ScreenCommand.Kind.ON, ScreenCommand.parse("screen unknown calls"));
        assertEquals(ScreenCommand.Kind.OFF, ScreenCommand.parse("turn off call screening"));
        assertEquals(ScreenCommand.Kind.OFF, ScreenCommand.parse("stop screening my calls"));
        assertEquals(ScreenCommand.Kind.SPAM_ON, ScreenCommand.parse("silence spam calls"));
        assertEquals(ScreenCommand.Kind.SPAM_ON, ScreenCommand.parse("block telemarketers"));
        assertEquals(ScreenCommand.Kind.SPAM_OFF, ScreenCommand.parse("stop silencing spam calls"));
        assertEquals(ScreenCommand.Kind.STATUS, ScreenCommand.parse("is call screening on"));
        assertEquals(ScreenCommand.Kind.CANT_TALK, ScreenCommand.parse("can you answer calls for me"));
        assertEquals(ScreenCommand.Kind.CANT_TALK, ScreenCommand.parse("ask the caller who it is"));
        assertEquals(ScreenCommand.Kind.CANT_TALK, ScreenCommand.parse("talk to the caller"));
        assertEquals(ScreenCommand.Kind.MARK_SPAM, ScreenCommand.parse("that was spam"));
        assertEquals(ScreenCommand.Kind.MARK_SPAM, ScreenCommand.parse("mark the last call as spam"));
        assertEquals(ScreenCommand.Kind.ASK_WHO, ScreenCommand.parse("text the last unknown caller who is this"));
    }

    @Test
    public void screenCommandsLeaveOthersAlone() {
        assertNull(ScreenCommand.parse("answer the call"));
        assertNull(ScreenCommand.parse("answer it"));
        assertNull(ScreenCommand.parse("take a screenshot"));
        assertNull(ScreenCommand.parse("who called me"));
        assertNull(ScreenCommand.parse("is this email spam"));
        assertNull(ScreenCommand.parse("take calls again"));
    }
}
