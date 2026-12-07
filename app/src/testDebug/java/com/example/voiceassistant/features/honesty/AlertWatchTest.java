package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** After N failed polls one notice, not one per poll; a good poll ends the outage. */
public class AlertWatchTest {
    @Before
    public void setUp() {
        AlertWatch.resetForTests();
    }

    @After
    public void tearDown() {
        AlertWatch.resetForTests();
    }

    @Test
    public void theNoticeComesOnTheNthFailedPollInARowAndOnlyOnce() {
        for (int i = 1; i < AlertWatch.N; i++) assertFalse("poll " + i, AlertWatch.pollFailed());
        assertTrue("poll " + AlertWatch.N, AlertWatch.pollFailed());
        for (int i = 0; i < 10; i++) assertFalse("never again during the same outage", AlertWatch.pollFailed());
    }

    @Test
    public void aGoodPollResetsTheCountAndAllowsANoticeInTheNextOutage() {
        AlertWatch.pollFailed();
        AlertWatch.pollFailed();
        AlertWatch.pollOk();
        assertEquals(0, AlertWatch.failedInARow());
        assertFalse(AlertWatch.pollFailed());
        assertFalse(AlertWatch.pollFailed());
        assertTrue(AlertWatch.pollFailed());
        AlertWatch.pollOk();
        AlertWatch.pollFailed();
        AlertWatch.pollFailed();
        assertTrue("a second outage is announced again", AlertWatch.pollFailed());
    }

    @Test
    public void theNoticeSaysAlertsAreNotWorkingInBothLanguages() {
        assertTrue(AlertWatch.notice(false).startsWith("Price alerts are not working right now"));
        assertTrue(AlertWatch.notice(true).contains("எச்சரிக்கைகள்"));
        assertFalse(AlertWatch.notice(false).toLowerCase().contains("sir"));
    }
}
