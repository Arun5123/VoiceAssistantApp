package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class FollowUpTextTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);

    static Promise ravi(Kind kind, String what, String thing, LocalDateTime due, boolean timed) {
        Promise p = new Promise();
        p.id = "r";
        p.who = "Ravi Kumar";
        p.kind = kind;
        p.what = what;
        p.thing = thing;
        p.madeAt = NOW;
        p.dueAt = due;
        p.timed = timed;
        return p;
    }

    @Test
    public void dueWordsFollowHowItWasSaid() {
        assertEquals("today", FollowUpText.due(ravi(Kind.SEND, "send it", "", NOW.withHour(19), false), false));
        assertEquals("by 5 PM", FollowUpText.due(ravi(Kind.SEND, "send it", "", NOW.withHour(17), true), false));
        assertEquals("by tomorrow", FollowUpText.due(ravi(Kind.SEND, "send it", "", NOW.plusDays(1).withHour(19), false), false));
        assertEquals("by Friday", FollowUpText.due(ravi(Kind.SEND, "send it", "", LocalDateTime.of(2026, 11, 13, 19, 0), false), false));
        assertEquals("by the 5th", FollowUpText.due(ravi(Kind.PAY, "pay you", "", LocalDateTime.of(2026, 12, 5, 19, 0), false), false));
        assertEquals("வெள்ளிக்குள்", FollowUpText.due(ravi(Kind.SEND, "send it", "", LocalDateTime.of(2026, 11, 13, 19, 0), false), true));
        Promise vague = ravi(Kind.CALL, "call you", "", NOW.plusHours(3), true);
        vague.vague = true;
        assertEquals("soon", FollowUpText.due(vague, false));
    }

    @Test
    public void theAlertTheUserAskedFor() {
        Promise p = ravi(Kind.SEND, "send the document", "the document", LocalDateTime.of(2026, 11, 13, 19, 0), false);
        assertEquals("Ravi promised to send the document by Friday, and nothing's come yet. Shall I send Ravi a polite reminder?",
                FollowUpText.alert(p, false));
        p.heardAt = NOW.plusHours(2);
        assertTrue(FollowUpText.alert(p, false).contains("Ravi has messaged since, but not about this."));
        Promise call = ravi(Kind.CALL, "call you", "", NOW.withHour(17), true);
        assertTrue(FollowUpText.alert(call, false).contains("I haven't seen a call from Ravi yet"));
        assertTrue(FollowUpText.alert(p, true).contains("அனுப்புவதாகச் சொன்னார்"));
    }

    @Test
    public void myOwnPromiseAsksIfDone() {
        Promise p = ravi(Kind.SEND, "send the report", "the report", LocalDateTime.of(2026, 11, 16, 19, 0), false);
        p.side = Side.MINE;
        assertEquals("You told Ravi you'd send the report by Monday. Is it done?", FollowUpText.alert(p, false));
    }

    @Test
    public void draftsArePoliteAndInTheirLanguage() {
        Promise p = ravi(Kind.SEND, "send the document", "the document", NOW.plusDays(2), false);
        assertEquals("Hi Ravi, just a gentle reminder about the document you mentioned. Could you send it when you get a chance? Thanks!",
                FollowUpText.draft(p));
        p.tanglish = true;
        assertTrue(FollowUpText.draft(p).contains("document pathi oru chinna reminder"));
        p.tanglish = false;
        p.tamilScript = true;
        assertTrue(FollowUpText.draft(p).startsWith("வணக்கம் Ravi"));
        Promise pay = ravi(Kind.PAY, "pay Rs 5,000", "Rs 5,000", NOW.plusDays(2), false);
        assertTrue(FollowUpText.draft(pay).contains("the Rs 5,000 you mentioned"));
        Promise reply = ravi(Kind.REPLY, "get back to you", "", NOW.plusDays(2), false);
        assertFalse(FollowUpText.draft(reply).contains("sir"));
        assertTrue(FollowUpText.draft(reply).startsWith("Hi Ravi,"));
    }

    @Test
    public void lists() {
        assertEquals("You're not waiting on anyone right now.", FollowUpText.list(new ArrayList<>(), Side.THEIRS, false));
        List<Promise> two = Arrays.asList(
                ravi(Kind.SEND, "send the document", "the document", LocalDateTime.of(2026, 11, 13, 19, 0), false),
                ravi(Kind.CALL, "call you", "", NOW.plusDays(1).withHour(19), false));
        String s = FollowUpText.list(two, Side.THEIRS, false);
        assertTrue(s, s.startsWith("You're waiting on 2 things. Ravi promised to send the document by Friday."));
        assertTrue(s, s.contains("Ravi promised to call you by tomorrow."));
    }

    @Test
    public void clockAndOrdinals() {
        assertEquals("6:30 PM", FollowUpText.clock(NOW.withHour(18).withMinute(30), false));
        assertEquals("12 PM", FollowUpText.clock(NOW.withHour(12), false));
        assertEquals("1st", FollowUpText.ordinal(1));
        assertEquals("12th", FollowUpText.ordinal(12));
        assertEquals("23rd", FollowUpText.ordinal(23));
    }
}
