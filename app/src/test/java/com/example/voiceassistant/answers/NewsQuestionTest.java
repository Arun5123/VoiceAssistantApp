package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class NewsQuestionTest {
    @Test
    public void winQuestionsSearchForTheFinal() {
        assertEquals("ipl final won", AnswerEngine.newsSearchTerms("Who won the latest IPL?", Arrays.asList("won", "ipl")));
        assertEquals("won ipl final", AnswerEngine.newsSearchTerms("who won the ipl final", Arrays.asList("won", "ipl", "final")));
        assertEquals("petrol price chennai",
                AnswerEngine.newsSearchTerms("What is the petrol price in chennai?", Arrays.asList("petrol", "price", "chennai")));
    }

    @Test
    public void winQuestionsNeedAResultHeadline() {
        String q = "Who won the latest IPL?";
        assertTrue(AnswerEngine.fitsWinQuestion(q, "Royal Challengers Bengaluru beat Gujarat Titans in final to win IPL 2026 title"));
        assertFalse(AnswerEngine.fitsWinQuestion(q, "Mumbai Indians Name 2-Time IPL Winner With KKR And CSK As Batting Coach"));
        assertFalse(AnswerEngine.fitsWinQuestion(q, "Home comfort vs championship pedigree as GT and RCB collide in IPL 2026 final"));
        assertTrue(AnswerEngine.fitsWinQuestion("What is the petrol price in chennai?", "Petrol price unchanged in Chennai"));
    }
}
