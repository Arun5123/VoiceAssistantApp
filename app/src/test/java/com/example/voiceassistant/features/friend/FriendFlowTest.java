package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;

/** BUG-12 to BUG-15 of QA round 3, through the real FeatureRegistry and FriendFeature (pure JVM, in-memory phone). */
public class FriendFlowTest {
    @org.junit.After
    public void cleanStatics() {
        com.example.voiceassistant.features.easy.EasyStore.setSimpleCacheForTest(false);
    }

    private static void has(String what, String text, String... any) {
        String t = text.toLowerCase();
        for (String a : any) if (t.contains(a.toLowerCase())) return;
        throw new AssertionError(what + ": got <" + text + ">");
    }

    private static void hasNot(String what, String text, String... none) {
        String t = text.toLowerCase();
        for (String a : none) if (t.contains(a.toLowerCase())) throw new AssertionError(what + " must not contain <" + a + ">: got <" + text + ">");
    }

    // ---------------------------------------------------------------- BUG-12

    @Test
    public void eventsAreKeptAndAnsweredToFit() {
        Phone p = new Phone();
        has("interview", p.say("I have an interview tomorrow"), "interview");
        has("hospital", p.say("my mother is in hospital"), "sorry", "better", "worr");
        hasNot("hospital is not luck", p.conv.last(), "good luck", "you've got this");
        has("gym", p.say("I'm starting gym from Monday"), "gym");
        String all = p.say("what's going on in my life");
        has("list interview", all, "interview");
        has("list mother", all, "mother");
        has("list gym", all, "gym");
    }

    @Test
    public void whenFollowUpsAreOffTheAnswerStillFitsAndSaysNothingIsKept() {
        Phone p = new Phone();
        p.say("stop asking about my life");
        String r = p.say("my mother is in hospital");
        hasNot("not luck for hospital", r, "good luck");
        has("sympathy", r, "sorry");
        has("says it is not noted", r, "haven't noted", "not noted");
        r = p.say("I have an interview tomorrow");
        has("luck for an interview", r, "good luck", "got this");
        has("turn back on", r, "ask me about my life again");
        has("still off, nothing listed", p.say("what's going on in my life"), "nothing");
        p.say("ask me about my life again");
        p.say("I have an interview tomorrow");
        has("kept after turning on", p.say("what's going on in my life"), "interview");
    }

    // ---------------------------------------------------------------- BUG-13

    private static Phone withEvents() {
        Phone p = new Phone();
        p.say("I have an interview tomorrow");
        p.say("my mother is in hospital");
        p.say("I'm starting gym from Monday");
        p.say("I'm worried about the release tomorrow");
        p.say("no thanks");
        return p;
    }

    @Test
    public void forgetMatchesTheStoredEventByItsWords() {
        for (String phrase : new String[]{"forget about the release", "forget about my release", "forget the release", "forget about the release tomorrow", "forget my release"}) {
            Phone p = withEvents();
            has(phrase + " is listed first", p.say("what's going on in my life"), "release");
            has(phrase, p.say(phrase), "forgotten");
            hasNot(phrase + " gone", p.say("what's going on in my life"), "release");
        }
        Phone p = withEvents();
        has("gym", p.say("forget about the gym"), "forgotten");
        hasNot("gym gone", p.say("what's going on in my life"), "gym");
        has("mother stays", p.conv.last(), "mother");
        has("interview", p.say("forget my interview"), "forgotten");
        has("mother", p.say("forget about my mother"), "forgotten");
        has("unknown thing", p.say("forget about the wedding"), "wasn't keeping");
        assertTrue(p.unclaimed.isEmpty());
    }

    @Test
    public void forgetEverythingAboutMyLifeAsksThenClears() {
        for (String phrase : new String[]{"forget everything you know about my life", "forget everything about my life", "forget all about my life"}) {
            Phone p = withEvents();
            has(phrase, p.say(phrase), "forget everything", "forget all");
            assertTrue(p.conv.waiting());
            has("yes", p.say("yes"), "forgotten all");
            has("empty", p.say("what's going on in my life"), "nothing");
        }
        Phone p = withEvents();
        p.say("forget everything about my life");
        p.say("no");
        has("kept on no", p.say("what's going on in my life"), "interview");
    }

    // ---------------------------------------------------------------- BUG-14 / 15

