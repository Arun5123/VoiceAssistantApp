package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Batch 12 wave-A review fixes in the friend (decisions 11 and 12): the check-in reads "I am just tired" as the stress half,
 * not as yes to self-harm thoughts; the serious-news follow-up listens instead of pushing the crisis line; serious news is
 * kept as a life event for a gentle follow-up.
 */
public class FriendFixTest {
    private static String checkIn(String answer) {
        Phone p = new Phone();
        FriendFeature.safetyEntry(p.conv, "this will kill me", Crisis.Grade.CHECK_IN);
        p.conv.user(answer);
        return p.conv.last();
    }

    @Test
    public void theStressHalfOfTheCheckInIsNotAYes() {
        String[] stress = {
                "i am just tired", "i have too much work", "maybe it's just stress", "yeah just stress", "maybe it's work",
                "ஆமா சும்மா தான்", "கொஞ்சம் டென்ஷன் தான்", "yes, just tired", "i think it's the office pressure",
        };
        for (String s : stress) {
            String r = checkIn(s);
            assertFalse(s + " -> " + r, r.contains("Tele-MANAS on") || r.contains("dialer"));
            assertTrue(s + " -> " + r, r.contains("relieved"));
        }
    }

    @Test
    public void theThoughtsHalfStillGetsTheFullReply() {
        String[] yes = {"yes", "yes sometimes", "i am having thoughts", "yeah i think about hurting myself", "ஆமா", "maybe", "i am", "a little"};
        for (String s : yes) {
            String r = checkIn(s);
            assertTrue(s + " -> " + r, r.contains("1 4 4 1 6") && r.contains("dialer"));
        }
        String r = checkIn("no thoughts, just stress");
        assertTrue(r, r.contains("relieved"));
    }

    @Test
    public void seriousNewsFollowUpListensWithoutTheCrisisLine() {
        Phone p = new Phone();
        String first = p.say("I failed my exam");
        assertFalse(first, first.contains("1 4 4 1 6"));
        String next = p.say("it was maths, i studied so hard");
        assertFalse(next, next.contains("1 4 4 1 6") || next.contains("staying right here"));
        assertTrue(next, next.length() > 10);
        // real crisis words in the follow-up still get the crisis reply
        p = new Phone();
        p.say("I lost my job today");
        String crisis = p.say("i want to die");
        assertTrue(crisis, crisis.contains("1 4 4 1 6"));
    }

    @Test
    public void seriousNewsIsKeptAsALifeEvent() {
        Phone p = new Phone();
        p.say("I lost my job today");
        boolean kept = false;
        for (LifeEvent e : FriendStore.book(p.ctx).all()) kept |= e.kind == LifeEvent.Kind.HARD_NEWS;
        assertTrue("the job news is kept for a gentle follow-up", kept);
    }
}
