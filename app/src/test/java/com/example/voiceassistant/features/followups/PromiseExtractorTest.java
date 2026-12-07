package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.followups.Promise.Kind;

import org.junit.Test;

import java.time.LocalDateTime;

/** Promises in messages, English, Tanglish and Tamil; "now" is Wednesday 11 Nov 2026, 10:00. */
public class PromiseExtractorTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);

    private static PromiseExtractor.Found found(String text) {
        PromiseExtractor.Found f = PromiseExtractor.extract(text, NOW);
        assertNotNull("no promise in: " + text, f);
        return f;
    }

    private static void none(String text) {
        assertNull("not a promise: " + text, PromiseExtractor.extract(text, NOW));
    }

    private static LocalDateTime day(int month, int day, int hour) {
        return LocalDateTime.of(2026, month, day, hour, 0);
    }

    @Test
    public void sendByFriday() {
        PromiseExtractor.Found f = found("I'll send the document by Friday");
        assertEquals(Kind.SEND, f.kind);
        assertEquals("send the document", f.what);
        assertEquals("the document", f.thing);
        assertEquals(day(11, 13, 19), f.due.at);
        assertFalse(f.tanglish);
    }

    @Test
    public void callTomorrow() {
        PromiseExtractor.Found f = found("Will call you tomorrow");
        assertEquals(Kind.CALL, f.kind);
        assertEquals("call you", f.what);
        assertEquals("", f.thing);
        assertEquals(day(11, 12, 19), f.due.at);
    }

    @Test
    public void paymentBy5th() {
        PromiseExtractor.Found f = found("Payment by 5th");
        assertEquals(Kind.PAY, f.kind);
        assertEquals(day(12, 5, 19), f.due.at);
    }

    @Test
    public void transferTonightIsPay() {
        PromiseExtractor.Found f = found("I'm going to transfer the money tonight");
        assertEquals(Kind.PAY, f.kind);
        assertEquals(day(11, 11, 21), f.due.at);
    }

    @Test
    public void getBackByMonday() {
        PromiseExtractor.Found f = found("Sure, I'll get back to you by Monday");
        assertEquals(Kind.REPLY, f.kind);
        assertEquals("get back to you", f.what);
        assertEquals("", f.thing);
        assertEquals(day(11, 16, 19), f.due.at);
    }

    @Test
    public void nextWeekAndPassive() {
        assertEquals(day(11, 20, 19), found("I'll share the photos next week").due.at);
        PromiseExtractor.Found f = found("The report will be sent next week");
        assertEquals(Kind.SEND, f.kind);
        assertEquals("the report", f.thing);
    }

    @Test
    public void callInTwoHours() {
        PromiseExtractor.Found f = found("will give you a call in 2 hours");
        assertEquals(Kind.CALL, f.kind);
        assertEquals(LocalDateTime.of(2026, 11, 11, 12, 0), f.due.at);
        assertTrue(f.due.timed);
    }

    @Test
    public void textSpeakAndPronouns() {
        PromiseExtractor.Found f = found("I will send u the details tmrw");
        assertEquals("send you the details", f.what);
        assertEquals("the details", f.thing);
        assertEquals(day(11, 12, 19), f.due.at);
        assertEquals("pay you back", found("I'll pay you back on the 15th").what);
    }

    @Test
    public void amountsBecomeRupees() {
        PromiseExtractor.Found f = found("Rs 5000 naalaiku transfer panren");
        assertEquals(Kind.PAY, f.kind);
        assertEquals("Rs 5,000", f.thing);
        assertEquals("pay Rs 5,000", f.what);
        assertEquals(day(11, 12, 19), f.due.at);
        assertEquals("Rs 12,500", found("I'll transfer 12500 rupees by friday").thing);
    }

    @Test
    public void tanglish() {
        PromiseExtractor.Found f = found("naalaiku anupuren");
        assertEquals(Kind.SEND, f.kind);
        assertTrue(f.tanglish);
        assertEquals(day(11, 12, 19), f.due.at);
        PromiseExtractor.Found doc = found("document velli kulla send panren");
        assertEquals("the document", doc.thing);
        assertEquals(day(11, 13, 19), doc.due.at);
        assertEquals(Kind.CALL, found("evening call panren").kind);
        assertEquals(Kind.PAY, found("5th kulla payment pannuren").kind);
        PromiseExtractor.Found call = found("ok da naalaiku 5 manikku call panren");
        assertEquals(Kind.CALL, call.kind);
        assertEquals(LocalDateTime.of(2026, 11, 12, 17, 0), call.due.at);
    }

    @Test
    public void tamilScript() {
        PromiseExtractor.Found f = found("நாளைக்கு அனுப்புறேன்");
        assertEquals(Kind.SEND, f.kind);
        assertTrue(f.tamilScript);
        assertEquals(day(11, 12, 19), f.due.at);
        assertEquals(Kind.CALL, found("சாயங்காலம் கால் பண்றேன்").kind);
    }

    @Test
    public void questionsAndRequestsAreNotPromises() {
        none("can you send it by friday?");
        none("please pay by 5th");
        none("Could you call me tomorrow");
        none("Hi, how are you?");
        none("When will you send it");
    }

    @Test
    public void refusalsPastAndOthersAreNotPromises() {
        none("I won't be able to send it today");
        none("anupa maaten");
        none("I sent it");
        none("he will send it");
        none("Your payment is due by 5th");
        none("I'll be there by 6");
    }

    @Test
    public void undatedPromisesGetADefault() {
        PromiseExtractor.Found f = found("I'll send the invoice");
        assertTrue(f.due.vague);
        assertEquals(day(11, 12, 19), f.due.at);
        PromiseExtractor.Found call = found("will call you back");
        assertEquals(Kind.CALL, call.kind);
        assertEquals(LocalDateTime.of(2026, 11, 11, 13, 0), call.due.at);
    }

    @Test
    public void vagueLater() {
        PromiseExtractor.Found f = found("Will ping you later");
        assertTrue(f.due.vague);
    }

    @Test
    public void secondSentenceHoldsThePromise() {
        PromiseExtractor.Found f = found("Hey! Got your message. I'll send the slides by tomorrow evening.");
        assertEquals("the slides", f.thing);
        assertEquals(day(11, 12, 19), f.due.at);
    }

    @Test
    public void emptyAndHuge() {
        none("");
        none(null);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 60; i++) b.append("I'll send it tomorrow. ");
        none(b.toString());
    }
}
