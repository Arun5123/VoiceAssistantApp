package com.example.voiceassistant.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.talklevel.TalkLevel;

import org.junit.Test;

/** Batch 17: the reply budget at each talk level. Normal is pinned to be exactly the batch 12 budget. */
public class ReplyPostTalkLevelTest {

    private static final String NEWS = "Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday. "
            + "The metro will run extra trains. Fishermen are told not to go to sea. Power cuts are likely in some areas.";
    private static final String STOCK = "TCS is at 3,912 rupees, up 1.2 percent today. As of 11:42 am, from Yahoo, delayed 15 minutes. "
            + "The 50-day average is 3,850. Volume is above normal. Analysts are mixed. This is not investment advice.";
    private static final String TA = "டிசிஎஸ் 3,912 ரூபாய். காலை 11:42 நிலவரப்படி. இன்று 1.2 சதவீதம் உயர்வு. வர்த்தகம் அதிகம்.";
    private static final String[] SAMPLES = {
            NEWS, STOCK, TA, "One sentence only.", "Short. Two.", "", "No full stop at all",
            "A very long first sentence that runs on and on about the market and the weather and the trains and everything else "
                    + "that happened today in the city, well past the usual limit. Second. Third.",
            "Call 112 in an emergency. Then the rest. And more. And even more."};

    private static void same(ReplyPost.Split a, ReplyPost.Split b) {
        assertEquals(a.brief, b.brief);
        assertEquals(a.rest, b.rest);
        assertEquals(a.full, b.full);
        assertEquals(a.cut(), b.cut());
    }

    @Test
    public void normalIsExactlyTheOldBudget() {
        for (String s : SAMPLES) {
            for (ReplyPost.Area area : ReplyPost.Area.values()) {
                String tagged = ReplyPost.tag(area, s);
                same(ReplyPost.budget(tagged), ReplyPost.budget(tagged, TalkLevel.NORMAL));
                same(ReplyPost.budget(tagged), ReplyPost.budget(tagged, null));
                ReplyPost.Split split = ReplyPost.budget(tagged);
                if (split.cut()) {
                    assertEquals(ReplyPost.withOffer(split, false), ReplyPost.withOffer(split, false, TalkLevel.NORMAL));
                    assertEquals(ReplyPost.withOffer(split, true), ReplyPost.withOffer(split, true, TalkLevel.NORMAL));
                    assertEquals(ReplyPost.withOffer(split, false), ReplyPost.withOffer(split, false, TalkLevel.CHATTY));
                }
            }
            same(ReplyPost.budget(s), ReplyPost.budget(s, TalkLevel.NORMAL));
        }
        // the exact batch 12 result, pinned
        ReplyPost.Split n = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.NEWS, NEWS), TalkLevel.NORMAL);
        assertEquals("Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday.", n.brief);
        assertEquals("Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday. Want the rest?",
                ReplyPost.withOffer(n, false, TalkLevel.NORMAL));
    }

    @Test
    public void untaggedRepliesAreNeverCutAtAnyLevel() {
        for (TalkLevel l : TalkLevel.values()) {
            for (String s : SAMPLES) assertFalse(l + ": " + s, ReplyPost.budget(s, l).cut());
        }
    }

    @Test
    public void quietKeepsOneSentenceAndEveryCaveat() {
        ReplyPost.Split q = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.NEWS, NEWS), TalkLevel.QUIET);
        assertTrue(q.cut());
        assertEquals("Rain is expected across Tamil Nadu this week.", q.brief);
        assertEquals("Rain is expected across Tamil Nadu this week.", ReplyPost.withOffer(q, false, TalkLevel.QUIET));
        assertEquals(NEWS, q.full);

        ReplyPost.Split s = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, STOCK), TalkLevel.QUIET);
        assertTrue(s.brief.startsWith("TCS is at 3,912 rupees"));
        assertTrue(s.brief.contains("As of 11:42 am, from Yahoo"));
        assertTrue(s.brief.contains("not investment advice"));
        assertFalse(s.brief.contains("50-day"));

        ReplyPost.Split t = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.STOCKS, TA), TalkLevel.QUIET);
        assertTrue(t.brief.contains("நிலவரப்படி"));
    }

    @Test
    public void chattyKeepsThreeSentences() {
        ReplyPost.Split c = ReplyPost.budget(ReplyPost.tag(ReplyPost.Area.NEWS, NEWS), TalkLevel.CHATTY);
        assertTrue(c.cut());
        assertEquals("Rain is expected across Tamil Nadu this week. Schools in Chennai will stay closed on Monday. "
                + "The metro will run extra trains.", c.brief);
        assertTrue(ReplyPost.withOffer(c, false, TalkLevel.CHATTY).endsWith("Want the rest?"));
    }

    @Test
    public void webAnswersAreCutOnlyWhenQuiet() {
        for (String s : SAMPLES) {
            assertFalse(ReplyPost.answer(s, TalkLevel.NORMAL).cut());
            assertFalse(ReplyPost.answer(s, TalkLevel.CHATTY).cut());
            assertFalse(ReplyPost.answer(s, null).cut());
            assertEquals(s, ReplyPost.answer(s, TalkLevel.NORMAL).full);
        }
        ReplyPost.Split q = ReplyPost.answer(NEWS, TalkLevel.QUIET);
        assertTrue(q.cut());
        assertEquals("Rain is expected across Tamil Nadu this week.", q.brief);
        // a question is never cut (it may be the part that asks)
        String asks = "I found two places called Salem. One is in Tamil Nadu. The other is in Oregon. Which one did you mean?";
        assertFalse(ReplyPost.answer(asks, TalkLevel.QUIET).cut());
        // "I'm not sure" hedges survive
        ReplyPost.Split h = ReplyPost.answer("Madurai is old. It has a temple. I'm not sure this is what you asked.", TalkLevel.QUIET);
        assertTrue(h.brief.contains("I'm not sure"));
        // "tell me more" gives all of it after a quiet cut
        ReplyPost.rememberCut(q);
        assertEquals(NEWS, ReplyPost.expand(q.brief));
        ReplyPost.rememberCut(null);
    }

    @Test
    public void wholeHoldsNothingBack() {
        ReplyPost.Split w = ReplyPost.whole("Short part.");
        assertFalse(w.cut());
        assertNull(w.rest);
        assertEquals("Short part.", w.full);
        assertEquals("Short part.", w.brief);
    }
}
