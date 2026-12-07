package com.example.voiceassistant.features.autoreply;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Calendar;
import java.util.TimeZone;

import org.junit.Test;

public class AutoReplySessionTest {
    private static final String WA = "com.whatsapp";
    private static final long NOW = 1_800_000_000_000L;

    private static AutoReplySession session() {
        AutoReplySession s = new AutoReplySession();
        s.start("driving", Arrays.asList(
                new AutoReplySession.Person("amma", "Amma", "+91 98765 43210"),
                new AutoReplySession.Person("ravi", "", ""),
                new AutoReplySession.Person("priya", "Priya Sharma", "")), NOW, NOW + 3_600_000L, false);
        return s;
    }

    @Test
    public void repliesOnlyToAllowListedPeopleOnce() {
        AutoReplySession s = session();
        AutoReplySession.Person amma = s.shouldReply(WA, "Amma", "Where are you?", false, NOW + 1000);
        assertNotNull(amma);
        assertNull(s.shouldReply(WA, "Kumar", "Hi", false, NOW + 1000));
        s.begin(amma, "WhatsApp", NOW + 1000);
        // While sending, a second message must not start another send... once sent, never again.
        s.finished(amma, true, "I'm driving, will call you back.");
        assertNull(s.shouldReply(WA, "Amma", "Hello??", false, NOW + 2000));
        assertNull(s.shouldReply("com.google.android.apps.messaging", "Amma", "Call me", false, NOW + 2000));
    }

    @Test
    public void failedSendIsRetriedOnceMore() {
        AutoReplySession s = session();
        AutoReplySession.Person amma = s.shouldReply(WA, "Amma", "Hi", false, NOW);
        s.begin(amma, "WhatsApp", NOW);
        s.finished(amma, false, null);
        assertNotNull(s.shouldReply(WA, "Amma", "Hi again", false, NOW + 10));
        s.begin(amma, "WhatsApp", NOW + 10);
        s.finished(amma, false, null);
        assertNull(s.shouldReply(WA, "Amma", "Third", false, NOW + 20));
    }

    @Test
    public void neverGroupsEmailBusinessesOrPromotions() {
        AutoReplySession s = session();
        assertNull(s.shouldReply(WA, "Amma", "Hi", true, NOW));
        assertNull(s.shouldReply(WA, "Family: Amma", "Hi", false, NOW));
        assertNull(s.shouldReply("com.google.android.gm", "Amma", "Hi", false, NOW));
        assertNull(s.shouldReply("com.google.android.apps.messaging", "VM-HDFCBK", "Your OTP is 1234", false, NOW));
        assertNull(s.shouldReply(WA, "Amma", "Get 50% off today, click here", false, NOW));
        assertNull(s.shouldReply("com.spotify.music", "Amma", "Hi", false, NOW));
    }

    @Test
    public void matchesNamesNumbersAndEmoji() {
        AutoReplySession s = session();
        assertNotNull(s.shouldReply(WA, "Amma ❤️", "Hi", false, NOW));
        assertEquals("ravi", s.match("Ravi Kumar").spoken);
        assertEquals("priya", s.match("Priya Sharma").spoken);
        assertNull(s.match("Priya Kumar"));
        assertEquals("amma", s.match("+919876543210").spoken);
        assertNull(s.match("+919000000000"));
    }

    @Test
    public void ignoresOwnEchoAndExpiry() {
        AutoReplySession s = session();
        AutoReplySession.Person amma = s.match("Amma");
        s.begin(amma, "WhatsApp", NOW);
        s.finished(amma, true, "I'm driving, will call you back.");
        assertNull(s.shouldReply(WA, "Ravi", "I'm driving, will call you back.", false, NOW));
        assertNull(s.shouldReply(WA, "Ravi", "Hi", false, NOW + 3_600_000L));
        assertTrue(s.isExpired(NOW + 3_600_000L));
    }

