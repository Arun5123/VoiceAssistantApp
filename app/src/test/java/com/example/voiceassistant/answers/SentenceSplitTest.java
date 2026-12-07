package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

public class SentenceSplitTest {
    @Test
    public void shortFinalWordsEndSentences() {
        List<String> s = SentenceRanker.sentences("Canberra is the capital of Australia. It is situated within the territory "
                + "and is the territory's primate city. The territory is located in southeastern Australia.");
        assertEquals(3, s.size());
        assertEquals("Canberra is the capital of Australia.", s.get(0));
    }

    @Test
    public void abbreviationsAndInitialsDoNot() {
        List<String> s = SentenceRanker.sentences("The talk was given by Dr. Abdul Kalam at St. Joseph's College. "
                + "It was attended by J. K. Rowling and many U.S. visitors from abroad.");
        assertEquals(2, s.size());
    }

    @Test
    public void wikipediaSentencesReadNaturallyAfterThePrefix() {
        assertEquals("the tower is 330 metres tall.", AnswerEngine.lowerFirstWord("The tower is 330 metres tall."));
        assertEquals("Chennai is on the coast.", AnswerEngine.lowerFirstWord("Chennai is on the coast."));
        assertEquals("Theodore was a king.", AnswerEngine.lowerFirstWord("Theodore was a king."));
    }
}
