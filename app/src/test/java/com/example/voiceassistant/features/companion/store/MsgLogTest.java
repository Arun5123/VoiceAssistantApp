package com.example.voiceassistant.features.companion.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class MsgLogTest {
    private static final long DAY = 24 * 3_600_000L;
    private static int n;

    static MsgRecord rec(Source s, String sender, String text, long t) {
        return new MsgRecord("id" + (n++), s, "", sender, sender, text, t, "key", 0);
    }

    @Test
    public void whatsAppRepostOfTheWholeConversationIsNotSavedTwice() {
        MsgLog log = new MsgLog();
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "Where are you?", 100), true));
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "Call me", 200), true));
        // the next notification repeats both and adds one
        assertNull(log.add(rec(Source.WHATSAPP, "Ravi", "Where are you?", 100), true));
        assertNull(log.add(rec(Source.WHATSAPP, "Ravi", "Call me", 200), true));
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "Hurry", 300), true));
        assertEquals(3, log.size());
    }

    @Test
    public void theSameWordsSentAgainLaterAreKept() {
        MsgLog log = new MsgLog();
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "ok", 100_000), true));
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "ok", 160_000), true));
        assertEquals(2, log.size());
    }

    @Test
    public void mailWithoutMessageTimesIsDedupedWithinTenMinutes() {
        MsgLog log = new MsgLog();
        assertNotNull(log.add(rec(Source.GMAIL, "HR", "Offer letter", 1_000_000), false));
        assertNull(log.add(rec(Source.GMAIL, "HR", "Offer letter", 1_000_000 + 5 * 60_000), false));
        assertNotNull(log.add(rec(Source.GMAIL, "HR", "Offer letter", 1_000_000 + 30 * 60_000), false));
    }

    @Test
    public void smsFromTheReceiverAndTheNotificationAreOneMessage() {
        MsgLog log = new MsgLog();
        assertNotNull(log.add(rec(Source.SMS, "VM-HDFCBK", "Rs 500 debited", 5000), false));
        assertNull(log.add(rec(Source.SMS, "HDFC Bank", "Rs 500 debited", 7000), false));
        assertEquals(1, log.size());
    }

    @Test
    public void sameTextFromDifferentChatsOrSourcesIsKept() {
        MsgLog log = new MsgLog();
        assertNotNull(log.add(rec(Source.WHATSAPP, "Ravi", "ok", 100), true));
        assertNotNull(log.add(rec(Source.WHATSAPP, "Amma", "ok", 100), true));
        assertNotNull(log.add(rec(Source.SMS, "Ravi", "ok", 100), true));
        assertEquals(3, log.size());
    }

    @Test
    public void blankTextIsNotSaved() {
        assertNull(new MsgLog().add(rec(Source.SMS, "x", "   ", 1), false));
    }

    @Test
    public void keepsThirtyDaysByDefault() { // D4 / R9
        MsgLog log = new MsgLog();
        long now = 100 * DAY;
        log.add(rec(Source.SMS, "A", "old", now - 31 * DAY), false);
        log.add(rec(Source.SMS, "B", "edge", now - 29 * DAY), false);
        log.add(rec(Source.SMS, "C", "new", now - DAY), false);
        assertEquals(1, log.prune(now, MsgLog.KEEP_DAYS));
        assertEquals(2, log.size());
        assertEquals(30, MsgLog.KEEP_DAYS);
    }

    @Test
    public void anOwnerChosenNumberOfDaysDecides() {
        MsgLog log = new MsgLog();
        long now = 100 * DAY;
        log.add(rec(Source.SMS, "A", "old", now - 10 * DAY), false);
        log.add(rec(Source.SMS, "B", "new", now - DAY), false);
        assertEquals(1, log.prune(now, 7));
        assertEquals(1, log.size());
        assertEquals(DAY, MsgLog.daysMs(0));
    }

    @Test
    public void forgetBeforeDropsOnlyTheOldOnes() { // E7: "delete everything older than a week"
        MsgLog log = new MsgLog();
        long now = 100 * DAY;
        log.add(rec(Source.SMS, "A", "old", now - 10 * DAY), false);
        log.add(rec(Source.WHATSAPP, "B", "old too", now - 8 * DAY), true);
        log.add(rec(Source.SMS, "C", "new", now - 2 * DAY), false);
        assertEquals(2, log.forgetBefore(now - MsgLog.daysMs(7)));
        assertEquals(1, log.size());
        assertEquals("new", log.all().get(0).text);
    }

    @Test
    public void keepsAtMostFiveThousandNewest() {
        MsgLog log = new MsgLog();
        long now = 100 * DAY;
        java.util.List<MsgRecord> bulk = new java.util.ArrayList<>();
        for (int i = 0; i < 5100; i++) bulk.add(new MsgRecord("b" + i, Source.SMS, "", "S" + i, "S" + i, "m" + i, now - DAY + i, "k", 0));
        MsgLog big = new MsgLog(bulk);
        assertEquals(100, big.prune(now, MsgLog.KEEP_DAYS));
        assertEquals(5000, big.size());
        assertNull(big.find("b0"));
        assertNotNull(big.find("b5099"));
        assertEquals(0, log.size());
    }

    @Test
    public void recentBySourceAndDeletedAreHidden() {
        MsgLog log = new MsgLog();
        MsgRecord a = log.add(rec(Source.SMS, "A", "one", 100), false);
        log.add(rec(Source.GMAIL, "B", "two", 200), false);
        log.add(rec(Source.SMS, "C", "three", 300), false);
        assertEquals(2, log.recent(150).size());
        assertEquals(2, log.bySource(Source.SMS, 0).size());
        assertTrue(log.label(a.id, MsgRecord.DELETED, true));
        assertEquals(1, log.bySource(Source.SMS, 0).size());
        assertEquals(3, log.size());
        assertFalse(log.label("nope", MsgRecord.READ, true));
        assertEquals(1, log.labelMatching(r -> r.sender.equals("B"), MsgRecord.PROMO, true));
        assertTrue(log.find(log.recent(0).get(1).id).has(MsgRecord.PROMO) || log.recent(0).get(0).has(MsgRecord.PROMO));
    }

    @Test
    public void deletedMessageStaysKnownSoARepostDoesNotComeBack() {
        MsgLog log = new MsgLog();
        MsgRecord a = log.add(rec(Source.WHATSAPP, "Zomato", "Free delivery", 100), true);
        log.label(a.id, MsgRecord.DELETED, true);
        assertNull(log.add(rec(Source.WHATSAPP, "Zomato", "Free delivery", 100), true));
        assertTrue(log.recent(0).isEmpty());
    }

    @Test
    public void forget() {
        MsgLog log = new MsgLog();
        MsgRecord a = log.add(rec(Source.SMS, "A", "one", 1), false);
        log.add(rec(Source.SMS, "B", "two", 2), false);
        assertTrue(log.forget(a.id));
        assertFalse(log.forget(a.id));
        assertEquals(1, log.size());
        log.forgetAll();
        assertEquals(0, log.size());
        List<MsgRecord> none = log.recent(0);
        assertTrue(none.isEmpty());
    }

    @Test
    public void codecRoundTripKeepsAwkwardText() {
        MsgRecord r = new MsgRecord("a1", Source.GMAIL, "me@x.com", "Ravi\tK", "Sub\\ject", "line1\nline2\r\ttab \\ back", 123456789L, "0|com.x|1|null|2", 13);
        MsgRecord b = Codec.decode(Codec.encode(r));
        assertEquals(r.text, b.text);
        assertEquals(r.sender, b.sender);
        assertEquals(r.thread, b.thread);
        assertEquals(r.notifKey, b.notifKey);
        assertEquals(Source.GMAIL, b.source);
        assertEquals(13, b.labels);
        assertEquals(123456789L, b.timeMillis);
        assertNull(Codec.decode("garbage"));
        assertNull(Codec.decode("1\ta\tSMS\tx\ty\tz\tw\tNOTANUMBER\tk\t0"));
        assertEquals(1, Codec.decodeAll(Codec.encode(r) + "\nbroken\n").size());
    }
}
