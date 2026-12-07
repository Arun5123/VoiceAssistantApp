package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.followups.FollowUpBook.Outcome;
import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;
import com.example.voiceassistant.features.followups.Promise.Status;

import org.junit.Test;

import java.time.LocalDateTime;

public class FollowUpBookTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);
    static final String WA = "com.whatsapp";

    private static FollowUpBook book() {
        return new FollowUpBook(null);
    }

    @Test
    public void storesAPromiseFromAPerson() {
        FollowUpBook b = book();
        assertEquals(Outcome.NEW_PROMISE, b.onMessage(WA, "Ravi Kumar", "I'll send the document by Friday", false, NOW, "Arun"));
        Promise p = b.items.get(0);
        assertEquals("Ravi Kumar", p.who);
        assertEquals(WA, p.app);
        assertEquals(Side.THEIRS, p.side);
        assertEquals(Kind.SEND, p.kind);
        assertEquals(LocalDateTime.of(2026, 11, 13, 19, 0), p.dueAt);
        assertEquals("I'll send the document by Friday", p.quote);
    }

    @Test
    public void ignoresBusinessesAndPlainChat() {
        FollowUpBook b = book();
        assertEquals(Outcome.IGNORED, b.onMessage("com.google.android.apps.messaging", "AX-HDFCBK", "We will credit the refund by 5th", false, NOW, "Arun"));
        assertEquals(Outcome.IGNORED, b.onMessage("com.google.android.gm", "Amazon Offers", "We'll ship your order tomorrow", false, NOW, "Arun"));
        assertEquals(Outcome.IGNORED, b.onMessage(WA, "Ravi", "how are you da", false, NOW, "Arun"));
        assertEquals(Outcome.IGNORED, b.onMessage("com.example.voiceassistant", "Ravi", "I'll send it tomorrow", false, NOW, "Arun"));
        assertTrue(b.items.isEmpty());
    }

    @Test
    public void phoneNumbersArePeople() {
        FollowUpBook b = book();
        assertEquals(Outcome.NEW_PROMISE, b.onMessage("com.google.android.apps.messaging", "+91 98765 43210",
                "Will transfer the money tomorrow", false, NOW, "Arun"));
        assertEquals(Outcome.IGNORED, b.onMessage("com.google.android.apps.messaging", "56767",
                "Will transfer the money tomorrow", false, NOW, "Arun"));
    }

    @Test
    public void groupMessagesOnlyWhenTheyNameTheOwner() {
        FollowUpBook b = book();
        assertEquals(Outcome.IGNORED, b.onMessage(WA, "Office: Ravi", "I'll send the deck by Friday", true, NOW, "Arun"));
        assertEquals(Outcome.NEW_PROMISE, b.onMessage(WA, "Office: Ravi", "Arun, I'll send the deck by Friday", true, NOW, "Arun"));
        assertEquals("Ravi", b.items.get(0).who);
        assertEquals("Office", b.items.get(0).group);
    }

    @Test
    public void aDeliveryKeepsThePromise() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send the document by Friday", false, NOW, "Arun");
        assertEquals(Outcome.KEPT, b.onMessage(WA, "Ravi", "📄 Document", false, NOW.plusDays(1), "Arun"));
        assertEquals(Status.DONE, b.items.get(0).status);
    }

    @Test
    public void otherChatIsOnlyHeard() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send the document by Friday", false, NOW, "Arun");
        assertEquals(Outcome.HEARD, b.onMessage(WA, "Ravi", "did you watch the match", false, NOW.plusHours(3), "Arun"));
        Promise p = b.items.get(0);
        assertTrue(p.open());
        assertEquals(NOW.plusHours(3), p.heardAt);
        assertEquals(Outcome.HEARD, b.onMessage(WA, "Ravi", "sorry, couldn't send it today", false, NOW.plusHours(4), "Arun"));
        assertTrue(p.open());
    }

    @Test
    public void aNewDeadlineMovesTheOldOne() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send the document by Friday", false, NOW, "Arun");
        assertEquals(Outcome.UPDATED_PROMISE, b.onMessage(WA, "Ravi", "Sorry da, will send it on Monday", false, NOW.plusDays(1), "Arun"));
        assertEquals(1, b.items.size());
        assertEquals(LocalDateTime.of(2026, 11, 16, 19, 0), b.items.get(0).dueAt);
        assertEquals("the document", b.items.get(0).thing);
    }

    @Test
    public void callsKeepCallPromises() {
        FollowUpBook b = book();
        b.onMessage(WA, "Amma", "Will call you tonight", false, NOW, "Arun");
        assertEquals(Outcome.HEARD, b.onMessage(WA, "Amma", "sent food photos", false, NOW.plusHours(1), "Arun"));
        assertTrue(b.items.get(0).open());
        assertFalse(b.onCall("Amma", 0, NOW.plusHours(2)));
        assertTrue(b.onCall("Amma", 120, NOW.plusHours(2)));
        assertEquals(Status.DONE, b.items.get(0).status);
    }

    @Test
    public void anyAnswerKeepsAReplyPromise() {
        FollowUpBook b = book();
        b.onMessage(WA, "Priya", "Let me check and get back to you by Monday", false, NOW, "Arun");
        assertEquals(Kind.REPLY, b.items.get(0).kind);
        assertEquals(Outcome.KEPT, b.onMessage(WA, "Priya", "Checked, the venue is free on the 20th", false, NOW.plusDays(1), "Arun"));
    }

    @Test
    public void dueAndNextCheck() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send it by 5 pm", false, NOW, "Arun");
        b.onMessage(WA, "Kumar", "Payment by 5th", false, NOW, "Arun");
        assertTrue(b.due(NOW).isEmpty());
        assertEquals(LocalDateTime.of(2026, 11, 11, 17, 30), b.nextCheck(NOW));
        assertEquals(1, b.due(LocalDateTime.of(2026, 11, 11, 17, 30)).size());
        Promise ravi = b.due(LocalDateTime.of(2026, 11, 11, 17, 30)).get(0);
        b.alerted(ravi, LocalDateTime.of(2026, 11, 11, 17, 30));
        assertTrue(b.due(LocalDateTime.of(2026, 11, 11, 18, 0)).isEmpty());
        assertEquals(LocalDateTime.of(2026, 12, 5, 19, 0), b.nextCheck(LocalDateTime.of(2026, 11, 11, 18, 0)));
    }

    @Test
    public void nightChecksWaitForTheMorning() {
        assertEquals(LocalDateTime.of(2026, 11, 12, 8, 30), FollowUpBook.awake(LocalDateTime.of(2026, 11, 11, 22, 15)));
        assertEquals(LocalDateTime.of(2026, 11, 12, 8, 30), FollowUpBook.awake(LocalDateTime.of(2026, 11, 12, 6, 0)));
        assertEquals(LocalDateTime.of(2026, 11, 12, 19, 0), FollowUpBook.awake(LocalDateTime.of(2026, 11, 12, 19, 0)));
    }

    @Test
    public void noTwiceThenLetGo() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send it today", false, NOW, "Arun");
        Promise p = b.items.get(0);
        b.alerted(p, NOW);
        assertTrue(b.later(p, NOW));
        assertNull(p.alertedAt);
        assertEquals(LocalDateTime.of(2026, 11, 12, 18, 0), p.checkAt());
        b.alerted(p, NOW.plusDays(1));
        assertFalse(b.later(p, NOW.plusDays(1)));
        assertEquals(Status.DROPPED, p.status);
    }

    @Test
    public void spokenPromisesAndTidy() {
        FollowUpBook b = book();
        VoiceCommand.Parsed v = VoiceCommand.parse("remind me if ravi doesn't send the document by friday", NOW);
        Promise p = b.addSpoken(v, NOW);
        assertEquals("", p.app);
        assertTrue(b.knows("ravi"));
        b.addSpoken(VoiceCommand.parse("remind me if ravi doesn't send the report by monday", NOW), NOW);
        assertEquals("one open SEND per person", 1, b.open(null).size());
        b.done(p, NOW);
        b.tidy(NOW.plusDays(FollowUpBook.KEEP_DAYS + 1));
        assertTrue(b.items.isEmpty());
    }

    @Test
    public void earlierMessagesDontCount() {
        FollowUpBook b = book();
        b.onMessage(WA, "Ravi", "I'll send the document by Friday", false, NOW, "Arun");
        b.heard("Ravi", WA, "sent", NOW.minusMinutes(5));
        assertTrue(b.items.get(0).open());
    }
}