    @Test
    public void encodeRoundTrip() {
        AutoReplySession s = session();
        AutoReplySession.Person amma = s.match("Amma");
        s.begin(amma, "WhatsApp", NOW);
        s.finished(amma, true, "I'm driving, will call you back.");
        AutoReplySession d = AutoReplySession.decode(s.encode());
        assertEquals("driving", d.state);
        assertEquals(NOW + 3_600_000L, d.until);
        assertEquals(3, d.people.size());
        assertEquals("Priya Sharma", d.people.get(2).contact);
        assertTrue(d.replies.get("amma").sent);
        assertNull(d.shouldReply(WA, "Amma", "Hi", false, NOW + 5));
        assertEquals(3, AutoReplySession.decodePeople(AutoReplySession.encodePeople(d.people)).size());
    }

    @Test
    public void summaries() {
        AutoReplySession s = session();
        assertTrue(s.summary(false).startsWith("Nobody on your list"));
        AutoReplySession.Person amma = s.match("Amma");
        s.begin(amma, "WhatsApp", NOW);
        s.finished(amma, true, "x");
        AutoReplySession.Person ravi = s.match("Ravi");
        s.begin(ravi, "SMS", NOW);
        s.finished(ravi, false, null);
        String en = s.summary(false);
        assertTrue(en, en.contains("I replied to Amma on WhatsApp."));
        assertTrue(en, en.contains("Ravi messaged too"));
        assertFalse(s.summary(true).isEmpty());
        assertEquals("Amma, Ravi and Priya Sharma", s.peopleWords(false));
    }

    @Test
    public void endTimes() {
        TimeZone tz = TimeZone.getDefault();
        assertEquals(NOW + 2 * 3_600_000L, AutoReplySession.resolveEnd("2 hours", NOW, tz));
        assertEquals(NOW + 3_600_000L, AutoReplySession.resolveEnd("hour", NOW, tz));
        assertEquals(NOW + 3_600_000L, AutoReplySession.resolveEnd("an hour", NOW, tz));
        assertEquals(NOW + 30 * 60_000L, AutoReplySession.resolveEnd("30 minutes", NOW, tz));
        long six = AutoReplySession.resolveEnd("6 pm", NOW, tz);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(six);
        assertEquals(18, c.get(Calendar.HOUR_OF_DAY));
        assertTrue(six > NOW && six - NOW <= 86_400_000L);
        assertEquals(-1, AutoReplySession.resolveEnd("banana", NOW, tz));
    }

    @Test
    public void commsPeek() {
        assertTrue(AutoReplySession.commsModeActive("mode\tdriving\nreason\tdriving\nuntil\t" + (NOW + 10) + "\n", NOW));
        assertFalse(AutoReplySession.commsModeActive("mode\t\nuntil\t0\n", NOW));
        assertFalse(AutoReplySession.commsModeActive("mode\tbusy\nuntil\t" + (NOW - 10) + "\n", NOW));
        assertFalse(AutoReplySession.commsModeActive("", NOW));
    }

    @Test
    public void texts() {
        assertEquals("I'm driving, will call you back.", AutoReplyText.text("", "driving", false, ""));
        assertEquals("I'm in a meeting until 4 PM, will call you back.", AutoReplyText.text(null, "meeting", false, "4 PM"));
        assertEquals("I'm busy right now, will call you back.", AutoReplyText.text("", "busy", false, ""));
        assertEquals("On the road!", AutoReplyText.text(" On the road! ", "driving", false, ""));
        assertEquals("நான் வண்டி ஓட்டிக்கொண்டிருக்கிறேன், பிறகு அழைக்கிறேன்.", AutoReplyText.text("", "driving", true, ""));
        assertTrue(AutoReplyText.text("", "busy", true, "மாலை 4 மணி").startsWith("நான் மாலை 4 மணி வரை"));
    }

    @Test
    public void spokenTimes() {
        TimeZone tz = TimeZone.getDefault();
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(NOW);
        c.set(Calendar.HOUR_OF_DAY, 8);
        c.set(Calendar.MINUTE, 0);
        long morning = c.getTimeInMillis();
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 9);
        assertEquals("tomorrow at 9 AM", SpokenTime.when(c.getTimeInMillis(), morning, tz, false));
        c.setTimeInMillis(morning);
        c.set(Calendar.HOUR_OF_DAY, 18);
        c.set(Calendar.MINUTE, 30);
        assertEquals("today at 6:30 PM", SpokenTime.when(c.getTimeInMillis(), morning, tz, false));
        assertSame(String.class, SpokenTime.clock(9, 0, true).getClass());
    }
}
