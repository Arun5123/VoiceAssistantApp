package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.guard.SafetySet;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/**
 * Batch 12, decision 14(1) and (3): about 150 pinned Tamil and Tanglish phrases through the translate-free path
 * ({@link TamilTable#toEnglish}, what SpeechProcessor runs before ML Kit), then through the real registry and built-in router, so a
 * phrase only passes when its English really reaches a feature and does not fall to the web.
 */
public class TamilTableTest {
    /** English commands answered by the router's answer engine or its safety band rather than by a feature class. */
    private static final Set<String> ANSWERED_ELSEWHERE = new HashSet<>(Arrays.asList(
            "what is the weather today", "what is the weather tomorrow", "will it rain today", "will it rain tomorrow", "what is the news",
            "emergency number", "list my medicines", "i took my medicine", "send a whatsapp message", "send a message",
            "what day is it tomorrow", "what is the date tomorrow", "battery percentage"));

    @Test
    public void everyPinnedPhraseGivesItsEnglishCommand() {
        StringBuilder bad = new StringBuilder();
        for (String[] p : TamilPhraseSet.PINNED) {
            String got = TamilTable.toEnglish(p[0]);
            if (!p[1].equals(got)) bad.append("\n  ").append(p[0]).append("  ->  ").append(got).append("   (wanted ").append(p[1]).append(")");
        }
        assertEquals("pinned phrases that came out wrong:" + bad, 0, bad.length());
    }

    @Test
    public void thereAreAboutOneHundredAndFiftyPins() {
        assertTrue("pins: " + TamilPhraseSet.PINNED.length, TamilPhraseSet.PINNED.length >= 145);
    }

    @Test
    public void everyEnglishCommandReachesAHandler() {
        StringBuilder bad = new StringBuilder();
        Set<String> seen = new HashSet<>();
        for (String[] p : TamilPhraseSet.PINNED) {
            String en = p[1];
            if (!seen.add(en)) continue;
            String c = Probe.prepare(en);
            boolean ok = !Probe.firstMatch(c).equals("-") || Probe.builtInHandles(c) || ANSWERED_ELSEWHERE.contains(en);
            if (!ok) bad.append("\n  ").append(en).append(" falls to the web");
        }
        assertEquals("English commands nobody answers:" + bad, 0, bad.length());
    }

    @Test
    public void callsGoToTheCallFeatureWithTheName() {
        for (String[] p : TamilPhraseSet.PINNED) {
            if (!p[1].startsWith("call ")) continue;
            String c = Probe.prepare(p[1]);
            assertTrue(p[0] + " -> " + p[1], Probe.builtInHandles(c) || !Probe.firstMatch(c).equals("-"));
        }
    }

    @Test
    public void safetyPhrasesAreLeftToTheSafetyRouter() {
        for (String s : TamilPhraseSet.SAFETY) {
            assertNotNull("the guard's table knows " + s, SafetySet.classify(s, s));
            assertNull("the table must not take over " + s, TamilTable.preTranslate(s));
            assertNull("nor the Tanglish fallback for " + s, TamilTable.toEnglish(s));
        }
    }

    @Test
    public void everythingElseIsLeftAlone() {
        for (String s : TamilPhraseSet.LEFT_ALONE) assertNull("left to the old path: " + s, TamilTable.preTranslate(s));
    }

    @Test
    public void aDictatedBodyIsNeverRewritten() {
        assertNull(TamilTable.preTranslate("அம்மாவுக்கு மெசேஜ் அனுப்பு நான் தாமதமாக வருவேன்"));
        assertNull(TamilTable.preTranslate("ravi ku message anuppu naan vara late aagum"));
    }

    @Test
    public void numbersInTheSentenceBecomeDigits() {
        assertEquals("set an alarm for 6 am", TamilTable.toEnglish("kaalai aaru manikku alarm vei"));
        assertEquals("set an alarm for 5 pm", TamilTable.toEnglish("maalai ainthu mani alarm vei"));
    }

    @Test
    public void noNetworkNoStateSamePhraseSameAnswer() {
        for (int i = 0; i < 3; i++) assertEquals("call amma", TamilTable.toEnglish("அம்மாவுக்கு போன் பண்ணு"));
    }
}
