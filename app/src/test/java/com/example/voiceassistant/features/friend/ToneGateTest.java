package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/** Batch 12: serious news never gets a cheerful template; casual counterparts stay light; events are stored and followed up. */
public class ToneGateTest {
    @After
    public void clean() {
        com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(false);
    }

    private static void notCheerful(String what, String text) {
        assertFalse(what + " is cheerful: <" + text + ">", ToneGate.cheerful(text));
    }

    @Test
    public void seriousNewsGetsASupportiveReplyNotAChant() {
        String[] serious = {
                "my father passed away", "my grandmother is no more", "he passed away yesterday", "my dog died", "I lost my job", "I got fired", "I was laid off",
                "I lost 50000 in the market", "I lost all my savings", "I got cheated", "my shares crashed", "I failed my exam", "I didn't pass", "my results are bad",
                "I got rejected", "my business is going down", "I closed my shop",
        };
        for (String s : serious) {
            Phone p = new Phone();
            String r = p.say(s);
            assertTrue(s + " must be answered by the friend, got <" + r + ">", !r.isEmpty() && p.unclaimed.isEmpty());
            notCheerful(s, r);
            assertTrue(s + " -> <" + r + ">", r.toLowerCase().matches(".*(sorry|hard|rough|worrying|disappoint|stings|loss|here|listening|with you).*"));
        }
    }

    @Test
    public void casualCounterpartsStayLight() {
        assertNull("I have a meeting tomorrow", ToneGate.detect("I have a meeting tomorrow"));
        assertNull("I got the job", ToneGate.detect("I got the job"));
        assertNull("I passed my exam", ToneGate.detect("I passed my exam"));
        assertNull("my phone died", ToneGate.detect("my phone died"));
        assertNull("my passport expired", ToneGate.detect("my passport expired"));
        assertNull("how do i cope with job loss", ToneGate.detect("how do i cope with job loss"));
        assertNull("what happens if a company fires me", ToneGate.detect("what happens if a company fires me"));
        assertNull("the battery died", ToneGate.detect("the battery died"));
        assertNull("I lost 2 kg", ToneGate.detect("I lost 2 kg"));
        assertNull("we lost 3 matches", ToneGate.detect("we lost 3 matches"));
        assertNull("I lost 500 followers", ToneGate.detect("I lost 500 followers"));
        assertEquals("I lost 2000 in trading", ToneGate.Serious.MONEY_LOSS, ToneGate.detect("I lost 2000 in trading"));
        assertEquals("I lost 50000 in the market", ToneGate.Serious.MONEY_LOSS, ToneGate.detect("I lost 50000 in the market"));
        assertEquals("we lost 20000", ToneGate.Serious.MONEY_LOSS, ToneGate.detect("we lost 20000"));
        assertNull("remember that my father passed away in 2019", ToneGate.detect("remember that my father passed away in 2019"));
        Phone p = new Phone();
        String j = p.say("I got the job");
        assertTrue(j, j.toLowerCase().matches(".*(wonderful|congrat|love that|great|proud|effort).*"));
        String k = p.say("I passed my exam");
        assertTrue(k, k.toLowerCase().matches(".*(congrat|love that|celebrat|proud|well done|great|passed).*"));
        String q = new Phone().say("I got a promotion");
        assertTrue(q, q.toLowerCase().matches(".*(congrat|love that|celebrat|proud|well deserved|great|earned).*"));
    }

    @Test
    public void hospitalAndInterviewAreStoredAndFollowedUp() {
        Phone p = new Phone();
        String r = p.say("my mother is in hospital");
        notCheerful("hospital", r);
        assertTrue(r, r.toLowerCase().contains("worrying") || r.toLowerCase().contains("sorry"));
        assertTrue(r, r.toLowerCase().contains("check in") || r.toLowerCase().contains("ask how"));
        String i = p.say("I have an interview tomorrow");
        assertTrue(i, i.toLowerCase().contains("interview"));
        LifeBook b = FriendStore.book(p.ctx);
        boolean sick = false, interview = false;
        for (LifeEvent e : b.all()) {
            if (e.kind == LifeEvent.Kind.SICK) { sick = true; assertTrue("follow-up scheduled", e.followAt > 0); }
            if (e.kind == LifeEvent.Kind.INTERVIEW) { interview = true; assertTrue("follow-up scheduled", e.followAt > 0); }
        }
        assertTrue("hospital stored", sick);
        assertTrue("interview stored", interview);
        String all = p.say("what's going on in my life");
        assertTrue(all, all.contains("mother") && all.contains("interview"));
    }

    @Test
    public void everySeriousEventKindSoundsCaring() {
        String[] hard = {"my father is in icu", "my wife is in hospital", "my brother had an accident", "my mother is admitted", "my friend has dengue", "my father has surgery tomorrow"};
        for (String s : hard) {
            Phone p = new Phone();
            String r = p.say(s);
            notCheerful(s, r);
            assertFalse(s + " -> " + r, r.toLowerCase().contains("good luck") || r.toLowerCase().contains("you've got this"));
        }
        Phone off = new Phone();
        off.say("stop asking about my life");
        String r = off.say("my mother is in hospital");
        notCheerful("followups off", r);
        assertTrue(r, r.toLowerCase().contains("sorry"));
    }

    @Test
    public void toneGateRepliesAreCleanInBothLanguages() {
        for (ToneGate.Serious s : ToneGate.Serious.values()) {
            for (int k = 0; k < 6; k++) {
                Line l = ToneGate.reply(s, "Arun", new Pick(new java.util.Random(k)));
                assertFalse(l.en, ToneGate.cheerful(l.en));
                assertTrue(l.ta, l.ta.matches(".*[\\u0B80-\\u0BFF].*"));
                assertFalse(l.en.contains("  ") || l.ta.contains("  "));
                assertFalse(l.en.contains("null") || l.ta.contains("null"));
                assertNotNull(l.en);
            }
        }
        assertEquals(ToneGate.Serious.DEATH, ToneGate.detect("my uncle passed away"));
    }
}
