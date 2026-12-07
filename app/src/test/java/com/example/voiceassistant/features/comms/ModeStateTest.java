package com.example.voiceassistant.features.comms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public class ModeStateTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int h, int m) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(2026, Calendar.OCTOBER, 31, h, m, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void resolveEnd() {
        long now = at(14, 10);
        assertEquals(at(16, 0), ModeState.resolveEnd("4 pm", now, IST));
        assertEquals(at(16, 0), ModeState.resolveEnd("4", now, IST));
        assertEquals(now + 2 * 3_600_000L, ModeState.resolveEnd("2 hours", now, IST));
        assertEquals(now + 3_600_000L, ModeState.resolveEnd("an hour", now, IST));
        assertEquals(now + 30 * 60_000L, ModeState.resolveEnd("half an hour", now, IST));
        assertEquals(now + 45 * 60_000L, ModeState.resolveEnd("45 minutes", now, IST));
        assertEquals(at(18, 0), ModeState.resolveEnd("evening", now, IST));
        assertEquals(-1, ModeState.resolveEnd("", now, IST));
        assertEquals(-1, ModeState.resolveEnd("whenever", now, IST));
        // 9 am already passed today: tomorrow at 9.
        assertEquals(at(9, 0) + 86_400_000L, ModeState.resolveEnd("9 am", now, IST));
    }

    @Test
    public void autoReplyRules() {
        long now = at(10, 0);
        ModeState st = new ModeState();
        st.start(ModeState.DRIVING, "driving", now, now + ModeState.DRIVING_MAX_MS, false);
        assertTrue(st.shouldAutoReply("com.whatsapp", "Ravi", "WhatsApp", true, now));
        assertFalse(st.shouldAutoReply("com.whatsapp", "Family: Ravi", "WhatsApp", true, now));
        assertFalse(st.shouldAutoReply("com.whatsapp", "Ravi @ Office", "WhatsApp", true, now));
        assertFalse(st.shouldAutoReply("com.whatsapp", "WhatsApp", "WhatsApp", true, now));
        assertFalse(st.shouldAutoReply("com.whatsapp", "Ravi", "WhatsApp", false, now));
        assertFalse(st.shouldAutoReply("com.google.android.gm", "Ravi", "Gmail", true, now));
        st.recordMessage("com.whatsapp", "Ravi", "WhatsApp");
        st.recordReply("com.whatsapp", "Ravi", now);
        // Once per sender per hour, also when the title gains a message count.
        assertFalse(st.shouldAutoReply("com.whatsapp", "Ravi (2 messages)", "WhatsApp", true, now + 10 * 60_000L));
        assertTrue(st.shouldAutoReply("com.whatsapp", "Ravi", "WhatsApp", true, now + 61 * 60_000L));
        // Not after the mode ended.
        assertFalse(st.shouldAutoReply("com.whatsapp", "Amma", "WhatsApp", true, now + ModeState.DRIVING_MAX_MS));
    }

    @Test
    public void replyTextAndSummary() {
        long now = at(14, 0);
        ModeState st = new ModeState();
        st.start(ModeState.BUSY, "meeting", now, at(16, 0), true);
        assertEquals("Sorry, I'm in a meeting until 4 PM. I'll reply soon. - Jarvis", st.autoReplyText(IST));
        st.start(ModeState.DRIVING, "driving", now, now + 1000, false);
        assertEquals("Sorry, I'm driving right now. I'll reply soon. - Jarvis", st.autoReplyText(IST));
        assertEquals("Nobody messaged you while you were driving.", st.summary(false));
        st.recordMessage("com.whatsapp", "Ravi", "WhatsApp");
        st.recordMessage("com.whatsapp", "Ravi (2 messages)", "WhatsApp");
        st.recordReply("com.whatsapp", "Ravi", now);
        st.recordMessage("org.telegram.messenger", "Amma", "Telegram");
        assertEquals("While you were driving, Ravi (2 messages) on WhatsApp and Amma on Telegram messaged you."
                + " I sent an auto-reply to 1 person.", st.summary(false));
    }

    @Test
    public void encodeDecode() {
        ModeState st = new ModeState();
        st.start(ModeState.BUSY, "class", 100, 200, true);
        st.recordMessage("com.whatsapp", "Ravi", "WhatsApp");
        st.recordReply("com.whatsapp", "Ravi", 150);
        ModeState back = ModeState.decode(st.encode());
        assertEquals("busy", back.mode);
        assertEquals("class", back.reason);
        assertEquals(200, back.until);
        assertTrue(back.untilSpoken);
        assertEquals(Long.valueOf(150), back.repliedAt.get("com.whatsapp|ravi"));
        assertEquals(1, back.senders.get("com.whatsapp|ravi").count);
        assertTrue(back.senders.get("com.whatsapp|ravi").replied);
        assertFalse(ModeState.decode("").isOn());
    }

    @Test
    public void skipsGroupsServicesAndOwnEcho() {
        assertTrue(ModeState.looksLikeGroupText("Ravi: are you coming?"));
        assertFalse(ModeState.looksLikeGroupText("are you coming?"));
        assertFalse(ModeState.looksLikeGroupText("see https://example.com"));
        assertTrue(ModeState.isServiceSender("VM-HDFCBK-S"));
        assertTrue(ModeState.isServiceSender("AD-AMAZON"));
        assertTrue(ModeState.isServiceSender("56161"));
        assertFalse(ModeState.isServiceSender("+91 98765 43210"));
        assertFalse(ModeState.isServiceSender("Ravi"));
        assertTrue(ModeState.isOwnAutoReply("Sorry, I'm driving right now. I'll reply soon. - Jarvis"));
        assertFalse(ModeState.isOwnAutoReply("ok"));
    }
}
