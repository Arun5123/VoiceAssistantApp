package com.example.voiceassistant.features.inbox;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.Test;

public class InboxFlowTest {
    /** Opens chats from a script, records what was suggested, sent and closed. */
    private static final class FakePhone implements InboxFlow.Phone {
        final Map<String, ChatReader.Result> screens = new HashMap<>();
        final List<String> asked = new ArrayList<>();
        final List<String> sent = new ArrayList<>();
        final List<String> closed = new ArrayList<>();
        boolean sendWorks = true;

        @Override
        public void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready) {
            asked.add(sender + ": " + message);
            if (message.contains("free")) {
                ready.accept(Arrays.asList("Hey Ravi, yes I'm free this evening. What's the plan?",
                        "Tomorrow works, what time are you thinking?", "Sorry Ravi, I'm busy tomorrow. Can we do the weekend?"));
            } else if (message.contains("doing good")) {
                ready.accept(Arrays.asList("I'm doing great, thanks for asking! How about you?", "All good here! How are you?"));
            } else {
                ready.accept(Arrays.asList("Sounds good!", "Okay, see you then."));
            }
        }

        @Override
        public void open(InboxItem item, Consumer<ChatReader.Result> read) {
            read.accept(screens.get(item.name()));
        }

        @Override
        public void send(InboxItem item, String text, Consumer<Boolean> done) {
            if (sendWorks) sent.add(item.name() + ": " + text);
            done.accept(sendWorks);
        }

        @Override
        public void close(InboxItem item) {
            closed.add(item.name());
        }

