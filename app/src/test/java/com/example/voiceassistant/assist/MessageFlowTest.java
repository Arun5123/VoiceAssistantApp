package com.example.voiceassistant.assist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.models.Contact;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The send-a-message conversation on the JVM: lookups, AI and delivery are fakes, nothing is sent. */
public class MessageFlowTest {
    private final MessageFlow.ContactLookup realContacts = MessageFlow.contacts;
    private final MessageFlow.Rewriter realAi = MessageFlow.ai;
    private final MessageFlow.Delivery realDelivery = MessageFlow.delivery;
    private final com.example.voiceassistant.features.comms.ContactPicker.Lookup realLookups = MessageFlow.lookups;

    private FakeConversation c;
    private final List<String> sent = new ArrayList<>();
    private String aiAnswer;
    private int aiCalls;

    @Before
    public void setUp() {
        c = new FakeConversation(null);
        MessageFlow.delivery = (conv, app, contact, text) -> sent.add(contact.getName() + ": " + text);
        MessageFlow.contacts = (ctx, name, done) -> done.accept(
                name.equalsIgnoreCase("priya") ? new Contact("2", "Priya", "9000000002") : null);
        MessageFlow.lookups = (ctx, name, done) -> done.accept(
                name.equalsIgnoreCase("priya") ? java.util.Collections.singletonList(new Contact("2", "Priya", "9000000002"))
                        : java.util.Collections.<Contact>emptyList());
        MessageFlow.ai = new MessageFlow.Rewriter() {
            @Override public boolean ready(android.content.Context context) { return aiAnswer != null; }
            @Override public void rewrite(android.content.Context context, String text, java.util.function.Consumer<String> done) {
                aiCalls++;
                done.accept(aiAnswer);
            }
        };
    }

    @After
    public void tearDown() {
        MessageFlow.contacts = realContacts;
        MessageFlow.lookups = realLookups;
        MessageFlow.ai = realAi;
        MessageFlow.delivery = realDelivery;
    }

    private void start(String body) {
        MessageFlow.start(c, new Contact("1", "Ravi", "9876543210"), body, MessagingApps.App.SMS);
        if (body != null) {
            assertEquals("Should I send it in English or Tamil?", c.last());
            assertTrue(c.user("english"));
        }
    }

