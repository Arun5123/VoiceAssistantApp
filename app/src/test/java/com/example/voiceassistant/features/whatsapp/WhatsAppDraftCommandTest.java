package com.example.voiceassistant.features.whatsapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConversationState;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * BUG-B14-1 replay: suggested replies to a WhatsApp message were open, the owner said "answer everyone after 20 seconds" and
 * "is call answering on", and those became the reply ("Shall I send it?"). Now a feature's command asks "command or reply?"
 * first, and real replies still go straight to the read-back.
 */
public class WhatsAppDraftCommandTest {

    private static final class FakePhone implements WhatsAppFlow.Phone {
        final List<String> sent = new ArrayList<>();

        @Override
        public void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready) {
            ready.accept(List.of("Yes, I'll be there by 8.", "Sorry, I can't make it tonight.", "Let me check and tell you soon."));
        }

        @Override
        public boolean send(Chat chat, String text) {
            sent.add(chat.name + ": " + text);
            return true;
        }

        @Override public void markRead(Chat chat) { }
        @Override public boolean open(Chat chat) { return true; }
        @Override public String polish(String text) { return text; }
    }

    private FakeConversation c;
    private FakePhone phone;

    @Before
    public void setUp() {
        ConversationState.get().resetForTests(null);
        List<Chat> chats = new ArrayList<>();
        for (Chat ch : ChatBuilder.build(Samples.evening(), WhatsAppCommand.Apps.ALL)) {
            chats.add(new Chat(ch.app, ch.name, ch.group, ch.lines, ch.unread, true, ch.handles.get(0), ch.handles));
        }
        c = new FakeConversation(null);
        phone = new FakePhone();
        WhatsAppFlow.start(c, Digest.of(chats, false), phone);
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("One: "));
    }

    @Test
    public void bugB14_1_aSettingCommandIsNotTheReply() {
        assertTrue(c.user("answer everyone after 20 seconds"));
        assertTrue(c.last(), c.last().startsWith("Did you mean the command"));
        assertFalse(c.said.toString(), c.last().contains("Shall I send it?"));
        assertTrue(c.user("command"));
        assertTrue(c.said.toString(), c.said.contains("Okay, leaving the reply."));
        assertTrue(phone.sent.isEmpty());
        for (String s : c.said) assertFalse(s, s.startsWith("Your reply to Ravi: answer everyone"));
    }

    @Test
    public void bugB14_1_aStatusQuestionIsNotTheReplyUnlessTheOwnerSaysSo() {
        assertTrue(c.user("is call answering on"));
        assertTrue(c.last(), c.last().startsWith("Did you mean the command"));
        assertTrue(c.user("it's my reply"));
        assertTrue(c.last(), c.last().startsWith("Your reply to Ravi: "));
        assertTrue(c.last(), c.last().endsWith("Shall I send it?"));
        assertTrue(c.user("no"));
        assertTrue(phone.sent.isEmpty());
    }

    @Test
    public void realRepliesStillGoStraightToTheReadBack() {
        for (String reply : new String[]{"ok see you at 5", "I'll call you later", "good morning", "on my way"}) {
            setUp();
            assertTrue(reply, c.user(reply));
            assertTrue(reply + " -> " + c.last(), c.last().startsWith("Your reply to Ravi: "));
        }
        setUp();
        assertTrue(c.user("tell him I'm on the way"));
        assertTrue(c.last(), c.last().startsWith("Your reply to Ravi: ") && c.last().contains("on the way"));
        assertTrue(phone.sent.isEmpty());
    }
}
