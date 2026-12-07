package com.example.voiceassistant.features.perms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SecureListTest {
    private static final String ME = "com.example.voiceassistant/com.example.voiceassistant.services.AssistantAccessibilityService";
    private static final String OTHER = "com.other.app/com.other.app.Svc";

    @Test
    public void emptyOrNullGivesJustMine() {
        assertEquals(ME, SecureList.merge(null, ME));
        assertEquals(ME, SecureList.merge("", ME));
        assertEquals(ME, SecureList.merge("   ", ME));
        assertEquals(ME, SecureList.merge("null", ME));
    }

    @Test
    public void keepsOthersAndAppendsOnce() {
        String merged = SecureList.merge(OTHER, ME);
        assertEquals(OTHER + ":" + ME, merged);
        assertEquals(merged, SecureList.merge(merged, ME));
    }

    @Test
    public void noDuplicateWhenTheShortFormIsStored() {
        String shortMe = "com.example.voiceassistant/.services.AssistantAccessibilityService";
        assertTrue(SecureList.contains(OTHER + ":" + shortMe, ME));
        assertEquals(OTHER + ":" + shortMe, SecureList.merge(OTHER + ":" + shortMe, ME));
    }

    @Test
    public void neverRemovesAnything() {
        String three = "a/a.A:b/b.B:" + OTHER;
        String merged = SecureList.merge(three, ME);
        assertTrue(merged.startsWith(three));
        assertTrue(merged.endsWith(ME));
    }

    @Test
    public void trailingColonIsTidied() {
        assertEquals(OTHER + ":" + ME, SecureList.merge(OTHER + ":", ME));
    }

    @Test
    public void containsIsExactNotSubstring() {
        assertFalse(SecureList.contains("com.example.voiceassistant/com.example.voiceassistant.services.AssistantAccessibilityServiceX", ME));
        assertFalse(SecureList.contains(null, ME));
    }
}