        @Override
        public String polish(String text) {
            return Character.toUpperCase(text.charAt(0)) + text.substring(1) + (text.endsWith(".") ? "" : ".");
        }
    }

    private static ChatReader.Result incoming(String... texts) {
        List<ChatReader.Message> m = new ArrayList<>();
        for (String t : texts) m.add(new ChatReader.Message(null, t));
        return new ChatReader.Result(m, false, null);
    }

    private static FakePhone phone() {
        FakePhone p = new FakePhone();
        p.screens.put("Ravi", incoming("Hi", "Are you free tomorrow?"));
        p.screens.put("Anitha", incoming("Are you doing good?"));
        List<ChatReader.Message> fam = new ArrayList<>();
        fam.add(new ChatReader.Message("Amma", "Dinner at 8"));
        fam.add(new ChatReader.Message("Appa", "Bring sweets"));
        p.screens.put("Family", new ChatReader.Result(fam, false, null));
        p.screens.put("Kumar", new ChatReader.Result(new ArrayList<>(), true, "Can you send the document by Friday?"));
        return p;
    }

    private static String said(FakeConversation c) {
        return String.join(" | ", c.said);
    }

    private static FakeConversation started(FakePhone p) {
        FakeConversation c = new FakeConversation(null);
        InboxFlow.start(c, InboxDigestTest.whatsappDigest(), p);
        return c;
    }

    @Test
    public void summaryThenPromotionsQuestion() {
        FakeConversation c = started(phone());
        assertTrue(c.last(), c.last().startsWith("On WhatsApp, 2 people and 1 group are waiting for a reply."));
        assertTrue(c.last(), c.last().endsWith("You also have 2 promotional messages, want me to list them?"));
    }

    @Test
    public void listPromotionsThenStart() {
        FakeConversation c = started(phone());
        assertTrue(c.user("yes list them"));
        assertEquals("They're from Zomato and Swiggy. Shall we reply to them one by one? I'll start with Ravi.", c.last());
    }

    @Test
    public void pickSendOnlyAfterYes() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        assertTrue(c.user("no"));
        assertTrue(c.user("yes"));
        assertEquals("WhatsApp: Ravi", "Ravi: Hi Are you free tomorrow?", p.asked.get(0));
        assertTrue(c.last(), c.last().startsWith("Ravi wrote: Hi. Are you free tomorrow? You could say. One: Hey Ravi, yes I'm free"));
        assertTrue(c.user("one"));
        assertEquals("Your reply to Ravi: Hey Ravi, yes I'm free this evening. What's the plan? Shall I send it?", c.last());
        assertTrue(p.sent.isEmpty());
        assertTrue(c.user("yes send it"));
        assertEquals(Arrays.asList("Ravi: Hey Ravi, yes I'm free this evening. What's the plan?"), p.sent);
        assertTrue(said(c), said(c).contains("Sent. Opening Anitha's chat."));
        assertTrue(c.last(), c.last().startsWith("Anitha wrote: Are you doing good?"));
        assertTrue(c.last(), c.last().contains("I'm doing great, thanks for asking! How about you?"));
    }

    @Test
    public void skipNextAndStop() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(c.user("skip"));
        assertTrue(c.last(), c.last().contains("Anitha"));
        assertTrue(c.user("next"));
        assertTrue(c.last(), c.last().contains("In Family: Amma said: Dinner at 8. Appa said: Bring sweets."));
        assertEquals("Family: Appa: Dinner at 8 Bring sweets", p.asked.get(2));
        assertTrue(c.user("stop"));
        assertEquals("Okay, I'll stop here.", c.last());
        assertFalse(c.waiting());
        assertTrue(p.sent.isEmpty());
        assertEquals(Arrays.asList("Ravi", "Anitha", "Family"), p.closed);
    }

    @Test
    public void readItAgainAndChangeIt() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(c.user("read it again"));
        assertTrue(c.last(), c.last().startsWith("Ravi wrote: Hi. Are you free tomorrow? You could say. One:") && c.last().endsWith("Which one?"));
        assertTrue(c.user("change it"));
        assertEquals("What would you like to say to Ravi?", c.last());
        assertTrue(c.user("i'll call you tonight"));
        assertEquals("Your reply to Ravi: I'll call you tonight. Shall I send it?", c.last());
        assertTrue(c.user("change it"));
        assertEquals("Okay, what should it say?", c.last());
        assertTrue(c.user("say see you at 7"));
        assertEquals("Your reply to Ravi: See you at 7. Shall I send it?", c.last());
        assertTrue(c.user("no"));
        assertTrue(p.sent.isEmpty());
        assertTrue(c.last(), c.last().startsWith("Okay, not that one."));
    }

    @Test
    public void dictatedReplyRightAway() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(c.user("tell Ravi I'm free after 6"));
        assertEquals("Your reply to Ravi: I'm free after 6. Shall I send it?", c.last());
        c.user("yes");
        assertEquals(Arrays.asList("Ravi: I'm free after 6."), p.sent);
    }

    @Test
    public void alreadyRepliedIsSkipped() {
        FakePhone p = phone();
        p.screens.put("Ravi", new ChatReader.Result(new ArrayList<>(), true, "Yes, see you"));
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(said(c), said(c).contains("You've already replied to Ravi. Opening Anitha's chat."));
        assertTrue(c.last(), c.last().contains("Anitha wrote"));
    }

    @Test
    public void couldNotOpenGoesByPreview() {
        FakePhone p = phone();
        p.screens.remove("Ravi");
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(c.last(), c.last().startsWith("I couldn't open it, so I'll go by what the list showed. Ravi asked: Are you free tomorrow?"));
    }

    @Test
    public void followUpAtTheEnd() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        c.user("skip");
        c.user("skip");
        c.user("skip");
        assertTrue(c.last(), c.last().contains("You wrote to Kumar: Can you send the document by Friday? No answer yet."));
        assertTrue(c.last(), c.last().contains("just a gentle reminder about the document"));
        c.user("two");
        c.user("yes");
        assertEquals(Arrays.asList("Kumar: Hey Kumar, just checking in on my last message. No rush, let me know when you can."), p.sent);
        assertEquals("Sent. That's everyone. I sent one reply.", c.last());
    }

    @Test
    public void followUpAnsweredSinceIsSkipped() {
        FakePhone p = phone();
        p.screens.put("Kumar", incoming("Sending it tonight"));
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        c.user("skip");
        c.user("skip");
        c.user("skip");
        assertTrue(c.last(), c.last().contains("Kumar has answered since."));
        assertTrue(c.last(), c.last().endsWith("That's all of them."));
    }

    @Test
    public void failedSendIsHonest() {
        FakePhone p = phone();
        p.sendWorks = false;
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        c.user("one");
        c.user("yes");
        assertTrue(said(c), said(c).contains("Sorry, I couldn't send that one. The text may still be in the box"));
        assertTrue(p.sent.isEmpty());
    }

    @Test
    public void unrelatedReplyIsPassedOn() {
        FakeConversation c = started(phone());
        c.user("no");
        c.user("yes");
        assertFalse(c.user("what's the weather like"));
    }

    @Test
    public void yesWithoutChoiceAsksWhich() {
        FakePhone p = phone();
        FakeConversation c = started(p);
        c.user("no");
        c.user("yes");
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Which one should I send?"));
        assertTrue(p.sent.isEmpty());
    }

    @Test
    public void onlyPromotions() {
        List<ListRow> rows = ChatListAdapter.of(InboxApp.WHATSAPP).parseAll(Arrays.asList(
                RawRow.of("Zomato", "4:00 pm", "Flat 50% off on your next order!", "1")));
        FakeConversation c = new FakeConversation(null);
        InboxFlow.start(c, InboxDigest.of(InboxApp.WHATSAPP, rows, InboxDigestTest.NOW), phone());
        assertEquals("You have 1 promotional message, want me to list them?", c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay.", c.last());
    }

    @Test
    public void nothingAtAll() {
        FakeConversation c = new FakeConversation(null);
        InboxFlow.start(c, InboxDigest.of(InboxApp.TELEGRAM, new ArrayList<>(), InboxDigestTest.NOW), phone());
        assertEquals("Nobody on Telegram is waiting for a reply.", c.last());
        assertFalse(c.waiting());
    }
}
