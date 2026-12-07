package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.JokeFlow;
import com.example.voiceassistant.features.friend.Phone;

import org.junit.Test;

/** QA round 5 fixes through the real flows and registry. */
public class Batch11Round5Test {
    // ---- BUG-32
    @Test
    public void aRiddleDoesNotSwallowNewsOrOtherQuestions() {
        for (String s : new String[]{"what's the news", "what is the news today", "who won the match", "when is diwali", "how is tcs doing", "what's the date today"}) {
            assertTrue(s, JokeFlow.leavesJoke(s));
        }
        for (String s : new String[]{"what", "why", "how", "what is it", "what's the answer", "what is the answer", "tell me", "i give up", "is it a ghost", "what is it then"}) {
            assertFalse(s, JokeFlow.leavesJoke(s));
        }
        Phone p = new Phone();
        JokeFlow.start(p.conv);
        assertFalse("news is a new request, not the reveal", p.conv.user("what's the news"));
        JokeFlow.start(p.conv);
        assertTrue(p.conv.user("what"));
        assertTrue(p.conv.last().contains("answer"));
    }

    // ---- notes: "I'm hungry" and Domino's
    @Test
    public void imHungryOffersFood() {
        for (String s : new String[]{"I'm hungry", "i am hungry", "I am so hungry", "what should I eat", "i'm starving"}) {
            String c = com.example.voiceassistant.features.Batch9CollisionTest.prepare(s);
            assertEquals(s, "ShopFeature", com.example.voiceassistant.features.Batch9CollisionTest.firstMatch(c).replace("(early)", ""));
        }
        for (String s : new String[]{"order food", "I want to order food", "what is hunger", "I'm hungry for knowledge about stocks"}) {
            String c = com.example.voiceassistant.features.Batch9CollisionTest.prepare(s);
            assertFalse(s, com.example.voiceassistant.features.Batch9CollisionTest.firstMatch(c).replace("(early)", "").equals("shop"));
        }
    }

    @Test
    public void dominosOnlyForItsMenu() {
        java.util.List<com.example.voiceassistant.features.shop.Platform> burger = com.example.voiceassistant.features.shop.Platform.foodFor("burger");
        assertFalse(burger.contains(com.example.voiceassistant.features.shop.Platform.DOMINOS));
        assertFalse(com.example.voiceassistant.features.shop.Platform.foodFor("biryani").contains(com.example.voiceassistant.features.shop.Platform.DOMINOS));
        assertTrue(burger.contains(com.example.voiceassistant.features.shop.Platform.SWIGGY));
        assertTrue(com.example.voiceassistant.features.shop.Platform.foodFor("pizza").contains(com.example.voiceassistant.features.shop.Platform.DOMINOS));
        assertTrue(com.example.voiceassistant.features.shop.Platform.foodFor("garlic bread").contains(com.example.voiceassistant.features.shop.Platform.DOMINOS));
    }
}
