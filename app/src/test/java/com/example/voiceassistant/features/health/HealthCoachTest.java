package com.example.voiceassistant.features.health;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.os.Looper;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.time.Duration;

/** The eye break counts out loud; the water check-in logs a glass or checks back. */
@RunWith(RobolectricTestRunner.class)
public class HealthCoachTest {
    @Test
    public void eyeBreakCountsTwentySeconds() {
        FakeConversation c = new FakeConversation(RuntimeEnvironment.getApplication());
        HealthCoach.countdown(c, false);
        assertTrue(c.last(), c.last().contains("I'm counting 20 seconds"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertTrue(c.last(), c.last().startsWith("Ten more seconds"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertTrue(c.last(), c.last().startsWith("Twenty seconds are over. Well done! Now you can continue with your work."));
    }

    @Test
    public void waterYesLogsAGlass() {
        Application app = RuntimeEnvironment.getApplication();
        FakeConversation c = new FakeConversation(app);
        int before = HealthStore.waterToday(app);
        assertTrue(HealthCoach.waterAnswer(c, app, "yes I drank", false));
        assertEquals(before + 1, HealthStore.waterToday(app));
        assertTrue(c.last(), c.last().startsWith("Great, I've noted it."));
    }

    @Test
    public void waterNoAsksToDrinkAndChecksBack() {
        Application app = RuntimeEnvironment.getApplication();
        FakeConversation c = new FakeConversation(app);
        assertTrue(HealthCoach.waterAnswer(c, app, "no not yet", false));
        assertTrue(c.last(), c.last().contains("I'll check back with you in 5 minutes"));
    }
}
