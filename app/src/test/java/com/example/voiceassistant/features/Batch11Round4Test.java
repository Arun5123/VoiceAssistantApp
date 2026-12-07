package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.assist.JokeFlow;
import com.example.voiceassistant.features.friend.Phone;
import com.example.voiceassistant.features.lockscreen.LockPolicy;
import com.example.voiceassistant.features.missed.MissedFeature;

import org.junit.Test;

/** QA round 4 fixes (BUG-21 to BUG-25) through the real registry. */
public class Batch11Round4Test {
    // ---- BUG-21: on the lock screen a money-book phrase waits for the unlock instead of saying "No new messages."
    @Test
    public void moneyBookPhrasesAreNotAnsweredWithAMessageCount() {
        for (String s : new String[]{"show my messages", "open my money book", "any spam messages today", "any spam messages this week",
                "how many promotional messages this week", "sort my messages"}) {
            assertEquals(s, LockPolicy.Verdict.UNLOCK, LockPolicy.classify(s, false));
        }
        // plain message questions keep the count-only answer
        assertEquals(LockPolicy.Verdict.MESSAGE_COUNT, LockPolicy.classify("any new messages", false));
        assertEquals(LockPolicy.Verdict.MESSAGE_COUNT, LockPolicy.classify("any messages from amma", false));
    }

    @Test
    public void ledgerOwnsTheMoneyBookPhrasesWhenUnlocked() {
        for (String s : new String[]{"show my messages", "open my money book", "any spam messages today", "any spam messages this week"}) {
            assertEquals(s, "ledger", owner(s));
        }
    }

    // ---- BUG-22
    @Test
    public void didAnyoneCallMeRunsWhatDidIMiss() {
        assertEquals("missed", owner("did anyone call me while i was away"));
        assertEquals("comms.calllog", owner("did anyone call me"));
        assertTrue(new MissedFeature().matches("did anyone call me while i was away"));
        // a named person stays with the call-log questions, not the summary
        assertFalse(new MissedFeature().matches("did ravi call me"));
        assertEquals(LockPolicy.Verdict.UNLOCK, LockPolicy.classify("did anyone call me while i was away", false));
    }

    // ---- BUG-24
    @Test
    public void howToQuestionsAreRecognised() {
        for (String s : new String[]{"how do i make tea", "how to tie a tie", "how can i renew my passport", "steps to make tea", "what is the best way to learn tamil"}) {
            assertTrue(s, QueryRewriter.isHowTo(s));
        }
        for (String s : new String[]{"how old is modi", "how many people live in india", "how far is chennai", "what is tea", "how is tcs doing", "how much is a dollar"}) {
            assertFalse(s, QueryRewriter.isHowTo(s));
        }
    }

    // ---- BUG-25
    @Test
    public void aJokeGivesWayToCommandsAndQuestions() {
        for (String s : new String[]{"who are you", "what's the weather", "what time is it", "open whatsapp", "set a timer for 5 minutes"}) {
            assertTrue(s, JokeFlow.leavesJoke(s));
        }
        for (String s : new String[]{"i give up", "tell me", "i don't know", "what's the answer", "what", "why", "bugs", "a hole"}) {
            assertFalse(s, JokeFlow.leavesJoke(s));
        }
    }

    @Test
    public void aJokeFlowDoesNotSwallowWhoAreYou() {
        Phone p = new Phone();
        JokeFlow.start(p.conv);
        assertTrue(p.conv.waiting());
        assertFalse("the joke must pass 'who are you' on", p.conv.user("who are you"));
        JokeFlow.start(p.conv);
        assertFalse("nor what's the weather", p.conv.user("what's the weather"));
        JokeFlow.start(p.conv);
        p.conv.user("i give up");
        assertTrue("the answer is revealed", p.conv.last().toLowerCase().contains("answer"));
    }

    @Test
    public void aRiddleGivesWayToCommandsToo() {
        Phone p = new Phone();
        p.say("give me a riddle");
        assertTrue(p.conv.waiting());
        assertFalse(p.conv.user("who are you"));
        p.say("give me a riddle");
        assertFalse(p.conv.user("what's the weather"));
    }

    private static String owner(String s) {
        for (Feature f : FeatureRegistry.all()) {
            try {
                if (f.matches(s)) return f.id();
            } catch (RuntimeException e) {
                return "ERR";
            }
        }
        return "none";
    }
}
