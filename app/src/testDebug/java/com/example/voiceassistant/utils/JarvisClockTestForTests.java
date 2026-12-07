package com.example.voiceassistant.utils;

import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/**
 * The JVM-only fake clock must stay set until {@link JarvisClock#clear()}. Its expiry used to be computed as
 * real + (Long.MAX_VALUE - real), which wrapped to a negative value whenever a millisecond ticked between the two
 * reads: the override then looked expired and every test silently read the real wall clock (JOURNEY-EASY failed only
 * on the unlucky runs).
 */
public class JarvisClockTestForTests {
    @After
    public void tearDown() {
        JarvisClock.clear();
    }

    @Test
    public void aTestTimeStaysSetAcrossRealMilliseconds() throws Exception {
        long target = System.currentTimeMillis() + 8L * 24 * 3_600_000L;
        JarvisClock.setForTests(target);
        Thread.sleep(5); // the delay that used to make the wrapped expiry look already past
        assertTrue("setForTests must stay active until clear()", JarvisClock.isActive());
        assertTrue("the fake now drifted: " + JarvisClock.millis(), Math.abs(JarvisClock.millis() - target) < 100);
    }
}
