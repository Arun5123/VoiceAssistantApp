package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RainArticleTest {
    @Test
    public void anBeforeVowelSounds() {
        assertEquals("an", AnswerEngine.aOrAn(8));
        assertEquals("an", AnswerEngine.aOrAn(18));
        assertEquals("an", AnswerEngine.aOrAn(80));
        assertEquals("an", AnswerEngine.aOrAn(11));
        assertEquals("a", AnswerEngine.aOrAn(1));
        assertEquals("a", AnswerEngine.aOrAn(20));
        assertEquals("a", AnswerEngine.aOrAn(100));
    }
}
