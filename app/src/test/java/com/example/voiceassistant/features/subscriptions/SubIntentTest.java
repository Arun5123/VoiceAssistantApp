package com.example.voiceassistant.features.subscriptions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Subscription phrases, and the ones that must stay with other features. */
public class SubIntentTest {
    private static SubIntent.Type type(String c) {
        SubIntent i = SubIntent.parse(c);
        return i == null ? null : i.type;
    }

    @Test
    public void listAndTotal() {
        assertEquals(SubIntent.Type.LIST, type("what subscriptions do i have"));
        assertEquals(SubIntent.Type.LIST, type("list my recurring payments"));
        assertEquals(SubIntent.Type.LIST, type("my subscriptions"));
        assertEquals(SubIntent.Type.LIST, type("subscriptions"));
        assertEquals(SubIntent.Type.LIST, type("which auto debits do i have"));
        assertEquals(SubIntent.Type.TOTAL, type("how much do i spend on subscriptions"));
        assertEquals(SubIntent.Type.TOTAL, type("how much are my subscriptions costing me"));
        assertEquals(SubIntent.Type.TOTAL, type("what do my subscriptions cost a month"));
    }

    @Test
    public void nextRenewal() {
        SubIntent i = SubIntent.parse("when does netflix renew");
        assertEquals(SubIntent.Type.NEXT, i.type);
        assertEquals("Netflix", i.name);
        assertEquals("YouTube Premium", SubIntent.parse("when is my youtube premium renewal").name);
        SubIntent week = SubIntent.parse("any renewals this week");
        assertEquals(SubIntent.Type.NEXT, week.type);
        assertEquals("", week.name);
        assertEquals(7, week.days);
        assertEquals(SubIntent.Type.NEXT, type("upcoming renewals"));
    }

    @Test
    public void stopAndResumeTracking() {
        SubIntent s = SubIntent.parse("stop tracking netflix");
        assertEquals(SubIntent.Type.STOP_TRACKING, s.type);
        assertEquals("Netflix", s.name);
        assertEquals(SubIntent.Type.STOP_TRACKING, type("i cancelled spotify"));
        assertEquals(SubIntent.Type.STOP_TRACKING, type("the hindu epaper is not a subscription"));
        assertEquals("the hindu epaper".replace("the ", ""), SubIntent.parse("the hindu epaper is not a subscription").name);
        assertEquals(SubIntent.Type.STOP_TRACKING, type("stop tracking my gym subscription"));
        SubIntent r = SubIntent.parse("start tracking netflix again");
        assertEquals(SubIntent.Type.RESUME_TRACKING, r.type);
        assertEquals("Netflix", r.name);
        assertEquals(SubIntent.Type.CANCEL, type("cancel my netflix subscription"));
    }

    @Test
    public void alerts() {
        assertEquals(SubIntent.Type.ALERTS_OFF, type("stop subscription alerts"));
        assertEquals(SubIntent.Type.ALERTS_ON, type("turn on renewal reminders"));
    }

    @Test
    public void othersAreNotOurs() {
        assertNull(SubIntent.parse("stop tracking my location"));
        assertNull(SubIntent.parse("stop tracking my steps"));
        assertNull(SubIntent.parse("how much did i spend on netflix"));
        assertNull(SubIntent.parse("subscribe to this channel"));
        assertNull(SubIntent.parse("unsubscribe from these emails"));
        assertNull(SubIntent.parse("play netflix"));
        assertNull(SubIntent.parse("open netflix"));
        assertNull(SubIntent.parse("remind me to renew my passport"));
        assertNull(SubIntent.parse("when does my passport expire"));
        assertNull(SubIntent.parse("i cancelled the meeting"));
    }
}
