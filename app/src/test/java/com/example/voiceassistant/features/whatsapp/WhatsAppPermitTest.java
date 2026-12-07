package com.example.voiceassistant.features.whatsapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConversationState;
import com.example.voiceassistant.utils.ConversationState.Source;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * N4 (2026-12-02): the WhatsApp digest's reply send uses the spoken-yes permit ("whatsapp.reply"). Before, it sent on a plain
 * {@code isYes}, so a replayed, queued, unlock-resumed or expired "yes" would have sent too.
 */
public class WhatsAppPermitTest {
    private long now = 7_000_000L;
    private FakeConversation c;
    private final List<String> sent = new ArrayList<>();

    private final WhatsAppFlow.Phone phone = new WhatsAppFlow.Phone() {
        @Override
        public void suggest(String message, String sender, boolean tamil, Consumer<List<String>> ready) {
            ready.accept(List.of("Yes, I'll be there by 8.", "Sorry, I can't make it tonight."));
        }

        @Override
        public boolean send(Chat chat, String text) {
            sent.add(chat.name + ": " + text);
            return true;
        }

        @Override public void markRead(Chat chat) {}
        @Override public boolean open(Chat chat) { return true; }
        @Override public String polish(String text) { return text; }
    };

    @Before
    public void setUp() {
        ConversationState.get().resetForTests(() -> now);
        c = new FakeConversation(null);
    }

    @After
    public void tearDown() {
        ConversationState.get().resetForTests(null);
    }

    private static Digest digest() {
        List<Chat> chats = new ArrayList<>();
        for (Chat ch : ChatBuilder.build(Samples.evening(), WhatsAppCommand.Apps.ALL)) {
            chats.add(new Chat(ch.app, ch.name, ch.group, ch.lines, ch.unread, true, ch.handles.get(0), ch.handles));
        }
        return Digest.of(chats, false);
    }

    /** Up to "Your reply to Ravi: ... Shall I send it?". */
    private void toReadBack() {
        WhatsAppFlow.start(c, digest(), phone);
        assertTrue(c.user("yes"));
        assertTrue(c.user("two"));
        assertTrue(c.last(), c.last().endsWith("Shall I send it?"));
        assertTrue(sent.isEmpty());
    }

    @Test
    public void aLiveFreshYesSendsOnce() {
        for (String yes : new String[]{"yes", "சரி", "aama"}) {
            sent.clear();
            setUp();
            toReadBack();
            c.user(yes);
            assertEquals(yes + " " + c.said, List.of("Ravi: Sorry, I can't make it tonight."), sent);
        }
    }

    @Test
    public void aReplayedQueuedResumedDidYouMeanOrTaughtYesNeverSends() {
        for (Source src : new Source[]{Source.REPLAYED, Source.QUEUED, Source.UNLOCK_RESUMED, Source.DID_YOU_MEAN, Source.TAUGHT}) {
            sent.clear();
            setUp();
            toReadBack();
            ConversationState.get().withSource(src, () -> c.user("yes"));
            assertTrue(src + ": " + sent, sent.isEmpty());
            assertTrue(c.last(), c.last().contains("needs a fresh yes"));
        }
    }

    @Test
    public void aYesAfterTheQuestionExpiredNeverSends() {
        toReadBack();
        now += ConversationState.YES_NO_MS + 1_000;
        c.user("yes");
        assertTrue(sent.toString(), sent.isEmpty());
    }

    @Test
    public void theReadBackIsAConfirmClaimOfItsOwnOwner() {
        toReadBack();
        // Only the WhatsApp reply's own yes permits; another owner's effect gets nothing from it.
        assertNull(ConversationState.get().permit("message"));
        ConversationState.get().withSource(Source.LIVE, () -> c.user("yes"));
        assertEquals(1, sent.size());
    }
}
