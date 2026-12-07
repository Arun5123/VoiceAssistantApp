package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;

public class AssistTextTest {
    @Test
    public void correctsDictatedEnglish() {
        assertEquals("I will come tomorrow.", TextPolisher.correct("i will will come tmrw"));
        assertEquals("Can you send me the file?", TextPolisher.correct("can u send me the file"));
        assertEquals("I'm in an office meeting.", TextPolisher.correct("im in a office meeting"));
        assertEquals("Okay, thanks.", TextPolisher.correct("ok, thx"));
    }

    @Test
    public void tamilOnlyGetsPunctuation() {
        assertEquals("நான் நாளை வருவேன்.", TextPolisher.correct("நான்  நாளை வருவேன்"));
    }

    @Test
    public void politeAndCasualVariants() {
        assertEquals("Could you please send me the report?", TextPolisher.polite("send me the report"));
        assertEquals("Can you send me the report?", TextPolisher.casual("Could you please send me the report?"));
        assertEquals("அனுப்புங்க.", TextPolisher.polite("அனுப்பு"));
    }

    @Test
    public void suggestsRepliesByMessageType() {
        assertTrue(ReplySuggester.suggest("Where are you?", false).get(0).contains("on my way"));
        assertTrue(ReplySuggester.suggest("Can you call me?", false).get(0).startsWith("Sure"));
        assertEquals("பரவாயில்லை!", ReplySuggester.suggest("ரொம்ப நன்றி", true).get(0));
        assertEquals(3, ReplySuggester.suggest("Are you coming today?", false).size());
    }

    private static Calendar day(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m, d, h, min, 0);
        return c;
    }

    @Test
    public void parsesEventDates() {
        Calendar now = day(2026, Calendar.OCTOBER, 30, 10, 0); // a Friday
        Calendar t = Calendar.getInstance();

        t.setTimeInMillis(DateParser.parseDateTime("meeting with ravi tomorrow at 3 pm", now.getTimeInMillis()));
        assertEquals(31, t.get(Calendar.DAY_OF_MONTH));
        assertEquals(15, t.get(Calendar.HOUR_OF_DAY));

        t.setTimeInMillis(DateParser.parseDateTime("dentist on monday at 10:30 am", now.getTimeInMillis()));
        assertEquals(Calendar.NOVEMBER, t.get(Calendar.MONTH));
        assertEquals(2, t.get(Calendar.DAY_OF_MONTH));
        assertEquals(30, t.get(Calendar.MINUTE));

        t.setTimeInMillis(DateParser.parseDateTime("party on 5th november at 7 pm", now.getTimeInMillis()));
        assertEquals(5, t.get(Calendar.DAY_OF_MONTH));

        assertEquals("meeting with ravi at 3 pm", DateParser.stripDateWords("meeting with ravi tomorrow at 3 pm"));
    }

    @Test
    public void interpretsInboxDateLabels() {
        Calendar today = day(2026, Calendar.OCTOBER, 30, 10, 0); // Friday
        assertEquals(0, EmailDates.daysAgo("9:41 AM", today));
        assertEquals(1, EmailDates.daysAgo("Yesterday", today));
        assertEquals(1, EmailDates.daysAgo("Oct 29", today));
        assertEquals(29, EmailDates.daysAgo("1 Oct", today));
        assertEquals(3, EmailDates.daysAgo("Tue", today));
        assertEquals(10, EmailDates.daysAgo("20/10/2026", today));
        assertEquals(-1, EmailDates.daysAgo("Meeting notes", today));
    }
}
