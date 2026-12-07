package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Reviewer's tests: real-phone screen text, phrases users say, and replies that must not send to the wrong chat. */
public class ChatReviewTest {
    private static List<String> texts(ChatScreen s) {
        List<String> out = new ArrayList<>();
        for (ChatMessage m : s.messages) out.add(m.text);
        return out;
    }

    // ------------------------------------------------------------------ parser

    @Test
    public void android14TimesWithNarrowSpacesAreNotReadAsMessages() {
        // Android 14+ formats "9:05 pm" with U+202F; WhatsApp on the Samsung shows exactly that.
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online", "Hi", "9:05 pm", "‎Yesterday", "Ok", "10:15 PM"));
        assertEquals(Arrays.asList("Hi", "Ok"), texts(s));
        assertTrue(ChatParser.isNoise("9:05 pm"));
        assertTrue(ChatParser.isNoise("Yesterday 9:30 PM"));
    }

    @Test
    public void okSentIsAMessageOutsideTelegram() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online", "Did you pay the fees?", "Ok, sent", "9:06 pm"));
        assertEquals(Arrays.asList("Did you pay the fees?", "Ok, sent"), texts(s));
        assertFalse(s.messages.get(1).fromMe);
    }

    @Test
    public void whatsAppStatusWordsWrittenByPeopleAreMessages() {
        // WhatsApp ticks are images, so a "Sent" line there is Ravi's answer, not a delivery status.
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online", "Did you get the money?", "Sent", "Thanks"),
                Collections.emptySet(), ChatScreen.App.WHATSAPP);
        assertEquals(Arrays.asList("Did you get the money?", "Sent", "Thanks"), texts(s));
        for (ChatMessage m : s.messages) assertFalse(m.fromMe);
        assertEquals(ChatScreen.App.WHATSAPP, s.app);
    }

    @Test
    public void telegramStatusStillMarksOwnMessage() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Karthik", "last seen recently", "On my way, Seen"),
                Collections.emptySet(), ChatScreen.App.TELEGRAM);
        assertEquals(Collections.singletonList("On my way"), texts(s));
        assertTrue(s.messages.get(0).fromMe);
    }

    @Test
    public void sharedPhoneNumberIsAMessageNotASender() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online", "Here is Selvi's number", "98765 43210", "Call her", "9:06 pm"));
        assertFalse(s.group);
        assertEquals(Arrays.asList("Here is Selvi's number", "98765 43210", "Call her"), texts(s));
        assertNull(s.messages.get(2).sender);
    }

    @Test
    public void messagesThatMentionNoticeWordsAreKept() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Ravi", "online",
                "Your security code with Ravi changed. Tap to learn more.", "2 UNREAD MESSAGES",
                "What's the security code for the gate?", "I have 3 unread messages lol"));
        assertEquals(Arrays.asList("What's the security code for the gate?", "I have 3 unread messages lol"), texts(s));
    }

    @Test
    public void nullKnownNamesDoNotCrash() {
        assertEquals(1, ChatParser.parse(Arrays.asList("Ravi", "Hi"), null).messages.size());
    }

    @Test
    public void groupSenderWithPlusNumberStillWorks() {
        ChatScreen s = ChatParser.parse(Arrays.asList("Family", "tap here for group info", "+91 98765 43210", "Reached home"),
                new HashSet<>());
        assertTrue(s.group);
        assertEquals("+91 98765 43210", s.messages.get(0).sender);
    }

    // ------------------------------------------------------------------ commands

    @Test
    public void pronounsMeanTheChatOnScreen() {
        ChatCommand.Request r = ChatCommand.parse("what did she say on whatsapp");
        assertTrue(r.thisChat);
        assertEquals(ChatScreen.App.WHATSAPP, r.app);
        assertTrue(ChatCommand.parse("read my chat with him").thisChat);
        assertNull(ChatCommand.parse("what did you say on whatsapp"));
        assertNull(ChatCommand.parse("what did i send on whatsapp"));
        assertNull(ChatCommand.parse("read today's chat"));
    }

    @Test
    public void morePhrasings() {
        assertEquals("wife", ChatCommand.parse("read my chat with my wife").name);
        assertEquals("ravi", ChatCommand.parse("read ravi's whatsapp chat").name);
        assertEquals("ravi kumar", ChatCommand.parse("read ravi kumar's chat").name);
        assertEquals("ravi", ChatCommand.parse("read the chat from ravi").name);
        assertTrue(ChatCommand.parse("read whatsapp chat").thisChat);
        assertTrue(ChatCommand.parse("read chat").thisChat);
        assertTrue(ChatCommand.parse("read this group chat").thisChat);
        assertTrue(ChatCommand.parse("read the messages in this chat").thisChat);
        assertEquals(ChatScreen.App.WHATSAPP, ChatCommand.parse("read this whatsapp chat").app);
        // Still left to the notification reader, the screen reader and messaging.
        for (String c : new String[]{"read my messages from ravi", "read my whatsapp messages", "read this screen",
                "read the message", "what did i miss", "read this page", "read ravi's message"}) {
            assertFalse(c, ChatCommand.matches(c));
        }
    }

    @Test
    public void sayThatAgainIsARepeatNotAReply() {
        assertTrue(ChatCommand.isAgainOnly("say that again"));
        assertTrue(ChatCommand.isAgainOnly("read it again"));
        assertTrue(ChatCommand.isAgainOnly("repeat"));
        assertFalse(ChatCommand.wantsReply("say that again"));
        assertFalse(ChatCommand.isAgainOnly("tell him i'll call again"));
        assertTrue(ChatCommand.wantsReply("tell him i'll call again"));
        assertFalse(ChatCommand.isAgainOnly("say"));
    }

    @Test
    public void namedRepliesAndOtherRecipients() {
        assertTrue(ChatCommand.wantsReply("tell ravi i'm coming", "Ravi Kumar"));
        assertEquals("i'm coming", ChatCommand.replyBody("tell ravi i'm coming", "Ravi Kumar"));
        assertEquals("ok", ChatCommand.replyBody("message ravi kumar ok", "Ravi Kumar"));
        assertEquals("hi", ChatCommand.replyBody("send a message to ravi saying hi", "Ravi Kumar"));
        assertTrue(ChatCommand.toSomeoneElse("send a message to priya saying hi", "Ravi Kumar"));
        assertTrue(ChatCommand.toSomeoneElse("send a whatsapp message to amma", "Ravi Kumar"));
        assertFalse(ChatCommand.toSomeoneElse("send a message to ravi saying hi", "Ravi Kumar"));
        assertFalse(ChatCommand.toSomeoneElse("send a reply to him", "Ravi Kumar"));
        assertFalse(ChatCommand.toSomeoneElse("send it", "Ravi Kumar"));
        // "tell priya ..." isn't about Ravi: no rewrite, so it isn't taken as a reply with a body "priya ...".
        assertFalse(ChatCommand.wantsReply("tell priya i'm coming", "Ravi Kumar"));
    }

    @Test
    public void sendCommandUsesPlainNames() {
        assertEquals("send a whatsapp message to Amma", ChatCommand.sendCommand("Amma ❤️", ChatScreen.App.WHATSAPP, null));
        assertEquals("send a message to Ravi office saying ok",
                ChatCommand.sendCommand("Ravi (office)", ChatScreen.App.UNKNOWN, "ok"));
    }

    // ------------------------------------------------------------------ conversation

    private static ChatScreen oneToOne() {
        return ChatParser.parse(Arrays.asList("Ravi Kumar", "online", "Reached?", "9:02 am", "Call me when free", "9:05 am"));
    }

    @Test
    public void sayThatAgainRepeatsAndSendsNothing() {
        ChatReplyFlowTest.Fake c = new ChatReplyFlowTest.Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> ran.add(cmd));
        String first = c.last();
        assertTrue(c.user("say that again"));
        assertEquals(first, c.last());
        assertTrue(ran.isEmpty());
        assertTrue(c.waiting());
    }

    @Test
    public void messageForSomeoneElseRunsAsANewCommand() {
        ChatReplyFlowTest.Fake c = new ChatReplyFlowTest.Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> ran.add(cmd));
        assertFalse(c.user("send a message to priya saying hi"));
        assertTrue(ran.isEmpty());
    }

    @Test
    public void tellByNameRepliesInThisChat() {
        ChatReplyFlowTest.Fake c = new ChatReplyFlowTest.Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> ran.add(cmd));
        assertTrue(c.user("tell ravi i'll call in ten minutes"));
        assertEquals(Collections.singletonList("send a whatsapp message to Ravi Kumar saying i'll call in ten minutes"), ran);
    }

    @Test
    public void runnerThatCannotRunTellsTheUserWhatToSay() {
        ChatReplyFlowTest.Fake c = new ChatReplyFlowTest.Fake();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> false);
        assertTrue(c.user("yes"));
        assertEquals("Say: \"send a whatsapp message to Ravi Kumar\".", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void notNowEndsWithoutSending() {
        ChatReplyFlowTest.Fake c = new ChatReplyFlowTest.Fake();
        List<String> ran = new ArrayList<>();
        ChatReplyFlow.present(c, oneToOne(), "Ravi Kumar", true, ChatScreen.App.WHATSAPP, cmd -> ran.add(cmd));
        assertTrue(c.user("no don't reply"));
        assertEquals("Okay.", c.last());
        assertTrue(ran.isEmpty());
    }

    /** Replies in Tamil when the user asked for Tamil. */
    static final class TamilFake implements Conversation {
        final List<String> said = new ArrayList<>();
        @Override public Context context() { return null; }
        @Override public boolean tamil() { return true; }
        @Override public String t(String tamil, String english) { return tamil; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); }
        @Override public void progress(String text, Runnable after) { said.add(text); }
        @Override public void ask(String q, Reply handler) { said.add(q); }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return null; }
        @Override public boolean isYes(String r) { return false; }
        @Override public boolean isNo(String r) { return false; }
    }

    @Test
    public void tamilWording() {
        TamilFake c = new TamilFake();
        ChatReplyFlow.present(c, oneToOne(), "ரவி", true, ChatScreen.App.WHATSAPP, cmd -> true);
        String q = c.said.get(c.said.size() - 1);
        assertTrue(q, q.startsWith("ரவி உடனான உரையாடலில் கடைசி 2 செய்திகள்:"));
        assertTrue(q, q.endsWith("பதில் அனுப்பட்டுமா?"));
        ChatReplyFlow.present(c, ChatParser.parse(null), null, false, null, null);
        assertTrue(c.said.get(c.said.size() - 1).startsWith("திரையில்"));
    }
}
