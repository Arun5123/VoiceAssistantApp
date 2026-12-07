package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Conversation tests for "read the chat, then Shall I reply?". Nothing is sent: the runner only records. */
public class ChatReplyFlowTest {
    /** A scripted user (like assist.FakeConversation, which the feature kit doesn't compile). */
    static final class Fake implements Conversation {
        final List<String> said = new ArrayList<>();
        private Reply pending;

        boolean user(String text) {
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text);
        }

        String last() { return said.isEmpty() ? "" : said.get(said.size() - 1); }
        boolean waiting() { return pending != null; }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void progress(String text, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void ask(String q, Reply handler) { said.add(q); pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return null; }
        @Override public boolean isYes(String r) { return r.matches("(?i).*\\b(yes|yeah|ok|okay|sure|send it|do it)\\b.*") && !isNo(r); }
        @Override public boolean isNo(String r) { return r.matches("(?i).*\\b(no|nope|cancel|don't|stop)\\b.*"); }
    }

    private static ChatScreen oneToOne() {
        return ChatParser.parse(Arrays.asList("Ravi Kumar", "online", "Reached?", "9:02 am", "Call me when free", "9:05 am", "Message"));
    }

    @Test
    public void readsAndHandsReplyToTheMessagingCommand() {
        Fake c = new Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), null, false, null, cmd -> ran.add(cmd));
        assertEquals("Your chat with Ravi Kumar, the last 2 messages: Reached? Call me when free. Shall I reply?", c.last());
        assertTrue(c.user("yes tell him i'll call in ten minutes"));
        // The screen didn't say which app: the messaging flow will ask.
        assertEquals(Arrays.asList("send a message to Ravi Kumar saying i'll call in ten minutes"), ran);
    }

    @Test
    public void plainYesRunsTheSendCommandWithoutBody() {
        Fake c = new Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> ran.add(cmd));
        assertTrue(c.user("yes"));
        assertEquals(Arrays.asList("send a whatsapp message to Ravi Kumar"), ran);
        assertEquals("Okay.", c.last());
    }

    @Test
    public void withoutRunnerTellsWhatToSay() {
        Fake c = new Fake();
        ChatReplyFlow.present(c, oneToOne(), null, false, null, null);
        assertTrue(c.user("reply"));
        assertEquals("Say: \"send a message to Ravi Kumar\".", c.last());
    }

    @Test
    public void noEndsAndUnrelatedRunsAsNewCommand() {
        Fake c = new Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), null, false, null, cmd -> ran.add(cmd));
        assertFalse(c.user("what's the weather today"));
        assertTrue(ran.isEmpty());

        c = new Fake();
        ChatReplyFlow.present(c, oneToOne(), null, false, null, cmd -> ran.add(cmd));
        assertTrue(c.user("no"));
        assertEquals("Okay.", c.last());
        assertTrue(ran.isEmpty());
    }

    @Test
    public void againReadsOnceMore() {
        Fake c = new Fake();
        ChatReplyFlow.present(c, oneToOne(), null, false, null, cmd -> true);
        String first = c.last();
        assertTrue(c.user("read it again"));
        assertEquals(first, c.last());
        assertTrue(c.waiting());
    }

    @Test
    public void groupsAreReadWithoutReplyOffer() {
        Fake c = new Fake();
        ChatScreen group = ChatParser.parse(Arrays.asList("Office team", "tap here for group info", "~ Selvi", "Meeting at 4"));
        ChatReplyFlow.present(c, group, null, false, null, cmd -> true);
        assertEquals("In Office team, the last message: Selvi: Meeting at 4.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void emptyScreensExplain() {
        Fake c = new Fake();
        ChatReplyFlow.present(c, ChatParser.parse(null), null, false, null, null);
        assertTrue(c.last(), c.last().contains("Open the chat first"));

        ChatReplyFlow.present(c, ChatParser.parse(Arrays.asList("Ravi", "online")), "Ravi", true, ChatScreen.App.WHATSAPP, null);
        assertTrue(c.last(), c.last().contains("Your chat with Ravi is open"));

        ChatReplyFlow.present(c, ChatParser.parse(Arrays.asList("Chats", "Calls", "Updates")), null, false, null, null);
        assertTrue(c.last(), c.last().contains("list of chats"));

        ChatReplyFlow.present(c, ChatParser.parse(Arrays.asList("Phone number shared via url is invalid.")), "Ravi", true, null, null);
        assertEquals("Ravi doesn't seem to be on WhatsApp.", c.last());
    }

    @Test
    public void numbersAndContactPicking() {
        assertEquals("919876543210", ChatNumbers.international("+91 98765 43210", "91"));
        assertEquals("919876543210", ChatNumbers.international("098765 43210", "91"));
        assertEquals("919876543210", ChatNumbers.international("9876543210", "91"));
        assertEquals("14155550123", ChatNumbers.international("+1 (415) 555-0123", "91"));
        assertEquals("447700900123", ChatNumbers.international("0044 7700 900123", "91"));
        assertEquals(null, ChatNumbers.international("12345", "91"));
        assertEquals(null, ChatNumbers.international(null, "91"));

        List<Contact> options = Arrays.asList(new Contact("1", "Ravi Kumar", "1"), new Contact("2", "Ravi Shankar", "2"));
        assertEquals("2", ChatReadFeature.pick("ravi shankar", options).getId());
        assertEquals("1", ChatReadFeature.pick("kumar", options).getId());
        assertEquals("2", ChatReadFeature.pick("the second one", options).getId());
        assertEquals(null, ChatReadFeature.pick("ravi", options));
    }

    @Test
    public void featureMatches() {
        ChatReadFeature f = new ChatReadFeature();
        assertTrue(f.matches("read this chat"));
        assertTrue(f.matches("read my whatsapp chat with ravi"));
        assertFalse(f.matches("read this screen"));
        assertTrue(f.overridesBuiltIns());
    }
}
