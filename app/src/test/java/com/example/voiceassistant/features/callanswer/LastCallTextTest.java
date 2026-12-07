package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LastCallTextTest {
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void noCallYetSaysSo() {
        assertEquals("Jarvis hasn't answered a call yet.", LastCallText.summary("", 0, NOW, false, "", "", false));
        assertFalse(LastCallText.hasDetails(""));
        assertFalse(LastCallText.hasDetails(null));
    }

    @Test
    public void summaryIsPlainWordsWithoutTheDeveloperLine() {
        String diag = "answered=ok speakerOn=ok volumeSet=ok ttsStarted=ok ttsDone=ok micHeard=ok textLen=23 ended=ok";
        String s = LastCallText.summary("Ravi", NOW - 5 * 60_000L, NOW, true, "please call back", diag, false);
        assertEquals("Last answered call: Ravi, 5 minutes ago. They left a message.", s);
        assertFalse(s.contains("="));
        assertTrue(LastCallText.hasDetails(diag));
    }

    @Test
    public void unknownCallerAndSilence() {
        assertEquals("Last answered call: an unknown number, 2 hours ago. They didn't say anything.",
                LastCallText.summary(" ", NOW - 125 * 60_000L, NOW, false, "", "answered=ok", false));
    }

    @Test
    public void soundWithoutWordsIsNotCalledAMessage() {
        // Phone 2026-12-02: micHeard=ok textLen=0 was shown as "They left a message".
        assertEquals("Last answered call: Ravi, 4 hours ago. They spoke, but no words were caught.",
                LastCallText.summary("Ravi", NOW - 4 * 3_600_000L, NOW, true, "", "micHeard=ok textLen=0", false));
    }

    @Test
    public void agoWording() {
        assertEquals("just now", LastCallText.ago(NOW - 10_000L, NOW, false));
        assertEquals("1 minute ago", LastCallText.ago(NOW - 60_000L, NOW, false));
        assertEquals("1 day ago", LastCallText.ago(NOW - 24 * 3_600_000L, NOW, false));
        assertEquals("", LastCallText.ago(0, NOW, false));
        assertEquals("", LastCallText.ago(NOW + 1000, NOW, false));
    }

    @Test
    public void tamilHasNoEnglishLeftOver() {
        String s = LastCallText.summary("ரவி", NOW - 3 * 60_000L, NOW, true, "திரும்ப அழை", "answered=ok", true);
        assertEquals("கடைசி அழைப்பு: ரவி, 3 நிமிடங்களுக்கு முன். அவர்கள் செய்தி சொன்னார்கள்.", s);
    }
}
