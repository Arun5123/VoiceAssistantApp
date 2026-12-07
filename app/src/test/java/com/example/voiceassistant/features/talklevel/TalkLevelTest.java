package com.example.voiceassistant.features.talklevel;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.talklevel.TalkLevelCommands.Kind;
import com.example.voiceassistant.features.talklevel.TalkLevelCommands.Parsed;
import com.example.voiceassistant.utils.ReplyPost;

import org.junit.Test;

/** Batch 17: the talk level (quiet, normal, chatty): phrases, policy, and normal being exactly today's behaviour. */
public class TalkLevelTest {

    private static void set(TalkLevel want, String... phrases) {
        for (String p : phrases) {
            Parsed r = TalkLevelCommands.parse(p);
            assertNotNull(p, r);
            assertEquals(p, Kind.SET, r.kind);
            assertSame(p, want, r.level);
        }
    }

    @Test
    public void setPhrases() {
        set(TalkLevel.QUIET, "talk less", "Talk less please", "Jarvis, talk less", "speak less", "be less chatty", "you talk too much",
                "keep your answers short", "give me short answers", "be brief", "set talk level to quiet", "talk level quiet",
                "use the quiet talk level", "can you talk less", "குறைவாகப் பேசு");
        set(TalkLevel.CHATTY, "be more chatty", "be chatty", "be a bit more chatty", "talk more", "talk to me more", "chat more",
                "be talkative", "set talk level to chatty", "talk level chatty", "switch to chatty mode", "அதிகமாகப் பேசு");
        set(TalkLevel.NORMAL, "normal talk level", "talk level normal", "set talk level to normal", "set your talk level back to normal",
                "reset talk level", "go back to normal talking", "talk as usual");
    }

    @Test
    public void statusAndSettings() {
        for (String p : new String[] {"what's your talk level", "what is your talk level", "whats my talk level", "talk level",
                "which talk level are you on", "how much do you talk"}) {
            Parsed r = TalkLevelCommands.parse(p);
            assertNotNull(p, r);
            assertEquals(p, Kind.STATUS, r.kind);
        }
        for (String p : new String[] {"open talk level settings", "show me the talk level settings", "talk level settings"}) {
            assertEquals(p, Kind.OPEN_SETTINGS, TalkLevelCommands.parse(p).kind);
        }
    }

    /** Stop words stay stop words; speed reset, tone, voice and "tell me more" stay with their owners. */
    @Test
    public void leavesOtherPhrasesAlone() {
        for (String p : new String[] {"be quiet", "quiet", "keep quiet", "shut up", "stop talking", "stop", "enough",
                "talk normally", "speak normally", "reset your voice", "change your voice", "speak softly", "use a female voice",
                "be more casual", "be formal", "tell me more", "talk more about cricket", "talk less about money", "talk to ravi",
                "talk faster", "speak slower", "quieter", "volume down", "be quieter", "shorter", "what's the level of the dam",
                "chat with amma", "more", null, ""}) {
            assertNull(p, TalkLevelCommands.parse(p));
        }
    }

    @Test
    public void normalIsTodaysBehaviour() {
        TalkLevel n = TalkLevel.NORMAL;
        assertSame(n, TalkLevel.fromKey(null));
        assertSame(n, TalkLevel.fromKey("nonsense"));
        assertEquals(ReplyPost.SENTENCES, n.sentences);
        assertEquals(ReplyPost.MAX_CHARS, n.maxChars);
        assertEquals(1f, n.volume, 0f);
        assertFalse(n.changesVolume());
        assertTrue(n.offersRest());
        assertTrue(n.followUps());
        assertTrue(n.nudges());
        assertFalse(n.shortensAnswers());
        // the follow-up is the normal rotation's own pick, "" included
        for (String pick : new String[] {"", " Anything else?", " I'm here if you need anything.", " வேறு என்ன?"}) {
            assertSame(pick, n.followUp(pick, false, 7));
            assertSame(pick, n.followUp(pick, true, 3));
        }
        // "Would you like to hear more?" every second web answer, as SpeechProcessor's "++answersSinceOffer < 2" did
        assertFalse(n.offerMoreNow(1));
        assertTrue(n.offerMoreNow(2));
    }

    @Test
    public void quietSaysLess() {
        TalkLevel q = TalkLevel.QUIET;
        assertEquals("", q.followUp(" Anything else?", false, 0));
        assertEquals("", q.followUp("", true, 1));
        assertFalse(q.offersRest());
        assertFalse(q.followUps());
        assertFalse(q.nudges());
        assertTrue(q.shortensAnswers());
        assertTrue(q.changesVolume());
        assertTrue(q.volume > 0.5f && q.volume < 1f);
        for (int i = 0; i < 10; i++) assertFalse(q.offerMoreNow(i));
        assertEquals(1, q.sentences);
    }

    @Test
    public void chattySaysMoreWithWarmth() {
        TalkLevel c = TalkLevel.CHATTY;
        assertEquals(" Anything else?", c.followUp(" Anything else?", false, 0));
        for (int turn = 0; turn < 8; turn++) {
            String en = c.followUp("", false, turn);
            String ta = c.followUp("", true, turn);
            assertTrue(en, en.startsWith(" ") && en.trim().endsWith("?"));
            assertTrue(ta, ta.matches("(?s).*[\\u0B80-\\u0BFF].*") && ta.trim().endsWith("?"));
        }
        assertTrue(c.offerMoreNow(1));
        assertTrue(c.sentences > ReplyPost.SENTENCES && c.maxChars > ReplyPost.MAX_CHARS);
        assertFalse(c.changesVolume());
        assertTrue(c.offersRest() && c.followUps() && c.nudges());
    }

    @Test
    public void repliesHaveBothLanguagesAndNoPlaceholders() {
        for (TalkLevel l : TalkLevel.values()) {
            for (String s : new String[] {l.setReply(false), l.statusReply(false), l.alreadyReply(false)}) {
                assertFalse(s, s.isEmpty() || s.contains("null") || s.contains("  ") || s.toLowerCase().contains("sir"));
            }
            for (String s : new String[] {l.setReply(true), l.statusReply(true), l.alreadyReply(true)}) {
                assertTrue(s, s.matches("(?s).*[\\u0B80-\\u0BFF].*"));
            }
            assertSame(l, TalkLevel.fromKey(l.key));
        }
    }
}
