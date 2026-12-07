package com.example.voiceassistant.features.lockscreen;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LockScreenFeatureTest {
    private final LockScreenFeature f = new LockScreenFeature();

    @Test
    public void matchesItsOwnPhrases() {
        for (String c : new String[]{"read messages on the lock screen", "turn on reading messages on the lock screen",
                "read my messages when the phone is locked", "stop reading messages on the lock screen",
                "turn off lock screen reading", "is lock screen reading on", "what can you do on the lock screen",
                "can you read messages on the lock screen"}) {
            assertTrue(c, f.matches(c));
        }
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String c : new String[]{"read my messages", "lock my phone", "lock the screen", "turn off voice lock",
                "read this chat", "what time is it", "change the lock screen wallpaper", "any messages"}) {
            assertFalse(c, f.matches(c));
        }
    }
}
