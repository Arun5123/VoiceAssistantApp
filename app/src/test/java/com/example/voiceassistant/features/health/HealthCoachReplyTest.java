package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The eye-break question: only a real "count"/"start"/"ok" starts the count; new commands pass through. */
public class HealthCoachReplyTest {
    @Test
    public void countReplies() {
        assertTrue(HealthCoach.wantsCountdown("count"));
        assertTrue(HealthCoach.wantsCountdown("ok"));
        assertTrue(HealthCoach.wantsCountdown("okay start"));
        assertTrue(HealthCoach.wantsCountdown("yes please count"));
        assertTrue(HealthCoach.wantsCountdown("start counting"));
        assertTrue(HealthCoach.wantsCountdown("சரி எண்ணு"));
    }

    @Test
    public void newCommandsAreNotACount() {
        // These used to start the countdown ("ok" inside "look"/"book", "start" inside "restart", "count" inside "account").
        assertFalse(HealthCoach.wantsCountdown("look up the weather in chennai"));
        assertFalse(HealthCoach.wantsCountdown("book a cab to the airport"));
        assertFalse(HealthCoach.wantsCountdown("restart my phone"));
        assertFalse(HealthCoach.wantsCountdown("what is my account balance"));
        assertFalse(HealthCoach.wantsCountdown(null));
    }
}
