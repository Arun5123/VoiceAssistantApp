package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.features.followups.Promise.Status;

import org.junit.Before;
import org.junit.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The follow-up conversations with a scripted user. */
public class FollowUpFlowTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);
    static final LocalDateTime FRIDAY = LocalDateTime.of(2026, 11, 13, 19, 0);

    private FakeConversation c;
    private FollowUpBook book;
    private final List<String> sent = new ArrayList<>();
    private int saves;
    private boolean sendWorks = true;

    private final FollowUpFlow.Actions actions = new FollowUpFlow.Actions() {
        @Override
        public void save() {
            saves++;
        }

        @Override
        public void send(Promise p, String text, FollowUpFlow.Sent done) {
            sent.add(p.who + ": " + text);
            done.result(sendWorks, "");
        }
    };

    @Before
    public void setUp() {
        c = new FakeConversation(null);
        book = new FollowUpBook(null);
        book.onMessage("com.whatsapp", "Ravi", "I'll send the document by Friday", false, NOW, "Arun");
    }

    private Promise ravi() {
        return book.items.get(0);
    }

    private void alertAtFriday() {
        FollowUpFlow.alert(c, book, book.due(FRIDAY), FRIDAY, actions);
    }

    @Test
    public void yesDraftsThenSendsAfterASecondYes() {
        alertAtFriday();
        assertEquals("Ravi promised to send the document by Friday, and nothing's come yet. Shall I send Ravi a polite reminder?", c.last());
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().startsWith("Here's what I'll send Ravi: \"Hi Ravi, just a gentle reminder about the document"));
        assertTrue("nothing sent before the second yes", sent.isEmpty());
        assertTrue(c.user("yes send it"));
        assertEquals(1, sent.size());
        assertTrue(sent.get(0).startsWith("Ravi: Hi Ravi"));
        assertEquals("Sent. I'll keep an eye out and check again tomorrow.", c.last());
        assertFalse(c.waiting());
        assertTrue(ravi().open());
        assertEquals(FRIDAY.plusDays(1), ravi().checkAt());
        assertEquals("the deadline as said stays", FRIDAY, ravi().dueAt);
        assertTrue(saves > 0);
    }

    @Test
    public void heAlreadySentIt() {
        alertAtFriday();
        assertTrue(c.user("he already sent it"));
        assertEquals(Status.DONE, ravi().status);
        assertEquals("Great, I'll cross that off.", c.last());
        assertTrue(sent.isEmpty());
    }

    @Test
    public void noMeansCheckOnceMoreThenLetGo() {
        alertAtFriday();
        assertTrue(c.user("no"));
        assertTrue(ravi().open());
        assertEquals("Okay, no message. I'll check once more tomorrow evening.", c.last());
        LocalDateTime sat = LocalDateTime.of(2026, 11, 14, 18, 0);
        assertEquals(sat, ravi().checkAt());
        FollowUpFlow.alert(c, book, book.due(sat), sat, actions);
        assertTrue(c.user("no"));
        assertEquals(Status.DROPPED, ravi().status);
    }

    @Test
    public void snoozeToAnotherDay() {
        alertAtFriday();
        assertTrue(c.user("give him till monday"));
        assertEquals(LocalDateTime.of(2026, 11, 16, 19, 0), ravi().checkAt());
        assertNull(ravi().alertedAt);
        assertTrue(c.last(), c.last().startsWith("Okay, I'll check again on Monday"));
    }

    @Test
    public void forgetIt() {
        alertAtFriday();
        assertTrue(c.user("forget it"));
        assertEquals(Status.DROPPED, ravi().status);
    }

    @Test
    public void changeTheText() {
        alertAtFriday();
        c.user("yes");
        assertTrue(c.user("change it"));
        assertEquals("What should it say?", c.last());
        assertTrue(c.user("need the document today please"));
        assertTrue(c.last(), c.last().contains("\"Need the document today please.\""));
        c.user("yes");
        assertEquals("Ravi: Need the document today please.", sent.get(0));
    }

    @Test
    public void saySomethingElseDirectly() {
        alertAtFriday();
        c.user("yes");
        assertTrue(c.user("say can you send it by tonight"));
        assertTrue(c.last(), c.last().contains("\"Can you send it by tonight?\""));
    }

    @Test
    public void sendFailureKeepsItOpen() {
        sendWorks = false;
        alertAtFriday();
        c.user("yes");
        c.user("yes");
        assertEquals("Sorry, I couldn't send it.", c.last());
        assertTrue(ravi().open());
        assertNull(ravi().nudgedAt);
    }

    @Test
    public void unrelatedRepliesPassThrough() {
        alertAtFriday();
        assertFalse(c.user("what's the weather like"));
    }

    @Test
    public void severalDueAreAskedInTurn() {
        book.onMessage("com.whatsapp", "Kumar", "Will call you tomorrow", false, NOW, "Arun");
        FollowUpFlow.alert(c, book, book.due(FRIDAY), FRIDAY, actions);
        assertTrue(c.last().startsWith("Kumar promised to call you by tomorrow"));
        c.user("he called");
        assertTrue(c.last(), c.last().startsWith("Great, I'll cross that off. Also: Ravi promised"));
        c.user("forget it");
        assertFalse(c.waiting());
    }

    @Test
    public void myPromise() {
        VoiceCommand.Parsed v = VoiceCommand.parse("i told ravi i'll send the report by monday", NOW);
        FollowUpFlow.watch(c, book, v, NOW, actions);
        assertEquals("Got it. I'll check with you on Monday whether you've sent the report.", c.last());
        Promise mine = book.open(Promise.Side.MINE).get(0);
        LocalDateTime monday = mine.checkAt();
        FollowUpFlow.alert(c, book, Collections.singletonList(mine), monday, actions);
        assertEquals("You told Ravi you'd send the report by Monday. Is it done?", c.last());
        c.user("not yet");
        assertEquals(monday.plusHours(2), mine.checkAt());
        FollowUpFlow.alert(c, book, Collections.singletonList(mine), monday.plusHours(2), actions);
        c.user("yes");
        assertEquals(Status.DONE, mine.status);
    }

    @Test
    public void watchListDoneForget() {
        FollowUpFlow.watch(c, book, VoiceCommand.parse("remind me if priya doesn't reply by 5 pm", NOW), NOW, actions);
        assertEquals("Okay, I'll keep an eye out. If Priya hasn't replied to you by 5 PM, I'll let you know.", c.last());

        FollowUpFlow.list(c, book, VoiceCommand.parse("what am i waiting for", NOW));
        assertTrue(c.last(), c.last().startsWith("You're waiting on 2 things. Priya promised to reply to you by 5 PM."));

        FollowUpFlow.done(c, book, VoiceCommand.parse("ravi sent it", NOW), NOW, actions);
        assertEquals("Good, I've crossed off Ravi's document.", c.last());
        assertEquals(Status.DONE, ravi().status);

        FollowUpFlow.list(c, book, VoiceCommand.parse("what am i waiting for", NOW));
        Recent.mentioned(book.open(null).get(0), System.currentTimeMillis());
        FollowUpFlow.forget(c, book, VoiceCommand.parse("forget that", NOW), NOW, actions);
        assertEquals("Okay, I've forgotten about Priya's reply.", c.last());
        assertTrue(book.open(null).isEmpty());
    }

    @Test
    public void doneForSomeoneUnknown() {
        FollowUpFlow.done(c, book, VoiceCommand.parse("priya sent it", NOW), NOW, actions);
        assertEquals("I wasn't tracking anything with Priya.", c.last());
    }
}
