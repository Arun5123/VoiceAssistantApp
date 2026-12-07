package com.example.voiceassistant.features.vision;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

public class OcrTextTest {

    @Test
    public void joinsLinesAndBlocks() {
        List<List<String>> blocks = Arrays.asList(
                Arrays.asList("NO PARKING", "  AHEAD  "),
                Collections.singletonList("Violators will be"),
                Collections.singletonList("."),
                Arrays.asList("fined Rs. 500"));
        assertEquals("NO PARKING AHEAD\n\nViolators will be\n\nfined Rs. 500", OcrText.clean(blocks));
    }

    @Test
    public void mendsHyphenation() {
        assertEquals("Further information is available",
                OcrText.clean("Further informa-\ntion is available"));
        // A real dash before a capital stays.
        assertEquals("Chennai- Madurai", OcrText.clean("Chennai-\nMadurai"));
    }

    @Test
    public void dropsSpecks() {
        assertEquals("", OcrText.clean("-\n.\n|"));
        assertFalse(OcrText.hasText(OcrText.clean("~")));
        assertTrue(OcrText.hasText(OcrText.clean("Exit")));
    }

    @Test
    public void speakableAddsSentenceBreaks() {
        assertEquals("EXIT. Gate 2 this way!", OcrText.speakable("EXIT\n\nGate 2 this way!", 1500));
    }

    @Test
    public void truncatesAtSentenceOrWord() {
        String text = "First sentence here. Second sentence is a bit longer than the first one.";
        assertEquals("First sentence here.", OcrText.speakable(text, 30));
        assertTrue(OcrText.isTruncated(text, 30));
        assertFalse(OcrText.isTruncated(text, 500));
        assertEquals("alpha beta…", OcrText.truncate("alpha beta gamma delta", 14));
    }
}
