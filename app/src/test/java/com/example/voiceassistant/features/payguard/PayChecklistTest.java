package com.example.voiceassistant.features.payguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PayChecklistTest {
    private static PayChecklist.Facts facts(boolean acc, boolean overlay, boolean bubble, boolean dev, boolean usb,
                                            boolean stepAside, String app) {
        return new PayChecklist.Facts(acc, overlay, bubble, dev, usb, stepAside, app);
    }

    @Test
    public void nothingOnSaysSoAndAsksForTheError() {
        String s = PayChecklist.build(facts(false, false, false, false, false, false, null), false);
        assertTrue(s.startsWith("Nothing from Jarvis"));
        assertTrue(s.contains("exact error text"));
        assertFalse(s.contains("switch"));
    }

    @Test
    public void nothingOnNamesTheAppWhenKnown() {
        String s = PayChecklist.build(facts(false, false, false, false, false, false, "Google Pay"), false);
        assertTrue(s.startsWith("Nothing from Jarvis that I can see should block payments for Google Pay"));
    }

    @Test
    public void screenReadingOnWithoutStepAsideSaysSwitchItOff() {
        String s = PayChecklist.build(facts(true, false, false, false, false, false, null), false);
        assertTrue(s.contains("screen reading, the accessibility service, is on. Switch it off before you pay."));
        assertTrue(s.endsWith("The steps are in the payment apps guide."));
    }

    @Test
    public void stepAsideOnMeansJarvisSwitchesScreenReadingOffItself() {
        String s = PayChecklist.build(facts(true, false, false, false, false, true, null), false);
        assertTrue(s.contains("I switch it off myself when a payment app opens"));
    }

    @Test
    public void itemsFollowTheOrderTheOwnerSwitchesThemOff() {
        String s = PayChecklist.build(facts(true, true, true, true, true, false, "PhonePe"), false);
        int acc = s.indexOf("screen reading");
        int overlay = s.indexOf("draw over other apps");
        int bubble = s.indexOf("floating Jarvis bubble");
        int dev = s.indexOf("Developer options");
        int usb = s.indexOf("USB debugging");
        assertTrue(acc > 0 && acc < overlay && overlay < bubble && bubble < dev && dev < usb);
        assertTrue(s.startsWith("Right now, these are on for PhonePe."));
    }

    @Test
    public void usbDebuggingSaysTurnOffAfterTesting() {
        String s = PayChecklist.build(facts(false, false, false, false, true, false, null), false);
        assertTrue(s.contains("USB debugging is on. Turn it off after testing."));
    }

    @Test
    public void tamilReplyIsTamilAndNeverEmpty() {
        String none = PayChecklist.build(facts(false, false, false, false, false, false, null), true);
        assertFalse(none.isEmpty());
        assertFalse(none.contains("Nothing from Jarvis"));
        String some = PayChecklist.build(facts(true, false, true, false, false, false, null), true);
        assertTrue(some.contains("மிதக்கும்"));
        assertFalse(some.contains("Jarvis"));
    }

    @Test
    public void itemsListIsEmptyWhenNothingBlocks() {
        assertEquals(0, PayChecklist.items(facts(false, false, false, false, false, true, null), false).size());
        assertEquals(1, PayChecklist.items(facts(false, false, false, false, true, true, null), false).size());
    }
}
