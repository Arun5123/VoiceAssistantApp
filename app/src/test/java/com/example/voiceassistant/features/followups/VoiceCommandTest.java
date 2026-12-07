package com.example.voiceassistant.features.followups;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.followups.Promise.Kind;
import com.example.voiceassistant.features.followups.Promise.Side;
import com.example.voiceassistant.features.followups.VoiceCommand.Parsed;
import com.example.voiceassistant.features.followups.VoiceCommand.Type;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Collections;

public class VoiceCommandTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 11, 10, 0);

    private static Parsed p(String s) {
        return VoiceCommand.parse(s, NOW);
    }

    @Test
    public void remindIfTheyDont() {
        Parsed v = p("remind me if ravi doesn't send the document by friday");
        assertEquals(Type.WATCH, v.type);
        assertEquals("Ravi", v.who);
        assertEquals(Side.THEIRS, v.side);
        assertEquals(Kind.SEND, v.kind);
        assertEquals("send the document", v.what);
        assertEquals(LocalDateTime.of(2026, 11, 13, 19, 0), v.due.at);
    }

    @Test
    public void hearFrom() {
        Parsed v = p("remind me if i don't hear from ravi by tomorrow");
        assertEquals(Type.WATCH, v.type);
        assertEquals("Ravi", v.who);
        assertEquals(Kind.REPLY, v.kind);
        assertEquals(LocalDateTime.of(2026, 11, 12, 19, 0), v.due.at);
    }

    @Test
    public void saidAndPromised() {
        Parsed pay = p("ravi said he'll pay me by the 5th");
        assertEquals(Kind.PAY, pay.kind);
        assertEquals("pay you", pay.what);
        assertEquals(LocalDateTime.of(2026, 12, 5, 19, 0), pay.due.at);
        Parsed call = p("ravi promised to call me tomorrow");
        assertEquals(Kind.CALL, call.kind);
        assertEquals("call you", call.what);
        Parsed money = p("remind me if kumar doesn't pay me 5000 rupees by next week");
        assertEquals("pay Rs 5,000", money.what);
        assertEquals(LocalDateTime.of(2026, 11, 20, 19, 0), money.due.at);
        Parsed reply = p("tell me if priya doesn't reply by 5 pm");
        assertEquals(Kind.REPLY, reply.kind);
        assertEquals(LocalDateTime.of(2026, 11, 11, 17, 0), reply.due.at);
    }

    @Test
    public void myOwnPromises() {
        Parsed amma = p("i promised amma i'd call her tonight");
        assertEquals(Side.MINE, amma.side);
        assertEquals("Amma", amma.who);
        assertEquals("call her", amma.what);
        Parsed report = p("i told ravi i'll send the report by monday");
        assertEquals(Side.MINE, report.side);
        assertEquals("send the report", report.what);
        Parsed call = p("i promised to call ravi tomorrow");
        assertEquals(Side.MINE, call.side);
        assertEquals("Ravi", call.who);
        assertEquals("call them", call.what);
    }

    @Test
    public void lists() {
        for (String s : new String[]{"what am i waiting for", "any pending follow ups", "who owes me", "what are my follow ups",
                "do i have any pending follow ups"}) {
            Parsed v = p(s);
            assertEquals(s, Type.LIST, v.type);
            assertEquals(s, Side.THEIRS, v.side);
        }
        assertEquals(Side.MINE, p("what did i promise").side);
        Parsed who = p("what did ravi promise");
        assertEquals(Type.LIST, who.type);
        assertEquals("ravi", who.who);
    }

    @Test
    public void doneAndForget() {
        for (String s : new String[]{"ravi sent it", "ravi paid", "ravi sent the document", "i got the document from ravi",
                "ravi has already sent it", "mark the ravi one as done"}) {
            Parsed v = p(s);
            assertEquals(s, Type.DONE, v.type);
            assertEquals(s, "ravi", v.who);
        }
        assertEquals(Side.MINE, p("i called amma").side);
        assertEquals(Type.FORGET, p("forget that").type);
        assertEquals("", p("forget that").who);
        assertEquals("ravi", p("forget the ravi one").who);
        assertEquals("ravi", p("stop tracking ravi").who);
    }

    @Test
    public void switches() {
        assertEquals(Type.OFF, p("stop tracking promises in my messages").type);
        assertEquals(Type.ON, p("turn on follow up tracking").type);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        assertNull(p("remind me to call ravi tomorrow"));
        assertNull(p("what's the weather"));
        assertNull(p("ravi said hi"));
        assertNull(p("call ravi"));
        assertNull(p("send a message to ravi"));
        assertNull(p("what time is it"));
    }

    @Test
    public void personCommandsNeedAnOpenPromise() {
        Recent.names(Collections.emptyList());
        Recent.mentioned(null, 0);
        assertFalse(FollowUpFeature.accepts(p("ravi sent it"), System.currentTimeMillis()));
        assertFalse(FollowUpFeature.accepts(p("forget that"), System.currentTimeMillis()));
        assertFalse(FollowUpFeature.accepts(p("forget my password"), System.currentTimeMillis()));
        assertTrue(FollowUpFeature.accepts(p("what am i waiting for"), System.currentTimeMillis()));

        Promise ravi = new Promise();
        ravi.id = "r1";
        ravi.who = "Ravi Kumar";
        Recent.names(Collections.singletonList(ravi));
        Recent.mentioned(ravi, System.currentTimeMillis());
        assertTrue(FollowUpFeature.accepts(p("ravi sent it"), System.currentTimeMillis()));
        assertTrue(FollowUpFeature.accepts(p("forget that"), System.currentTimeMillis()));
        assertFalse(FollowUpFeature.accepts(p("forget that"), System.currentTimeMillis() + Recent.CONTEXT_MS + 1000));
        assertFalse(FollowUpFeature.accepts(p("priya sent it"), System.currentTimeMillis()));
        Recent.names(Collections.emptyList());
        Recent.mentioned(null, 0);
    }
}
