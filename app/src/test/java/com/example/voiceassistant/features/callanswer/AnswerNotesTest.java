package com.example.voiceassistant.features.callanswer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AnswerNotesTest {
    @Test
    public void lineMatchesTheCallNotesFormat() {
        assertEquals("1000\t25\tRavi\t+9198\tJarvis answered.\n", AnswerNotes.line(1000, 25, "Ravi", "+9198", "Jarvis answered."));
        assertEquals("1000\t5\t\t\ta b\n", AnswerNotes.line(1000, 5, null, null, "a\tb"));
    }

    @Test
    public void newestThreeHundredKept() {
        String s = "";
        for (int i = 0; i < 305; i++) s = AnswerNotes.append(s, AnswerNotes.line(i, 1, "", "", "n" + i));
        String[] lines = s.split("\n");
        assertEquals(AnswerNotes.MAX, lines.length);
        assertTrue(lines[0].startsWith("5\t"));
        assertTrue(lines[299].startsWith("304\t"));
    }
}
