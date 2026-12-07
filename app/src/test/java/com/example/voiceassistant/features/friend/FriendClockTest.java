package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.DialogueHarness;

import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Batch 12 decision 12, end to end: "I have an interview tomorrow" is stored AND followed up at 7:10 PM the next day,
 * once. The friend feature dates events and counts its rate limit on JarvisClock (as FriendNudges and the
 * dialogue harness do), so the follow-up is shown to fire on a fake day far from the real one.
 */
public class FriendClockTest {
    @Before
    public void needsTheFakeClock() {
        // the fake clock exists in the debug variant only (and in the JVM kit)
        Assume.assumeTrue(DialogueHarness.Clock.available());
    }

    @After
    public void realTime() {
        DialogueHarness.Clock.clear();
    }

    private static void at(LocalDateTime t) {
        DialogueHarness.Clock.setForTests(t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    }

    @Test
    public void interviewTomorrowIsStoredOnTheClockDayAndFollowedUpNextEveningOnce() {
        // 40 days before today, so the real date and the clock's date never agree.
        LocalDate day0 = LocalDate.now().minusDays(40);
        at(day0.atTime(18, 0));
        Phone p = new Phone();
        String r = p.say("I have an interview tomorrow");
        assertTrue(r, r.toLowerCase().contains("interview"));
        LifeEvent stored = null;
        for (LifeEvent e : FriendStore.book(p.ctx).all()) if (e.kind == LifeEvent.Kind.INTERVIEW) stored = e;
        assertNotNull("interview stored", stored);
        assertEquals("dated on the clock's tomorrow", day0.plusDays(1).toString(), stored.date);

        // the morning of the interview: no evening follow-up yet
        at(day0.plusDays(1).atTime(8, 40));
        assertFalse("not before the interview evening", FriendNudges.eveningInto(p.ctx, p.conv));

        at(day0.plusDays(1).atTime(19, 10));
        assertTrue("the 7:10 PM follow-up fires", FriendNudges.eveningInto(p.ctx, p.conv));
        assertTrue(p.conv.last(), p.conv.last().toLowerCase().contains("interview"));
        assertTrue("it waits for the answer", p.conv.waiting());
        p.say("it went really well");

        at(day0.plusDays(2).atTime(19, 10));
        assertFalse("never asked again", FriendNudges.eveningInto(p.ctx, p.conv));
    }

    @Test
    public void theFollowUpRateLimitReadsTheSameClock() {
        LocalDate day0 = LocalDate.now().minusDays(30);
        at(day0.atTime(9, 0));
        Phone p = new Phone();
        FriendStore.record(p.ctx, Budget.Kind.FOLLOW_UP);
        assertFalse("just used", FriendStore.allowed(p.ctx, Budget.Kind.FOLLOW_UP));
        at(day0.plusDays(1).atTime(19, 10));
        assertTrue("a day later on the clock it is allowed again", FriendStore.allowed(p.ctx, Budget.Kind.FOLLOW_UP));
    }
}
