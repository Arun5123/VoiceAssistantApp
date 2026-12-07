package com.example.voiceassistant.features.diary;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class JournalTest {
    /** Tuesday 10 November 2026, 9 PM. */
    private static long now() {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, 21, 0, 0);
        return c.getTimeInMillis();
    }

    private static long day(int dayOfMonth) {
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, dayOfMonth, 21, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void scoresMoodInEnglishTamilAndTanglish() {
        assertEquals(Diary.Mood.GOOD, Diary.mood("Had a great day, finished the project and enjoyed dinner"));
        assertEquals(Diary.Mood.LOW, Diary.mood("Very tired and stressed, the meeting was terrible"));
        assertEquals(Diary.Mood.LOW, Diary.mood("It was not very good today"));
        assertEquals(Diary.Mood.GOOD, Diary.mood("not bad at all"));
        assertEquals(Diary.Mood.GOOD, Diary.mood("இன்று ரொம்ப சந்தோஷமாக இருந்தது"));
        assertEquals(Diary.Mood.LOW, Diary.mood("வேலையில் ரொம்ப டென்ஷன், தலைவலி"));
        assertEquals(Diary.Mood.LOW, Diary.mood("இன்று நல்லா இல்லை"));
        assertEquals(Diary.Mood.LOW, Diary.mood("office la semma tension, romba kashtam"));
        assertEquals(Diary.Mood.OKAY, Diary.mood("Went to the office and came back"));
        assertEquals(5, MoodWords.score("amazing wonderful happy day"));
        assertEquals(1, MoodWords.score("sad tired and stressed, terrible"));
    }

    @Test
    public void findsTopics() {
        assertEquals(Arrays.asList("work", "family"), MoodWords.topics("Long meeting with my boss, then dinner with Amma"));
        assertEquals(Arrays.asList("work"), MoodWords.topics("வேலையில் டென்ஷன்"));
        assertTrue(MoodWords.topics("just a quiet day").isEmpty());
    }

    @Test
    public void summarisesTheWeek() {
        List<Diary.Entry> week = Arrays.asList(
                new Diary.Entry(day(8), "lovely lunch with family", Diary.Mood.GOOD, 4),
                new Diary.Entry(day(9), "good walk, nice day", Diary.Mood.GOOD, 4),
                new Diary.Entry(day(10), "stressed, the client meeting at work went badly", Diary.Mood.LOW, 2),
                new Diary.Entry(day(6), "great day, finished the project", Diary.Mood.GOOD, 5));
        String s = WeekSummary.summarise(week, false);
        assertTrue(s, s.startsWith("Mostly good this week."));
        assertTrue(s, s.contains("Tuesday was stressful — you mentioned work."));
        assertTrue(s, s.contains("Friday was great"));
        String ta = WeekSummary.summarise(week, true);
        assertTrue(ta, ta.contains("செவ்வாய் கடினமான நாள் — வேலை பற்றி சொன்னீர்கள்."));
        assertTrue(WeekSummary.summarise(Arrays.asList(), false).startsWith("You haven't written"));
    }

    @Test
    public void parsesJournalCommands() {
        JournalCommands.Command c = JournalCommands.parse("ask me about my day at 9 pm", now());
        assertEquals(JournalCommands.Kind.ON, c.kind);
        assertArrayEquals(new int[]{21, 0}, c.time);
        c = JournalCommands.parse("ask me how my day went every evening at 9:30", now());
        assertArrayEquals(new int[]{21, 30}, c.time);
        assertArrayEquals(new int[]{22, 0}, JournalCommands.parse("journal prompt at 10", now()).time);
        assertNull(JournalCommands.parse("start the journal", now()).time);
        assertEquals(JournalCommands.Kind.OFF, JournalCommands.parse("stop the journal", now()).kind);
        assertEquals(JournalCommands.Kind.OFF, JournalCommands.parse("stop asking about my day", now()).kind);
        assertEquals(JournalCommands.Kind.OFF, JournalCommands.parse("no more evening check ins", now()).kind);
        assertNull(JournalCommands.parse("ask me about my day at the office", now()));
        assertNull(JournalCommands.parse("journal entry today was fine", now()));
    }

    @Test
    public void parsesWhatDidIWrite() {
        JournalCommands.Command c = JournalCommands.parse("what did i write last sunday", now());
        assertEquals(JournalCommands.Kind.WROTE, c.kind);
        Calendar from = Calendar.getInstance();
        from.setTimeInMillis(c.range[0]);
        assertEquals(8, from.get(Calendar.DAY_OF_MONTH));
        assertNotNull(JournalCommands.parse("what did i write in my diary yesterday", now()));
        assertNotNull(JournalCommands.parse("what did i say in my journal on 3 november", now()));
        assertNotNull(JournalCommands.parse("what did i write in my diary", now()));
        assertNull(JournalCommands.parse("what did i say yesterday", now()));
        assertNull(JournalCommands.parse("what did i write to ravi yesterday", now()));
    }

    @Test
    public void asksOneGentleFollowUp() {
        assertEquals("That sounds tough. What happened with work?", JournalCommands.followUp("work was so stressful")[1]);
        assertEquals("That's lovely! What was the best part?", JournalCommands.followUp("it was a great day")[1]);
        assertEquals("Anything from today you'd like to remember?", JournalCommands.followUp("went to the shop")[1]);
        assertTrue(JournalCommands.nothingMore("nothing much"));
        assertFalse(JournalCommands.nothingMore("i also met ravi"));
        assertEquals("9:30 PM", JournalCommands.clock(21, 30));
    }

    @Test
    public void diaryFeatureMatchesJournalCommands() {
        DiaryFeature f = new DiaryFeature();
        assertTrue(f.matches("ask me about my day at 9 pm"));
        assertTrue(f.matches("stop the journal"));
        assertTrue(f.matches("what did i write last sunday"));
        assertTrue(f.matches("how was my week"));
        assertFalse(f.matches("what did i say"));
    }
}
