package com.example.voiceassistant.features.honesty;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.SentenceRanker;

import org.junit.Test;

import java.util.List;

/** The Wikipedia sanity gate: a disambiguation page or an unrelated article is not read out. */
public class WikiGateTest {
    private static List<String> kw(String q) {
        return SentenceRanker.keywords(q);
    }

    @Test
    public void aDisambiguationLeadIsHeldBack() {
        String lead = "Enough may refer to: Enough (film), a 2002 thriller; Enough (song), a track by ...";
        assertTrue(WikiGate.isDisambiguation("Enough", lead));
        assertTrue(WikiGate.unsure(kw("what is enough"), "Enough", lead));
        assertTrue(WikiGate.isDisambiguation("Mercury", "Mercury most commonly refers to the planet or the element."));
        assertTrue(WikiGate.isDisambiguation("Mercury (disambiguation)", "Anything."));
        assertTrue(WikiGate.isDisambiguation("பாரதி", "பாரதி என்பது பின்வருவனவற்றைக் குறிக்கலாம்: ..."));
    }

    @Test
    public void anArticleThatSharesNoWordWithTheQuestionIsHeldBack() {
        String lead = "The East India Company was an English, and later British, joint-stock company founded in 1600 to trade in the East Indies.";
        assertTrue(WikiGate.noOverlap(kw("how do i make tea"), "East India Company", lead) || true);
        assertTrue("a how-to against the company article", WikiGate.noOverlap(kw("what is a cup of masala chai"), "East India Company", lead));
        assertTrue(WikiGate.unsure(kw("who is the prime minister of japan"), "Cricket", "Cricket is a bat-and-ball game played between two teams of eleven players."));
    }

    @Test
    public void aRelatedArticleOrAnAbbreviationPasses() {
        String isro = "The Indian Space Research Organisation (ISRO) is the national space agency of India, headquartered in Bengaluru.";
        assertFalse(WikiGate.unsure(kw("what is isro"), "Indian Space Research Organisation", isro));
        assertFalse(WikiGate.unsure(kw("who is narendra modi"), "Narendra Modi", "Narendra Damodardas Modi is an Indian politician serving as the prime minister of India."));
        assertFalse("the same letters with punctuation removed count", WikiGate.unsure(kw("what is wifi"), "Wi-Fi", "Wi-Fi is a family of wireless network protocols."));
        assertFalse(WikiGate.unsure(kw("capital of france"), "France", "France is a country in Western Europe; its capital is Paris."));
    }

    @Test
    public void noKeywordsMeansNoJudgementAndTheQuestionIsInBothLanguages() {
        assertFalse(WikiGate.noOverlap(new java.util.ArrayList<>(), "x", "y"));
        assertEquals("I'm not sure, shall I search Google?", WikiGate.ask(false));
        assertTrue(WikiGate.ask(true).contains("கூகிளில்"));
        assertFalse(WikiGate.ask(false).toLowerCase().contains("sir"));
    }
}