    @Test
    public void polishedMessageIsReadBackAndOneYesSendsIt() {
        start("what you are doing");
        assertEquals("I've tidied up the wording. Here's your message to Ravi: \"What are you doing?\" Shall I send it?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: What are you doing?"), sent);
        assertFalse(c.waiting());
    }

    @Test
    public void goodTextIsNotCalledTidied() {
        start("I'll be there by 6 PM.");
        assertEquals("Here's your message to Ravi: \"I'll be there by 6 PM.\" Shall I send it?", c.last());
    }

    @Test
    public void askedForTheBodyWhenNoneGiven() {
        start(null);
        assertEquals("What's the message for Ravi?", c.last());
        assertTrue(c.user("i am coming tomorrow morning na"));
        assertTrue(c.user("english"));
        assertTrue(c.last(), c.last().contains("\"I'll come tomorrow morning.\""));
        assertTrue(c.user("send it"));
        assertEquals(List.of("Ravi: I'll come tomorrow morning."), sent);
    }

    @Test
    public void cancelAtTheBodyQuestion() {
        start(null);
        assertTrue(c.user("cancel"));
        assertEquals("Okay, I won't send anything.", c.last());
        assertFalse(c.waiting());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void useMyWordsKeepsTheOriginal() {
        start("he don't know the address");
        assertTrue(c.last(), c.last().contains("\"He doesn't know the address.\""));
        assertTrue(c.user("use my words"));
        assertTrue(c.last(), c.last().contains("\"He don't know the address.\""));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: He don't know the address."), sent);
    }

    @Test
    public void sendTheOriginalSendsAtOnce() {
        start("he don't know the address");
        assertTrue(c.user("send the original"));
        assertEquals(List.of("Ravi: He don't know the address."), sent);
        assertFalse(c.waiting());
    }

    @Test
    public void rephraseUsesTheAiOnceAndRejectsNewFacts() {
        aiAnswer = "Here's the rewritten message: \"Hey, what are you up to?\"";
        start("what you are doing");
        assertTrue(c.user("rephrase"));
        assertTrue(c.last(), c.last().contains("\"Hey, what are you up to?\""));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: Hey, what are you up to?"), sent);
        assertEquals(1, aiCalls);
    }

    @Test
    public void aiAnswerWithNewNumbersIsNotUsed() {
        assertNull(MessageFlow.cleanAi("See you at 5 PM.", "See you soon."));
        assertNull(MessageFlow.cleanAi("", "See you soon."));
        assertNull(MessageFlow.cleanAi("see you soon", "See you soon."));
        assertEquals("Talk to you later.", MessageFlow.cleanAi("Sure: Talk to you later.\nHope that helps!", "Bye for now."));
    }

    @Test
    public void rephraseWithoutAiUsesTheRules() {
        start("send me the report");
        assertTrue(c.user("rephrase"));
        assertTrue(c.last(), c.last().contains("\"Could you please send me the report?\""));
        assertTrue(c.user("no"));
        assertEquals("Okay, I won't send it.", c.last());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void cancelSendsNothing() {
        start("see you soon");
        assertTrue(c.user("don't send it"));
        assertEquals("Okay, I won't send it.", c.last());
        assertFalse(c.waiting());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void noMakeItCasualIsAChangeNotACancel() {
        start("I will reach home by 7 this evening.");
        assertTrue(c.user("no, make it casual"));
        assertTrue(c.last(), c.last().contains("\"I'll reach home by 7 this evening.\""));
        assertTrue(sent.isEmpty());
    }

    @Test
    public void changeRecipient() {
        start("see you soon");
        assertTrue(c.user("send it to priya instead"));
        assertTrue(c.last(), c.last().startsWith("Okay, it's for Priya now. Here's your message to Priya:"));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Priya: See you soon."), sent);
    }

    @Test
    public void changeRecipientAsksWhichRaviBeforeMessaging() {
        Contact kumar = new Contact("5", "Ravi Kumar", "9876543210");
        Contact s = new Contact("6", "Ravi S", "9123456780");
        MessageFlow.lookups = (ctx, name, done) -> done.accept(
                name.equalsIgnoreCase("priya") ? java.util.Collections.singletonList(new Contact("2", "Priya", "9000000002"))
                        : java.util.Arrays.asList(kumar, s));
        start("see you soon");
        assertTrue(c.user("send it to ravi instead"));
        assertTrue(c.last(), c.last().startsWith("Which ravi?"));
        assertTrue(c.said.contains(kumar.getName() + " (3 2 1 0)") || c.last().contains("3 2 1 0"));
        assertTrue(c.user("Ravi S"));
        assertTrue(c.last(), c.last().startsWith("Okay, it's for Ravi S now."));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi S: See you soon."), sent);
    }

    @Test
    public void yesSendItToPriyaReadsItBackForPriya() {
        start("see you soon");
        assertTrue(c.user("yes, send it to priya"));
        assertTrue(c.last(), c.last().startsWith("Okay, it's for Priya now."));
        assertTrue(sent.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals(List.of("Priya: See you soon."), sent);
    }

    @Test
    public void sendItToTheSamePersonIsAYes() {
        MessageFlow.start(c, new Contact("1", "Ravi Kumar", "9876543210"), "see you soon", MessagingApps.App.SMS);
        assertTrue(c.user("english"));
        assertTrue(c.user("send it to ravi"));
        assertEquals(List.of("Ravi Kumar: See you soon."), sent);
        assertFalse(c.waiting());
    }

    @Test
    public void sameNameMatching() {
        assertTrue(MessageFlow.sameName("ravi", "Ravi Kumar"));
        assertTrue(MessageFlow.sameName("Ravi Kumar", "Ravi Kumar"));
        assertFalse(MessageFlow.sameName("rav", "Ravi Kumar"));
        assertFalse(MessageFlow.sameName("priya", "Ravi Kumar"));
        assertFalse(MessageFlow.sameName("", "Ravi"));
    }

    @Test
    public void unclearCountResetsAfterAChange() {
        start("see you soon");
        assertTrue(c.user("banana"));
        assertTrue(c.user("make it polite"));
        assertTrue(c.user("banana"));
        assertTrue(c.last(), c.last().startsWith("Sorry, shall I send it?"));
        assertTrue(sent.isEmpty());
    }

    @Test
    public void onlyFillersAsksAgain() {
        start("um uh");
        assertEquals("I didn't get the message. What should I say?", c.last());
        assertTrue(c.user("i will call you"));
        assertTrue(c.last(), c.last().contains("\"I will call you.\""));
    }

    @Test
    public void unknownRecipientAsksBeforeKeepingTheOldOne() {
        start("see you soon");
        assertTrue(c.user("send it to xyzzy"));
        assertTrue(c.last(), c.last().contains("I couldn't find xyzzy") && c.last().contains("Ravi"));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: See you soon."), sent);
    }

    @Test
    public void someoneElseAsksWho() {
        start("see you soon");
        assertTrue(c.user("someone else"));
        assertEquals("Who should I send it to?", c.last());
        assertTrue(c.user("priya"));
        assertTrue(c.last(), c.last().contains("Priya"));
    }

    @Test
    public void addWords() {
        start("i reached home");
        assertTrue(c.user("add see you tomorrow"));
        assertTrue(c.last(), c.last().contains("\"I reached home. See you tomorrow.\""));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: I reached home. See you tomorrow."), sent);
    }

    @Test
    public void addMoreAsksWhat() {
        start("i reached home");
        assertTrue(c.user("add more"));
        assertEquals("Sure. What should I add?", c.last());
        assertTrue(c.user("call me when you are free"));
        assertTrue(c.last(), c.last().contains("\"I reached home. Call me when you are free.\""));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: I reached home. Call me when you are free."), sent);
    }

    @Test
    public void changeTheMessage() {
        start("see you soon");
        assertTrue(c.user("change the message"));
        assertEquals("Sure. What would you like it to say?", c.last());
        assertTrue(c.user("i will be late"));
        assertTrue(c.last(), c.last().contains("\"I will be late.\""));
    }

    @Test
    public void unclearTwiceLetsGo() {
        start("see you soon");
        assertTrue(c.user("banana"));
        assertTrue(c.last(), c.last().startsWith("Sorry, shall I send it?"));
        assertFalse(c.user("banana"));
        assertTrue(sent.isEmpty());
    }

    /** The same turns as the Robolectric ConversationFlowTest, so its expectations are checked here too. */
    @Test
    public void politeUndoAddCasualCancel() {
        start(null);
        assertTrue(c.user("i will reached home by 7 today evening"));
        assertTrue(c.user("english"));
        assertTrue(c.last(), c.last().contains("I've tidied up the wording") && c.last().contains("I will reach home by 7 this evening."));
        assertTrue(c.user("make it polite"));
        assertTrue(c.last(), c.last().contains("Just to let you know, I will reach home by 7 this evening."));
        assertTrue(c.user("undo"));
        assertTrue(c.last(), c.last().contains("Okay, in your own words: \"I will reached home by 7 today evening.\""));
        assertTrue(c.user("add see you soon"));
        assertTrue(c.last(), c.last().contains("See you soon."));
        assertTrue(c.user("no, make it casual"));
        assertTrue(c.last(), c.last().contains("Shall I send it?"));
        assertTrue(c.user("don't send it"));
        assertEquals("Okay, I won't send it.", c.last());
        assertFalse(c.waiting());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void missingContactSaysSo() {
        MessageFlow.start(c, null, "hi", MessagingApps.App.SMS);
        assertEquals("I couldn't find that contact.", c.last());
        assertFalse(c.waiting());
    }
}
