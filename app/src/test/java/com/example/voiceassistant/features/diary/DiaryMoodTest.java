package com.example.voiceassistant.features.diary;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class DiaryMoodTest {
    @Test
    public void readsTheMood() {
        assertEquals(Diary.Mood.GOOD, Diary.mood("Had a great day, finished the project and enjoyed dinner with family"));
        assertEquals(Diary.Mood.LOW, Diary.mood("Very tired and stressed, the meeting was terrible"));
        assertEquals(Diary.Mood.LOW, Diary.mood("It was not good today"));
        assertEquals(Diary.Mood.OKAY, Diary.mood("Went to the office and came back"));
    }
}
