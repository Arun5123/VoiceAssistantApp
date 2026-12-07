package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AnswerCheckTest {
    @Test
    public void answersAboutTheSubjectAreGrounded() {
        assertEquals(AnswerCheck.Verdict.GROUNDED, AnswerCheck.check("Who founded Infosys?",
                "Infosys was founded in 1981 by N. R. Narayana Murthy and six other engineers."));
        assertEquals(AnswerCheck.Verdict.GROUNDED, AnswerCheck.check("What is the capital of Australia?",
                "The capital of Australia is Canberra."));
        assertEquals(AnswerCheck.Verdict.GROUNDED, AnswerCheck.check("photosynthesis",
                "Photosynthesis is the process by which plants convert light energy into chemical energy."));
    }

    @Test
    public void answersAboutSomethingElseAreUnsure() {
        assertEquals(AnswerCheck.Verdict.UNSURE, AnswerCheck.check("Who founded Infosys?",
                "Wipro is an Indian multinational corporation that provides IT services."));
        assertEquals(AnswerCheck.Verdict.UNSURE, AnswerCheck.check("What is the population of Madurai?",
                "Chennai is the capital city of Tamil Nadu."));
    }
}
