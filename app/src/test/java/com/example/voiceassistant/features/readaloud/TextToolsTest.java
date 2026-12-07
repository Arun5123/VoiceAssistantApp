package com.example.voiceassistant.features.readaloud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class TextToolsTest {

    private static final String EMAIL = "Hi Arun,\n\nHope you are doing well. The quarterly review meeting has moved to Thursday 14 November at 3 pm. "
            + "We will go through the sales numbers for the south region and the new pricing. Ravi will present the marketing plan "
            + "and Priya will cover hiring. The office cafeteria will be closed that day for maintenance. Parking is available in the "
            + "basement as usual. Could you please send me the budget sheet by Wednesday evening so I can share it in advance? "
            + "The total spend so far is Rs 4,50,000 against a plan of Rs 5,00,000.\n\nThanks,\nMeena\n\nSent from my iPhone";

    @Test
    public void summaryKeepsAsksNumbersAndDates() {
        String s = Summariser.summarise(EMAIL);
        assertTrue(s, s.contains("Thursday 14 November at 3 pm"));
        assertTrue(s, s.contains("send me the budget sheet by Wednesday"));
        assertTrue(s, s.contains("4,50,000"));
        assertFalse(s, s.contains("cafeteria"));
        assertFalse(s, s.contains("Hope you"));
        assertFalse(s, s.contains("iPhone"));
    }

    @Test
    public void summaryOfShortTextIsTheText() {
        assertEquals("Reached home. Call me later.", Summariser.summarise("Reached home. Call me later"));
    }

    @Test
    public void summaryKeepsOriginalOrder() {
        String s = Summariser.summarise(EMAIL);
        assertTrue(s.indexOf("Thursday") < s.indexOf("budget sheet"));
    }

    @Test
    public void cleaningDropsLinksQuotesSignaturesAndEmoji() {
        String t = TextChunker.clean("See https://example.com/x?y=1 😀 now\n\nOn Mon, 3 Nov 2025, Ravi wrote:\n> old stuff");
        assertEquals("See a link now", t);
        assertEquals("Okay", TextChunker.clean("Okay\nSent from my iPhone"));
    }

    @Test
    public void chunksAreShortAndCoverEverything() {
        List<String> chunks = TextChunker.chunks(EMAIL, 120);
        assertTrue(chunks.size() > 3);
        StringBuilder all = new StringBuilder();
        for (String c : chunks) {
            assertTrue(c, c.length() <= 120);
            all.append(c).append(' ');
        }
        assertTrue(all.toString().contains("Could you please send me the budget sheet"));
        assertTrue(all.toString().contains("Meena."));
    }

    @Test
    public void longSentencesBreakAtCommas() {
        String s = "When you get to the station, take the second exit, walk past the bakery and the temple, turn left at the big "
                + "signal near the bank, and you'll see our gate with a blue board on your right side";
        List<String> chunks = TextChunker.chunks(s, 80);
        assertTrue(chunks.size() >= 2);
        assertTrue(chunks.get(0), chunks.get(0).endsWith(",") || chunks.get(1).startsWith("and "));
        for (String c : chunks) assertTrue(c, c.length() <= 80);
    }

    @Test
    public void sentencesAddFullStopsToLines() {
        List<String> s = TextChunker.sentences("hey\nare you coming\nok bye");
        assertEquals(3, s.size());
        assertEquals("are you coming.", s.get(1));
    }

    @Test
    public void wordCount() {
        assertEquals(5, TextChunker.wordCount("Rs 4500 paid — don't worry!"));
        assertEquals(0, TextChunker.wordCount(" … "));
    }

    @Test
    public void ago() {
        long now = 10_000_000_000L;
        assertEquals("just now", Ago.say(now - 20_000, now, false));
        assertEquals("5 minutes ago", Ago.say(now - 5 * 60_000, now, false));
        assertEquals("an hour ago", Ago.say(now - 65 * 60_000, now, false));
        assertEquals("yesterday", Ago.say(now - 30 * 3_600_000L, now, false));
        assertEquals("", Ago.say(0, now, false));
    }
}
