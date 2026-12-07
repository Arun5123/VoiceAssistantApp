package com.example.voiceassistant.features.whatsapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The conversation after the summary, with a scripted user and a fake phone. */
public class WhatsAppFlowTest {

    /** Records what would be sent; never touches a real app. */
    private static final class FakePhone implements WhatsAppFlow.Phone {
        final List<String> sent = new ArrayList<>();
        final List<String> read = new ArrayList<>();
        final List<String> askedAbout = new ArrayList<>();

        @Override
        public void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready) {
            askedAbout.add(sender + ": " + message);
            ready.accept(List.of("Yes, I'll be there by 8.", "Sorry, I can't make it tonight.", "Let me check and tell you soon."));
        }

        @Override
        public boolean send(Chat chat, String text) {
            sent.add(chat.name + ": " + text);
            return true;
        }

        @Override public void markRead(Chat chat) { read.add(chat.name); }
        @Override public boolean open(Chat chat) { return true; }
        @Override public String polish(String text) { return text; }
    }

    /** The evening sample, with every person and group able to reply from its notification. */
    private static Digest digest() {
        List<Chat> chats = new ArrayList<>();
        for (Chat c : ChatBuilder.build(Samples.evening(), WhatsAppCommand.Apps.ALL)) {
            chats.add(new Chat(c.app, c.name, c.group, c.lines, c.unread, true, c.handles.get(0), c.handles));
        }
        return Digest.of(chats, false);
    }

    @Test
    public void pickANumberThenConfirm() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        assertTrue(c.last(), c.last().endsWith("Shall I suggest a reply to Ravi?"));
        assertTrue(c.user("yes"));
        assertEquals("Ravi: Hey Party at Karthik's place Are you coming tonight?", phone.askedAbout.get(0));
        assertTrue(c.last(), c.last().startsWith("One: Yes, I'll be there by 8. Two:"));
        assertTrue(c.user("two"));
        assertEquals("Your reply to Ravi: Sorry, I can't make it tonight. Shall I send it?", c.last());
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: Sorry, I can't make it tonight."), phone.sent);
        assertTrue(c.last(), c.last().startsWith("Sent.") && c.last().endsWith("Shall I suggest a reply to Amma?"));
    }

    @Test
    public void ownWordsReadBackAndNoMeansNotSent() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("yes");
        assertTrue(c.user("say I'll call you in ten minutes"));
        assertEquals("Your reply to Ravi: I'll call you in ten minutes. Shall I send it?", c.last());
        assertTrue(c.user("no"));
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.last(), c.last().endsWith("Shall I suggest a reply to Amma?"));
    }

    @Test
    public void skipPromotionsAndStop() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        assertTrue(c.user("skip"));
        assertTrue(phone.read.contains("Ravi"));
        assertTrue(c.last(), c.last().contains("Amma"));
        assertTrue(c.user("read the promotions"));
        assertTrue(c.said.get(c.said.size() - 2).startsWith("Zomato:"));
        assertTrue(c.last(), c.last().contains("Amma"));
        assertTrue(c.user("stop"));
        assertFalse(c.waiting());
        assertTrue(phone.sent.isEmpty());
    }

    @Test
    public void walkEndsAndOffersPromotions() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("next"); // Ravi
        c.user("next"); // Amma
        assertTrue(c.last(), c.last().endsWith("Shall I suggest a reply to the Family group?"));
        c.user("no");
        assertEquals("That's all your chats. Shall I read the promotions?", c.last());
        c.user("yes");
        assertTrue(c.last(), c.last().startsWith("Zomato:"));
        assertFalse(c.waiting());
    }

    /** Reviewer: a yes with doubt in it ("okay, is that right") sends nothing until a plain yes. */
    @Test
    public void doubtfulYesAsksAgainBeforeSending() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("yes");
        c.user("one");
        assertTrue(c.user("okay is that right"));
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.last(), c.last().startsWith("Shall I send it exactly as I read it?"));
        assertTrue(c.user("okay but wait"));
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.user("yes send it"));
        assertEquals(List.of("Ravi: Yes, I'll be there by 8."), phone.sent);
    }

    /** Reviewer: "okay but make it shorter" / "please change it" asks for new words; the old text is never sent. */
    @Test
    public void changeRequestAsksForNewWords() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("yes");
        c.user("two");
        assertTrue(c.user("okay but make it shorter"));
        assertTrue(phone.sent.isEmpty());
        assertEquals("Okay, what shall I say instead?", c.last());
        assertTrue(c.user("Can't come today"));
        assertEquals("Your reply to Ravi: Can't come today. Shall I send it?", c.last());
        assertTrue(c.user("please change it"));
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.user("say I'll call you later"));
        assertTrue(c.user("yes"));
        assertEquals(List.of("Ravi: I'll call you later"), phone.sent);
    }

    /** Reviewer: "stop" at the read-back ends everything, nothing sent, nothing left waiting. */
    @Test
    public void stopAtReadBackSendsNothing() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("yes");
        c.user("three");
        assertTrue(c.user("stop"));
        assertTrue(phone.sent.isEmpty());
        assertFalse(c.waiting());
    }

    /** Reviewer (resumed): "yes please" / "okay send it" at the options asks which one; it is never read back as the reply. */
    @Test
    public void yesWithoutAChoiceAsksWhichOne() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        c.user("yes");
        assertTrue(c.user("yes please"));
        assertEquals("Which one? Say one, two or three.", c.last());
        assertTrue(c.user("okay send it"));
        assertEquals("Which one? Say one, two or three.", c.last());
        assertTrue(c.user("the third one"));
        assertEquals("Your reply to Ravi: Let me check and tell you soon. Shall I send it?", c.last());
        assertTrue(phone.sent.isEmpty());
        assertTrue(c.user("no"));
        assertTrue(phone.sent.isEmpty());
    }

    /** Reviewer (resumed): skipping every chat and declining the promotions ends cleanly, nothing sent. */
    @Test
    public void everyoneSkippedEndsWithoutSending() {
        FakeConversation c = new FakeConversation(null);
        FakePhone phone = new FakePhone();
        WhatsAppFlow.start(c, digest(), phone);
        for (int i = 0; i < 10 && c.waiting() && !c.last().endsWith("Shall I read the promotions?"); i++) c.user("skip");
        assertEquals("That's all your chats. Shall I read the promotions?", c.last());
        assertTrue(c.user("no"));
        assertFalse(c.waiting());
        assertTrue(phone.sent.isEmpty());
    }

    @Test
    public void groupReplyNamesTheSender() {
        Digest d = digest();
        assertEquals("Family: Priya", WhatsAppFlow.senderFor(d.groups.get(0)));
        assertEquals("Ravi", WhatsAppFlow.senderFor(d.people.get(0)));
    }
}
