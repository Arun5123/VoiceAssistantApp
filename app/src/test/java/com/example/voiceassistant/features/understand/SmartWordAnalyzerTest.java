package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class SmartWordAnalyzerTest {
    private FakeConversation conv;
    private List<String> routed;
    private int webSearches;

    @Before
    public void setUp() {
        Understand.resetForTests();
        conv = new FakeConversation();
        routed = new ArrayList<>();
        webSearches = 0;
    }

    @After
    public void tearDown() {
        Understand.resetForTests();
    }

    @Test
    public void scrapsConversationalNoiseForWebQuestions() {
        assertEquals("what is the capital of france",
                SmartWordAnalyzer.scrapForWeb("hey jarvis can you please tell me roughly what is the capital of france actually"));
        assertEquals("explain photosynthesis",
                SmartWordAnalyzer.scrapForWeb("could you kindly explain photosynthesis for me please"));
    }

    @Test
    public void scrapsFluffAndAsksConfirmationBeforeRunning() {
        String messy = "hey jarvis can you please check if there are any pending bills for me right now";
        SmartWordAnalyzer.Analysis a = SmartWordAnalyzer.analyze(messy);
        assertNotNull("should match bills from scraped combination", a);
        assertEquals(1, a.commands.size());
        assertTrue("got: " + a.displayCommand(), a.displayCommand().contains("bill"));

        assertTrue(Understand.fallback(conv, Understand.asRouted(messy), routed::add, () -> webSearches++));
        assertTrue("must confirm before executing", routed.isEmpty());
        assertNotNull(conv.question);
        assertTrue(conv.question.startsWith("Did you mean:"));

        assertTrue(conv.answer("yes"));
        assertEquals(1, routed.size());
        assertEquals(0, webSearches);
    }

    @Test
    public void splitsSafeCompoundClausesAndConfirmsBoth() {
        String compound = "hey jarvis turn on the flashlight please and also check battery health";
        SmartWordAnalyzer.Analysis a = SmartWordAnalyzer.analyze(compound);
        assertNotNull(a);
        assertEquals("got: " + a.commands, 2, a.commands.size());

        assertTrue(Understand.fallback(conv, Understand.asRouted(compound), routed::add, () -> webSearches++));
        assertTrue(routed.isEmpty());
        assertTrue(conv.question.contains(" and "));
        assertTrue(conv.answer("yes"));
        assertEquals(2, routed.size());
    }

    @Test
    public void neverSplitsDictatedMessages() {
        List<String> clauses = SmartWordAnalyzer.splitClauses("send a message to ravi saying buy milk and bread");
        assertEquals(1, clauses.size());
    }

    @Test
    public void rejectingConfirmationDoesNotRunCommand() {
        String messy = "hey jarvis please check if any apps are unused on my device";
        assertTrue(Understand.fallback(conv, Understand.asRouted(messy), routed::add, () -> webSearches++));
        assertNotNull(conv.question);
        assertTrue(conv.answer("no"));
        assertTrue(routed.isEmpty());
        assertFalse(conv.said.isEmpty());
    }

    @Test
    public void generalKnowledgeQuestionsAreNeverHijacked() {
        List<String> hijacked = new ArrayList<>();
        for (String q : GeneralKnowledgeTest.QUESTIONS) {
            String routedQ = Probe.prepare(q);
            if (!Probe.firstMatch(routedQ).equals("-") || Probe.builtInHandles(routedQ)) continue;
            SmartWordAnalyzer.Analysis a = SmartWordAnalyzer.analyze(routedQ);
            if (a != null) hijacked.add(q + " -> " + a.displayCommand() + " (" + a.score + ")");
        }
        assertTrue("Hijacked general knowledge: " + hijacked, hijacked.isEmpty());
    }
}
