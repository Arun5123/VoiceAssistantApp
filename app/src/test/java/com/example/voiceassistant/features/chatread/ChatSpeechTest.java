package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class ChatSpeechTest {
    private static ChatScreen screen(boolean group, ChatMessage... m) {
        return new ChatScreen("Ravi", ChatScreen.App.WHATSAPP, group, false, false, Arrays.asList(m));
    }

    @Test
    public void oneToOneWithoutAttribution() {
        String s = ChatSpeech.speak(screen(false, new ChatMessage(null, "Reached?", false),
                new ChatMessage(null, "Call me when free", false)), "Ravi", 8, false);
        assertEquals("Your chat with Ravi, the last 2 messages: Reached? Call me when free.", s);
    }

    @Test
    public void ownMessagesAndTheReplyAfterThem() {
        String s = ChatSpeech.speak(screen(false, new ChatMessage(null, "Call me after work", false),
                new ChatMessage(null, "Will do", true), new ChatMessage(null, "Ok", false)), "Dad", 8, false);
        assertEquals("Your chat with Dad, the last 3 messages: Call me after work. You: Will do. Dad: Ok.", s);
    }

    @Test
    public void groupSendersAreNamedOnce() {
        String s = ChatSpeech.speak(screen(true, new ChatMessage("Priya", "Dinner at 8?", false),
                new ChatMessage("Priya", "Or 9", false), new ChatMessage("Selvi", "Photo", false)), "Family", 8, false);
        assertEquals("In Family, the last 3 messages: Priya: Dinner at 8? Or 9. Selvi: a photo.", s);
    }

    @Test
    public void onlyTheLastMessagesAreRead() {
        List<ChatMessage> many = new ArrayList<>();
        for (int i = 1; i <= 12; i++) many.add(new ChatMessage(null, "m" + i, false));
        ChatScreen sc = new ChatScreen("Ravi", ChatScreen.App.WHATSAPP, false, false, false, many);
        String s = ChatSpeech.speak(sc, "Ravi", 8, false);
        assertTrue(s, s.startsWith("Your chat with Ravi, the last 8 messages: m5."));
        assertTrue(s, s.endsWith("m12."));
    }

    @Test
    public void singleMessageAndNoName() {
        assertEquals("The last message: Hi.", ChatSpeech.speak(new ChatScreen(null, ChatScreen.App.UNKNOWN, false, false, false,
                Arrays.asList(new ChatMessage(null, "Hi", false))), null, 8, false));
    }

    @Test
    public void tamilIntro() {
        assertEquals("ரவி உடனான உரையாடலில் கடைசி 2 செய்திகள்:", ChatSpeech.intro("ரவி", 2, false, true));
    }

    @Test
    public void longMessagesAreCut() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 100; i++) sb.append("word ");
        String t = ChatSpeech.text(sb.toString(), false);
        assertTrue(t.length() <= ChatSpeech.MAX_CHARS + 2);
        assertTrue(t.endsWith("…"));
        assertEquals("a deleted message.", ChatSpeech.text("This message was deleted", false));
        assertEquals("a voice message.", ChatSpeech.text("Voice message", false));
    }
}
