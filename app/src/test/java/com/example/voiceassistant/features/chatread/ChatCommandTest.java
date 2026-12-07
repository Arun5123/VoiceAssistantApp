package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChatCommandTest {
    @Test
    public void readThisChat() {
        for (String c : new String[]{"read this chat", "read the chat", "read this conversation", "read my chat",
                "read this whatsapp chat", "read the last messages in this chat", "what does this chat say", "read out this chat"}) {
            ChatCommand.Request r = ChatCommand.parse(c);
            assertTrue(c, r != null && r.thisChat);
        }
    }

    @Test
    public void readChatWithSomeone() {
        ChatCommand.Request r = ChatCommand.parse("read my whatsapp chat with ravi");
        assertFalse(r.thisChat);
        assertEquals("ravi", r.name);
        assertEquals(ChatScreen.App.WHATSAPP, r.app);

        r = ChatCommand.parse("read my chat with ravi kumar please");
        assertEquals("ravi kumar", r.name);
        assertEquals(ChatScreen.App.WHATSAPP, r.app);

        r = ChatCommand.parse("read the conversation with amma on whatsapp");
        assertEquals("amma", r.name);

        r = ChatCommand.parse("check my messages with priya");
        assertEquals("priya", r.name);

        r = ChatCommand.parse("read my telegram chat with karthik");
        assertEquals(ChatScreen.App.TELEGRAM, r.app);

        r = ChatCommand.parse("what did ravi say on whatsapp");
        assertEquals("ravi", r.name);
        assertEquals(ChatScreen.App.WHATSAPP, r.app);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String c : new String[]{"read this screen", "read my whatsapp messages", "read my notifications",
                "read my messages from ravi", "send a whatsapp message to ravi", "chat with me", "read my diary",
                "read this page", "what did ravi say", "read the message"}) {
            assertFalse(c, ChatCommand.matches(c));
        }
    }

    @Test
    public void replyAnswers() {
        assertTrue(ChatCommand.wantsReply("reply"));
        assertTrue(ChatCommand.wantsReply("yes tell him i'm coming"));
        assertTrue(ChatCommand.wantsReply("send it"));
        assertFalse(ChatCommand.wantsReply("what time is it"));
        assertNull(ChatCommand.replyBody("reply"));
        assertNull(ChatCommand.replyBody("send it"));
        assertNull(ChatCommand.replyBody("yes reply to him"));
        assertEquals("i'm coming", ChatCommand.replyBody("yes tell him i'm coming"));
        assertEquals("ok see you", ChatCommand.replyBody("reply saying ok see you"));
        assertEquals("no", ChatCommand.replyBody("tell her no"));
        assertEquals("i'll call later", ChatCommand.replyBody("say i'll call later"));
        assertTrue(ChatCommand.wantsAgain("read it again"));
    }

    @Test
    public void sendCommands() {
        assertEquals("send a whatsapp message to Ravi", ChatCommand.sendCommand("Ravi", ChatScreen.App.WHATSAPP, null));
        assertEquals("send a telegram message to Karthik saying on my way",
                ChatCommand.sendCommand("Karthik", ChatScreen.App.TELEGRAM, "on my way"));
        assertEquals("send a message to Dad", ChatCommand.sendCommand("Dad", ChatScreen.App.SMS, null));
        assertEquals("send a message to Dad", ChatCommand.sendCommand("Dad", ChatScreen.App.UNKNOWN, ""));
    }
}
