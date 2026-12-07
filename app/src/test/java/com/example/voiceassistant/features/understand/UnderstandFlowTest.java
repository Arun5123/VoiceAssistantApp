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

/** The router-facing flows: run, "Did you mean", yes, no, "no I meant", learning, follow-ups, shorter and detail. */
public class UnderstandFlowTest {
    private final List<String> routed = new ArrayList<>();
    private int webSearches;
    private FakeConversation conv;

    @Before
    public void setUp() {
        Understand.resetForTests();
        routed.clear();
        webSearches = 0;
        conv = new FakeConversation();
    }

    @After
    public void tearDown() {
        Understand.resetForTests();
    }

    private boolean fallback(String sentence) {
        return Understand.fallback(conv, Understand.asRouted(sentence), routed::add, () -> webSearches++);
    }

    @Test
    public void aClearReadOnlyQuestionRunsTheCanonicalCommand() {
        assertTrue(fallback("what is my next appointment"));
        assertEquals(1, routed.size());
        assertEquals("what's next on my schedule", routed.get(0));
        assertNull(conv.question);
    }

    @Test
    public void anythingThatActsIsOnlyOffered() {
        assertTrue(fallback("get ravi on the phone please"));
        assertTrue(routed.isEmpty());
        assertEquals("Did you mean: call ravi?", conv.question);
        assertTrue(conv.answer("yes"));
        assertEquals("call ravi", routed.get(0));
    }

    @Test
    public void theQuestionHasATamilVariant() {
        conv.tamil = true;
        assertTrue(fallback("I want to talk to ravi"));
        assertTrue(conv.question.contains("call ravi"));
        assertTrue(conv.question.contains("தானா"));
        assertFalse(conv.question.toLowerCase().contains("sir"));
    }

    @Test
    public void noDoesNotSearchTheWebForACommandShapedSentence() {
        // BUG-23: "no" to "Did you mean call ravi?" asks for other words; it does not offer a web search for the first sentence.
        assertTrue(fallback("get ravi on the phone for me"));
        assertTrue(conv.answer("no"));
        assertEquals(0, webSearches);
        assertTrue(routed.isEmpty());
        assertEquals("Okay. Tell me again in other words.", conv.said.get(conv.said.size() - 1));
    }

    @Test
    public void searchItAfterTheQuestionStillSearches() {
        assertTrue(fallback("get ravi on the phone for me"));
        assertTrue(conv.answer("search it"));
        assertEquals(1, webSearches);
    }

    @Test
    public void somethingElseAfterTheQuestionIsANewRequest() {
        assertTrue(fallback("I want to talk to ravi"));
        assertFalse(conv.answer("what time is it"));
        assertEquals(0, webSearches);
        assertTrue(routed.isEmpty());
    }

    @Test
    public void noIMeantTeachesThePhraseAndRunsWhatWasMeant() {
        assertTrue(fallback("I want to talk to ravi"));
        assertTrue(conv.answer("no i meant message ravi saying hello"));
        assertEquals("message ravi saying hello", routed.get(0));
        // next time the same phrase goes straight to what was taught
        String taught = Understand.prepare(null, "i want to talk to ravi", null);
        assertEquals("message ravi saying hello", taught);
    }

    @Test
    public void aConfirmedGuessIsRememberedForOtherNamesToo() {
        assertTrue(fallback("get ravi on the phone please"));
        conv.answer("yes");
        assertEquals("call ravi", routed.get(0));
        assertEquals("call ravi", Understand.prepare(null, "get ravi on the phone", null));
        // the phrasing itself was learned, so another name works the same way
        assertEquals("call priya", Understand.prepare(null, "get priya on the phone", null));
    }

    @Test
    public void whatIsTaughtIsUsedBeforeGuessing() {
        Understand.learnedFor(null).learn("buzz ravi", "call ravi");
        assertEquals("call priya", Understand.prepare(null, "buzz priya", null));
        // but never over something a feature already understands
        Understand.learnedFor(null).learn("brief me", "call ravi");
        assertEquals("brief me", Understand.prepare(null, "brief me", null));
    }

    @Test
    public void correctionAfterAMisreadRequest() {
        assertFalse(fallback("what is the capital of france"));
        assertNull(Understand.correction(conv, "something else"));
        String fixed = Understand.correction(conv, "no i meant tell me a joke");
        assertEquals("tell me a joke", fixed);
        assertNull(Understand.correction(conv, "no i meant tell me a joke"));
    }

    @Test
    public void rerunCannotRecurseIntoAnotherGuess() {
        final boolean[] nested = {false};
        Understand.fallback(conv, Understand.asRouted("what is my next appointment"), cmd -> nested[0] = Understand.fallback(conv, "what is my next appointment", routed::add, () -> {}), () -> {});
        assertFalse(nested[0]);
    }

    @Test
    public void guessingCanBeSwitchedOffWithTheStoreMissingItStaysOn() {
        assertNotNull(new UnderstandFeature());
        assertTrue(Understand.enabled(null));
    }

    @Test
    public void followUpsKeepTheSubject() {
        Understand.remember("tcs share price");
        assertEquals("infosys share price", Understand.followUp("and infosys"));
        assertNull(Understand.followUp("and tomorrow"));
    }

    @Test
    public void shorterAndDetail() {
        String reply = "TCS is trading at 3,512 rupees, up 1.2 percent today. Its day range is 3,480 to 3,530. The 52 week high is 4,100.";
        assertFalse(Understand.replyFollowUp(conv, "say it shorter", null));
        assertTrue(Understand.replyFollowUp(conv, "say it shorter", reply));
        assertEquals("TCS is trading at 3,512 rupees, up 1.2 percent today.", conv.said.get(0));
        assertTrue(Understand.replyFollowUp(conv, "explain in detail", reply));
        assertTrue(conv.said.get(1).equals(reply) || conv.said.get(1).contains("details"));
        assertFalse(Understand.replyFollowUp(conv, "tell me a joke", reply));
        assertTrue(Understand.shorten("A very long sentence without any stop that goes on and on and on, then on and on again and again and again, and never really ends until far past the limit of what anybody would want to hear").length() <= 141);
    }

    @Test
    public void voiceCommandsAboutLearning() {
        UnderstandFeature f = new UnderstandFeature();
        assertTrue(f.matches("forget what i taught you"));
        assertTrue(f.matches("what have you learned from me"));
        assertTrue(f.matches("stop guessing what i mean"));
        assertTrue(f.matches("start guessing again"));
        assertFalse(f.matches("forget my password"));
        assertFalse(f.matches("what is guessing"));
        Understand.learnedFor(null).learn("buzz ravi", "call ravi");
        f.handle(conv, "what have you learned from me");
        assertTrue(conv.said.get(0).contains("buzz means call"));
        f.handle(conv, "forget what i taught you");
        assertTrue(conv.said.get(1).contains("forgotten"));
        assertEquals(0, Understand.learnedFor(null).size());
        for (String s : conv.said) assertFalse(s.toLowerCase().contains("sir"));
    }
}