    @Test
    public void chatEndsOnEveryWayOfSayingEnough() {
        for (String end : new String[]{"that's enough", "stop", "okay bye", "enough", "that's all", "never mind", "thanks, that's it", "thank you", "good night"}) {
            Phone p = new Phone();
            p.say("talk to me");
            p.say("I'm fine just chilling");
            assertTrue("chat is open before <" + end + ">", p.conv.waiting());
            p.say(end);
            assertFalse("<" + end + "> must close the chat", p.conv.waiting());
            assertTrue("<" + end + "> was not a web search: " + p.unclaimed, p.unclaimed.isEmpty());
        }
    }

    @Test
    public void commandsInsideTheChatLeaveItAndRunNormally() {
        String[] commands = {"what time is it", "be formal", "set a timer for 3 minutes", "what are my price alerts", "what's going on in my life", "speak simply",
                "what is the date today", "any new text messages"};
        for (String cmd : commands) {
            Phone p = new Phone();
            p.say("talk to me");
            int before = p.conv.said.size();
            p.say(cmd);
            // the chat did not answer it as chat: neither a chat question nor "tell me more"-style text
            String last = p.conv.last().toLowerCase();
            for (int i = before; i < p.conv.said.size(); i++) {
                String said = p.conv.said.get(i).toLowerCase();
                hasNot("<" + cmd + "> answered by the chat", said, "what do you make of it", "tell me more", "and then", "how do you feel about that", "glad to hear");
            }
            assertFalse("chat closed after <" + cmd + ">", p.conv.waiting() && last.contains("?") && last.contains("how's"));
        }
    }

    @Test
    public void beFormalInsideTheChatIsConfirmedNotInvented() {
        Phone p = new Phone();
        p.say("talk to me");
        has("tone", p.say("be formal"), "formal");
        has("normal", p.say("talk normally"), "normal");
    }

    @Test
    public void endingWhileTheChatIsStillThinkingStopsTheChat() throws Exception {
        Phone p = new Phone();
        p.say("talk to me");
        CountDownLatch release = new CountDownLatch(1);
        FriendNudges.WORK.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException ignored) {
                // done
            }
        });
        // the chat's answer to this one is computed on the worker, which is busy: nothing is pending meanwhile
        p.sayNoWait("I'm fine just chilling");
        assertFalse(p.conv.waiting());
        p.sayNoWait("that's enough");
        release.countDown();
        Phone.drain();
        assertFalse("the chat must not ask again after 'that's enough'", p.conv.waiting());
        assertTrue("not a web search: " + p.unclaimed, p.unclaimed.isEmpty());
        has("goodbye", p.conv.last(), "talk", "enjoyed", "around", "sure thing", "okay");
    }

    @Test
    public void aNewCommandWhileTheChatIsThinkingIsNotSwallowedLater() throws Exception {
        Phone p = new Phone();
        p.say("talk to me");
        CountDownLatch release = new CountDownLatch(1);
        FriendNudges.WORK.execute(() -> {
            try {
                release.await();
            } catch (InterruptedException ignored) {
                // done
            }
        });
        p.sayNoWait("I'm fine just chilling");
        p.sayNoWait("be formal");
        release.countDown();
        Phone.drain();
        assertFalse("no stray chat question left to swallow the next command", p.conv.waiting());
        has("tone confirmed", p.conv.said.get(p.conv.said.size() - 1), "formal");
    }

    @Test
    public void modelTextThatInventsFactsIsRejected() {
        assertNull(FriendChat.cleanAi("Your locker number is 4521, remember to collect the car from the service station?", "be formal"));
        assertNull(FriendChat.cleanAi("You have a meeting at 4 with Ravi, shall we prepare?", "I'm just chilling"));
        assertNull(FriendChat.cleanAi("Don't forget your appointment tomorrow, how are you feeling?", "just chilling"));
        assertEquals("Sounds like a nice lazy day. What have you been watching?", FriendChat.cleanAi("Sounds like a nice lazy day. What have you been watching?", "just chilling"));
        assertEquals("Five years already? That's a long time.", FriendChat.cleanAi("Five years already? That's a long time.", "I have been here for 5 years"));
    }

    @Test
    public void endsChatIsWholeSentencesOnly() {
        assertTrue(FriendChat.endsChat("that's enough"));
        assertTrue(FriendChat.endsChat("Okay, bye!"));
        assertTrue(FriendChat.endsChat("thanks, that's it"));
        assertTrue(FriendChat.endsChat("stop"));
        assertFalse(FriendChat.endsChat("stop the music"));
        assertFalse(FriendChat.endsChat("later today remind me to call amma"));
        assertFalse(FriendChat.endsChat("thanks for the reminder about my exam, it was stressful"));
        assertFalse(FriendChat.endsChat("enough about that, tell me about cricket"));
    }
}
