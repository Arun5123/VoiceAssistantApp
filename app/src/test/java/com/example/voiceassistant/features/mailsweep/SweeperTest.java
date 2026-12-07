package com.example.voiceassistant.features.mailsweep;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.companion.store.MsgStore;
import com.example.voiceassistant.features.companion.store.Sealer;

import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public class SweeperTest {
    /** A scripted phone: everything runs inline, delays are recorded. */
    static final class FakePhone implements Driver {
        final Set<String> installed = new HashSet<>();
        final Set<String> wontLaunch = new HashSet<>();
        final Set<String> neverForeground = new HashSet<>();
        final Set<String> showingEmail = new HashSet<>();
        final Map<String, List<String>> accounts = new HashMap<>();
        final Set<String> unswitchable = new HashSet<>();
        /** pkg|account -> rows ("" account for the unknown one). */
        final Map<String, List<MailRow>> inbox = new HashMap<>();
        final List<String> log = new ArrayList<>();
        String current = "";
        boolean returned;
        Calendar cal;

        @Override
        public boolean installed(String pkg) {
            return installed.contains(pkg);
        }

        @Override
        public boolean launch(String pkg) {
            log.add("launch " + pkg);
            return !wontLaunch.contains(pkg);
        }

        @Override
        public boolean inForeground(String pkg) {
            return !neverForeground.contains(pkg);
        }

        @Override
        public boolean showsOpenEmail(String pkg) {
            return showingEmail.contains(pkg);
        }

        @Override
        public void back() {
            log.add("back");
        }

        @Override
        public void listAccounts(String pkg, Consumer<List<String>> done) {
            List<String> a = accounts.get(pkg);
            current = a == null || a.isEmpty() ? "" : a.get(0);
            done.accept(a == null ? new ArrayList<>() : a);
        }

        @Override
        public void switchAccount(String pkg, String account, Consumer<Boolean> done) {
            log.add("switch " + account);
            if (unswitchable.contains(account)) {
                done.accept(false);
                return;
            }
            current = account;
            done.accept(true);
        }

        @Override
        public void readRows(String pkg, int max, Consumer<List<MailRow>> done) {
            log.add("read " + pkg + " " + current);
            done.accept(inbox.get(pkg + "|" + current));
        }

        @Override
        public void later(Runnable r, long ms) {
            r.run();
        }

        @Override
        public void io(Runnable r) {
            r.run();
        }

        @Override
        public void returnToJarvis() {
            returned = true;
        }
    }

    private FakePhone phone;
    private MsgStore store;
    private MailCache cache;
    private Calendar cal;
    private long now;

    @Before
    public void setUp() throws IOException {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(2026, Calendar.DECEMBER, 1, 15, 0, 0);
        cal = c;
        now = c.getTimeInMillis();
        File dir = Files.createTempDirectory("mailsweep2").toFile();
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
        phone = new FakePhone();
        phone.cal = cal;
    }

    private MailRow row(String sender, String subject) {
        return MailRow.of(sender, "10:00 am", subject, "snippet", null, cal);
    }

    private SweepResult sweep(MailApp... apps) {
        final SweepResult[] out = new SweepResult[1];
        new Sweeper(phone, cache).run(Arrays.asList(apps), r -> out[0] = r);
        assertNotNull("sweep never finished", out[0]);
        assertTrue(phone.returned);
        return out[0];
    }

    @Test
    public void readsEveryGmailAccountAndOutlook() {
        phone.installed.addAll(Arrays.asList(MailApp.GMAIL.pkg, MailApp.OUTLOOK.pkg));
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com", "b@gmail.com"));
        phone.accounts.put(MailApp.OUTLOOK.pkg, Arrays.asList("me@work.com"));
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Ravi", "Lunch?"), row("Amazon", "Order")));
        phone.inbox.put(MailApp.GMAIL.pkg + "|b@gmail.com", Arrays.asList(row("Bank", "Statement")));
        phone.inbox.put(MailApp.OUTLOOK.pkg + "|me@work.com", Arrays.asList(row("HR", "Policy")));
        SweepResult r = sweep(MailApp.GMAIL, MailApp.OUTLOOK);
        assertEquals(2, r.apps.size());
        assertEquals(2, r.apps.get(0).accounts.size());
        assertEquals(4, r.totalWaiting());
        assertEquals(4, r.totalAdded());
        assertEquals(4, store.recent(0).size());
        assertEquals(Arrays.asList("launch com.google.android.gm", "read com.google.android.gm a@gmail.com", "switch b@gmail.com",
                "read com.google.android.gm b@gmail.com", "launch com.microsoft.office.outlook", "read com.microsoft.office.outlook me@work.com"), phone.log);
        String said = SweepSpeech.speak(r, false);
        assertTrue(said, said.contains("Gmail, a@gmail.com: 2 emails waiting, from Ravi and Amazon"));
        assertTrue(said, said.contains("Gmail, b@gmail.com: 1 email waiting, from Bank"));
        assertTrue(said, said.contains("Outlook, me@work.com: 1 email waiting"));
        assertFalse(said, said.contains("couldn't"));
    }

    @Test
    public void secondSweepDropsWhatWasDealtWith() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com"));
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Ravi", "Lunch?"), row("Amazon", "Order")));
        sweep(MailApp.GMAIL);
        now += 3_600_000;
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Amazon", "Order")));
        SweepResult r = sweep(MailApp.GMAIL);
        assertEquals(1, r.totalRemoved());
        assertEquals(0, r.totalAdded());
        assertEquals(1, store.recent(0).size());
        assertTrue(SweepSpeech.speak(r, false).contains("I dropped 1 email you've already dealt with"));
    }

    @Test
    public void accountThatCannotBeSwitchedToIsReportedNotGuessed() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com", "b@gmail.com"));
        phone.unswitchable.add("b@gmail.com");
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Ravi", "Lunch?")));
        SweepResult r = sweep(MailApp.GMAIL);
        assertEquals(SweepResult.Status.OK, r.apps.get(0).status);
        assertFalse(r.apps.get(0).accounts.get(1).read);
        assertEquals(1, store.recent(0).size());
        String said = SweepSpeech.speak(r, false);
        assertTrue(said, said.contains("I couldn't open Gmail, b@gmail.com."));
        assertTrue(said, said.contains("Some accounts could not be read."));
    }

    @Test
    public void unknownAccountsAreSaidHonestly() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.inbox.put(MailApp.GMAIL.pkg + "|", Arrays.asList(row("Ravi", "Lunch?")));
        SweepResult r = sweep(MailApp.GMAIL);
        assertTrue(r.apps.get(0).accountsUnknown);
        assertEquals(1, r.totalWaiting());
        assertTrue(SweepSpeech.speak(r, false).contains("only read the one on screen"));
    }

    @Test
    public void appThatNeverCameToTheFrontIsSkippedWithAnHonestLine() {
        phone.installed.addAll(Arrays.asList(MailApp.GMAIL.pkg, MailApp.OUTLOOK.pkg));
        phone.neverForeground.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.OUTLOOK.pkg, Arrays.asList("me@work.com"));
        phone.inbox.put(MailApp.OUTLOOK.pkg + "|me@work.com", Arrays.asList(row("HR", "Policy")));
        SweepResult r = sweep(MailApp.GMAIL, MailApp.OUTLOOK);
        assertEquals(SweepResult.Status.NOT_SHOWN, r.apps.get(0).status);
        assertEquals(SweepResult.Status.OK, r.apps.get(1).status);
        assertEquals(1, store.recent(0).size());
        assertTrue(SweepSpeech.speak(r, false).startsWith("I couldn't get Gmail on the screen, so I skipped it."));
    }

    @Test
    public void notInstalledAndWontLaunch() {
        phone.installed.add(MailApp.OUTLOOK.pkg);
        phone.wontLaunch.add(MailApp.OUTLOOK.pkg);
        SweepResult r = sweep(MailApp.GMAIL, MailApp.OUTLOOK);
        assertEquals(SweepResult.Status.NOT_INSTALLED, r.apps.get(0).status);
        assertEquals(SweepResult.Status.NOT_SHOWN, r.apps.get(1).status);
        assertEquals(0, store.recent(0).size());
        assertEquals(0, r.totalWaiting());
    }

    @Test
    public void unreadableInboxLeavesTheCacheAlone() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com"));
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Ravi", "Lunch?")));
        sweep(MailApp.GMAIL);
        phone.inbox.remove(MailApp.GMAIL.pkg + "|a@gmail.com"); // the screen could not be read this time
        now += 3_600_000;
        SweepResult r = sweep(MailApp.GMAIL);
        assertEquals(SweepResult.Status.UNREADABLE, r.apps.get(0).status);
        assertEquals(1, store.recent(0).size());
        assertTrue(SweepSpeech.speak(r, false).contains("couldn't read Gmail's inbox list"));
    }

    @Test
    public void anOpenEmailIsClosedFirst() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.showingEmail.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com"));
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(row("Ravi", "Lunch?")));
        sweep(MailApp.GMAIL);
        assertEquals("back", phone.log.get(1));
    }

    @Test
    public void nothingWaitingAndTamil() {
        phone.installed.add(MailApp.GMAIL.pkg);
        phone.accounts.put(MailApp.GMAIL.pkg, Arrays.asList("a@gmail.com"));
        phone.inbox.put(MailApp.GMAIL.pkg + "|a@gmail.com", Arrays.asList(MailRow.of("Ravi, me 2", "9:00 am", "Lunch", "ok", null, cal)));
        SweepResult r = sweep(MailApp.GMAIL);
        assertEquals(0, r.totalWaiting());
        assertTrue(SweepSpeech.speak(r, false).contains("nothing waiting"));
        assertTrue(SweepSpeech.speak(r, true).contains("காத்திருக்கும் மெயில் இல்லை"));
    }

    @Test
    public void sendersLine() {
        List<MailRow> rows = new ArrayList<>();
        for (String s : new String[] {"A", "B", "C", "D", "E", "A"}) rows.add(row(s, "x"));
        assertEquals("A, B, C and 2 others", SweepSpeech.senders(rows, false));
        assertEquals("A and B", SweepSpeech.senders(rows.subList(0, 2), false));
        assertEquals("", SweepSpeech.senders(new ArrayList<>(), false));
        assertEquals("Opening Gmail and Outlook to check your email.", SweepSpeech.starting(Arrays.asList(MailApp.values()), false));
    }
}
