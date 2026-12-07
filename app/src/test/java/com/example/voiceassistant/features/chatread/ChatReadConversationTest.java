package com.example.voiceassistant.features.chatread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.provider.Settings;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * "Read this chat" on Robolectric: without Accessibility it asks to open the settings; with a chat
 * on screen it reads it and offers a reply, which goes to the messaging command (only recorded
 * here; the messaging flow confirms before sending anything).
 */
@RunWith(RobolectricTestRunner.class)
public class ChatReadConversationTest {
    private Application app;
    private FakeConversation c;
    private final ChatReadFeature feature = new ChatReadFeature();
    private final List<String> ran = new ArrayList<>();

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ChatReadFeature.setCommandRunner(cmd -> ran.add(cmd));
    }

    @After
    public void tearDown() {
        ChatReadFeature.setCommandRunner(null);
    }

    private static ChatScreen ravisChat() {
        return ChatParser.parse(Arrays.asList("Ravi Kumar", "online", "Reached?", "9:02 am", "Call me when free", "9:05 am", "Message"));
    }

    @Test
    public void withoutAccessibilityNoJustSaysOkay() {
        assertTrue(feature.matches("read this chat"));
        feature.handle(c, "read this chat");
        assertTrue(c.last(), c.last().contains("Accessibility access"));
        assertTrue(c.user("no"));
        assertEquals("Okay.", c.last());
        assertNull(shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void withoutAccessibilityYesOpensTheSettings() {
        feature.handle(c, "read my whatsapp chat with ravi");
        assertTrue(c.user("yes"));
        Intent opened = shadowOf(app).getNextStartedActivity();
        assertEquals(Settings.ACTION_ACCESSIBILITY_SETTINGS, opened.getAction());
    }

    @Test
    public void withoutAccessibilityUnrelatedReplyRunsAsANewCommand() {
        feature.handle(c, "read this chat");
        assertFalse(c.user("what's the time"));
        assertNull(shadowOf(app).getNextStartedActivity());
    }

    @Test
    public void readsTheChatAndHandsTheReplyToTheMessagingCommand() {
        ChatReplyFlow.present(c, ravisChat(), null, false, ChatScreen.App.WHATSAPP, ran::add);
        assertEquals("Your chat with Ravi Kumar, the last 2 messages: Reached? Call me when free. Shall I reply?", c.last());
        assertTrue(c.user("tell him i'm coming"));
        assertEquals(1, ran.size());
        assertTrue(ran.get(0), ran.get(0).startsWith("send a whatsapp message to Ravi Kumar"));
        assertTrue(ran.get(0), ran.get(0).endsWith("i'm coming"));
    }

    @Test
    public void noEndsAndSayThatAgainRepeats() {
        ChatReplyFlow.present(c, ravisChat(), null, false, ChatScreen.App.WHATSAPP, ran::add);
        String read = c.last();
        assertTrue(c.user("say that again"));
        assertEquals(read, c.last());
        assertTrue(c.user("no"));
        assertEquals("Okay.", c.last());
        assertTrue(ran.isEmpty());
    }

    @Test
    public void unrelatedReplyRunsAsANewCommand() {
        ChatReplyFlow.present(c, ravisChat(), null, false, ChatScreen.App.WHATSAPP, ran::add);
        assertFalse(c.user("send a message to priya saying hi"));
        assertTrue(ran.isEmpty());
    }

    @Test
    public void whenTheServiceIsGoneItSaysWhatToSay() {
        ChatReplyFlow.present(c, ravisChat(), null, false, ChatScreen.App.WHATSAPP, cmd -> false);
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Say: \"send a whatsapp message to Ravi Kumar"));
    }
}
