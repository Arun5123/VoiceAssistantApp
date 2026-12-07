package com.example.voiceassistant.features.mailsweep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgRecord;
import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Sealer;
import com.example.voiceassistant.features.companion.store.Source;

import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class MailCacheTest {
    private static final long DAY = 24L * 3_600_000L;
    private long now;
    private MsgStore store;
    private MailCache cache;
    private Calendar cal;

    @Before
    public void setUp() throws IOException {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.DECEMBER, 1, 15, 0, 0);
        cal = c;
        now = c.getTimeInMillis();
        File dir = Files.createTempDirectory("mailsweep").toFile();
        dir.deleteOnExit();
        Sealer plain = new Sealer() {
            @Override
            public byte[] seal(byte[] p) {
                return p;
            }

            @Override
            public byte[] open(byte[] s) {
                return s;
            }
        };
        store = new MsgStore(new File(dir, "m.bin"), plain, () -> now);
        cache = new MailCache(store, () -> now);
    }

    private MailRow row(String sender, String subject, String snippet, String date, Boolean unread) {
        return MailRow.of(sender, date, subject, snippet, unread, cal);
    }

    private List<MailRow> rows(MailRow... r) {
        List<MailRow> l = new ArrayList<>();
        for (MailRow x : r) l.add(x);
        return l;
    }

    private MsgRecord notification(String account, String sender, String subject, long when) {
        MsgRecord r = new MsgRecord("n" + when + subject.length(), Source.GMAIL, account, sender, subject, subject + "\nbody", when, "0|gm|1", 0);
        List<MsgRecord> l = new ArrayList<>();
        l.add(r);
        store.append(l, false);
        return r;
    }

    @Test
    public void memorisesNewMailAndTagsTheAccount() {
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi", "Lunch?", "tomorrow at 1", "10:45 am", null)), 25, false);
        assertEquals(1, a.added.size());
        List<MsgRecord> saved = store.recent(0);
        assertEquals(1, saved.size());
        assertEquals(Source.GMAIL, saved.get(0).source);
        assertEquals("a@gmail.com", saved.get(0).account);
        assertEquals("Ravi", saved.get(0).sender);
        assertEquals("Lunch?", saved.get(0).thread);
    }

    @Test
    public void outlookGoesToOtherMail() {
        cache.apply(MailApp.OUTLOOK, "me@work.com", rows(row("HR", "Policy", "read it", "9:00 am", null)), 25, false);
        assertEquals(Source.OTHER_MAIL, store.recent(0).get(0).source);
    }

    @Test
    public void secondSweepDoesNotDuplicate() {
        List<MailRow> r = rows(row("Ravi", "Lunch?", "tomorrow at 1", "10:45 am", null));
        cache.apply(MailApp.GMAIL, "a@gmail.com", r, 25, false);
        now += 600_000;
        MailCache.Applied again = cache.apply(MailApp.GMAIL, "a@gmail.com", r, 25, false);
        assertEquals(0, again.added.size());
        assertEquals(1, again.known);
        assertEquals(1, store.recent(0).size());
    }

    @Test
    public void dedupesAgainstTheNotificationCapture() {
        notification("a@gmail.com", "Ravi Kumar", "Lunch?", now - 10 * 60_000L);
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi Kumar", "Lunch?", "tomorrow", "2:50 pm", null)), 25, false);
        assertEquals(0, a.added.size());
        assertEquals(1, a.known);
        assertEquals(1, store.recent(0).size());
    }

    @Test
    public void dedupesWhenTheNotificationHadNoAccountName() {
        notification("", "Ravi Kumar", "Lunch?", now - 10 * 60_000L);
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi", "Lunch?", "x", "2:50 pm", null)), 25, false);
        assertEquals(1, a.known);
    }

    @Test
    public void sameMailInAnotherAccountIsNotADuplicate() {
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Bank", "Statement", "ready", "8:00 am", null)), 25, false);
        // (MsgLog's own copy filter ignores the account, so a copy at the very same moment would be dropped: see NEEDS-mailsweep.md item 4)
        MailCache.Applied b = cache.apply(MailApp.GMAIL, "b@gmail.com", rows(row("Bank", "Statement", "ready", "Yesterday", null)), 25, false);
        assertEquals(1, b.added.size());
        assertEquals(2, store.recent(0).size());
    }

    @Test
    public void mailGoneFromTheInboxIsDropped() {
        MailRow ravi = row("Ravi", "Lunch?", "tomorrow", "10:45 am", null);
        MailRow amazon = row("Amazon", "Your order", "shipped", "9:00 am", null);
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(ravi, amazon), 25, false);
        now += 3_600_000;
        // The owner archived Ravi's mail: the next list no longer has it (whole inbox read: 1 row < 25).
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(amazon), 25, false);
        assertEquals(1, a.removed);
        List<MsgRecord> left = store.recent(0);
        assertEquals(1, left.size());
        assertEquals("Amazon", left.get(0).sender);
    }

    @Test
    public void repliedMailIsDropped() {
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi", "Lunch?", "tomorrow", "10:45 am", null)), 25, false);
        now += 3_600_000;
        // Gmail now shows "Ravi, me 2": the owner wrote last.
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi, me 2", "Lunch?", "sure", "11:45 am", null)), 25, false);
        assertEquals(1, a.removed);
        assertEquals(0, store.recent(0).size());
        assertEquals(0, a.added.size());
    }

    @Test
    public void knownReadMailIsDropped() {
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi", "Lunch?", "tomorrow", "10:45 am", null)), 25, false);
        now += 3_600_000;
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Ravi", "Lunch?", "tomorrow", "10:45 am", Boolean.FALSE)), 25, false);
        assertEquals(1, a.removed);
        assertEquals(0, store.recent(0).size());
    }

    @Test
    public void readMailIsNotMemorisedInTheFirstPlace() {
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com",
                rows(row("Ravi", "Old", "x", "10:45 am", Boolean.FALSE), row("Sam, me", "Mine", "x", "9:00 am", null)), 25, false);
        assertEquals(0, a.added.size());
        assertEquals(0, store.recent(0).size());
    }

    @Test
    public void mailOlderThanTheWindowIsKeptWhenOnlyTheTopRowsWereRead() {
        // A mail from 10 days ago is below the 25 rows read (oldest row only 2 days old): it is further down, not gone.
        long old = now - 10 * DAY;
        notification("a@gmail.com", "Bank", "Statement", old);
        List<MailRow> r = new ArrayList<>();
        for (int i = 0; i < 25; i++) r.add(row("S" + i, "Subject number " + i, "x", i < 20 ? "10:00 am" : "Nov 29", null));
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", r, 25, false);
        assertEquals(0, a.removed);
        assertTrue(a.added.size() == 25);
        assertNotNull(find("Bank"));
    }

    @Test
    public void mailInsideTheWindowButMissingIsDroppedEvenWhenTheListWasFull() {
        notification("a@gmail.com", "Ravi", "Lunch?", now - 3 * 3_600_000L);
        List<MailRow> r = new ArrayList<>();
        for (int i = 0; i < 25; i++) r.add(row("S" + i, "Subject number " + i, "x", i < 20 ? "10:00 am" : "Nov 29", null));
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", r, 25, false);
        assertEquals(1, a.removed);
        assertNull(find("Ravi"));
    }

    @Test
    public void unknownDatesNeverDropForAbsence() {
        notification("a@gmail.com", "Ravi", "Lunch?", now - 3 * 3_600_000L);
        List<MailRow> r = new ArrayList<>();
        for (int i = 0; i < 25; i++) r.add(row("S" + i, "Subject number " + i, "x", "???", null));
        assertEquals(0, cache.apply(MailApp.GMAIL, "a@gmail.com", r, 25, false).removed);
        assertNotNull(find("Ravi"));
    }

    @Test
    public void justArrivedNotificationIsNotDroppedByAnOlderList() {
        notification("a@gmail.com", "Ravi", "Lunch?", now - 30_000L);
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Amazon", "Order", "x", "9:00 am", null)), 25, false);
        assertNotNull(find("Ravi"));
    }

    @Test
    public void anEmptyReadNeverEmptiesTheCache() {
        notification("a@gmail.com", "Ravi", "Lunch?", now - 3_600_000L);
        MailCache.Applied a = cache.apply(MailApp.GMAIL, "a@gmail.com", new ArrayList<>(), 25, false);
        assertEquals(0, a.removed);
        assertNotNull(find("Ravi"));
        assertEquals(0, cache.apply(MailApp.GMAIL, "a@gmail.com", null, 25, false).removed);
    }

    @Test
    public void otherAccountsAndAppsAreNotTouched() {
        notification("b@gmail.com", "Ravi", "Lunch?", now - 3_600_000L);
        List<MsgRecord> sms = new ArrayList<>();
        sms.add(new MsgRecord("s1", Source.SMS, "", "BANK", "BANK", "debited", now - 3_600_000L, "k", 0));
        store.append(sms, false);
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Amazon", "Order", "x", "9:00 am", null)), 25, false);
        assertNotNull(find("Ravi"));
        assertNotNull(find("BANK"));
    }

    @Test
    public void accountlessNotificationIsDroppedOnlyWhenOneAccountWasRead() {
        notification("", "Ravi", "Lunch?", now - 3_600_000L);
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Amazon", "Order", "x", "9:00 am", null)), 25, false);
        assertNotNull(find("Ravi"));
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(row("Amazon", "Order", "x", "9:00 am", null)), 25, true);
        assertNull(find("Ravi"));
    }

    @Test
    public void actedViaJarvisForgetsTheMail() {
        notification("a@gmail.com", "Ravi Kumar", "Lunch?", now - 3_600_000L);
        notification("a@gmail.com", "Amazon", "Order", now - 7_200_000L);
        assertEquals(1, cache.acted("Ravi", "Lunch?"));
        assertNull(find("Ravi Kumar"));
        assertNotNull(find("Amazon"));
        assertEquals(0, cache.acted("", ""));
        assertEquals(0, cache.acted("Nobody", "Nothing"));
    }

    @Test
    public void actedNeverTouchesNonMail() {
        List<MsgRecord> wa = new ArrayList<>();
        wa.add(new MsgRecord("w1", Source.WHATSAPP, "", "Ravi", "Ravi", "Lunch?", now, "k", 0));
        store.append(wa, false);
        assertEquals(0, cache.acted("Ravi", "Lunch?"));
        assertEquals(1, store.recent(0).size());
    }

    @Test
    public void readAloudMarksReadAndIsNotReAddedOrWaiting() {
        MailRow ravi = row("Ravi", "Lunch?", "tomorrow", "10:45 am", null);
        cache.apply(MailApp.GMAIL, "a@gmail.com", rows(ravi), 25, false);
        assertEquals(1, cache.waiting(null).size());
        assertEquals(1, cache.markRead(rows(ravi)));
        assertEquals(0, cache.waiting(null).size());
        now += 600_000;
        MailCache.Applied again = cache.apply(MailApp.GMAIL, "a@gmail.com", rows(ravi), 25, false);
        assertEquals(0, again.added.size());
        assertEquals(1, store.recent(0).size());
        assertTrue(store.recent(0).get(0).has(MsgRecord.READ));
    }

    @Test
    public void rowDatesGiveEstimatedTimes() {
        assertEquals(now, row("A", "S", "x", "10:00 am", null).estimatedTime(now));
        assertEquals(now - DAY, row("A", "S", "x", "Yesterday", null).estimatedTime(now));
        assertFalse(row("A", "S", "x", "Yesterday", null).ageDays < 0);
    }

    @Test
    public void rowParsing() {
        MailRow r = row("Ravi, me 3", "Re: Lunch", "sure", "10:45 am", null);
        assertEquals("Ravi", r.sender);
        assertTrue(r.fromMe);
        assertFalse(row("Ravi", "x", "y", "1:00 pm", null).fromMe);
        assertNull(row("Drafts", "x", "y", "1:00 pm", null));
        assertNull(row("", "", "y", "1:00 pm", null));
        assertEquals("Ravi", row("Me, Ravi", "x", "y", "1:00 pm", null).sender);
    }

    private MsgRecord find(String sender) {
        for (MsgRecord r : store.recent(0)) if (r.sender.equals(sender)) return r;
        return null;
    }
}
