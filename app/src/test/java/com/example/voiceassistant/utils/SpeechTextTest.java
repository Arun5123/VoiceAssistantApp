package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class SpeechTextTest {
    @Test
    public void splitsLongTextAtSentenceBoundaries() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 40; i++) sb.append("This is sentence number ").append(i).append(". ");
        List<String> chunks = SpeechProcessor.splitForTts(sb.toString(), 200);
        assertTrue(chunks.size() > 1);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= 201);
            assertTrue(chunk.endsWith("."));
        }
    }

    @Test
    public void shortTextIsOneChunk() {
        assertEquals(1, SpeechProcessor.splitForTts("Hello there.", 200).size());
    }

}
