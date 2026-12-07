package com.example.voiceassistant.features.datareview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.devkit.DevStore;
import com.example.voiceassistant.features.devkit.WorkLog;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Decisions 16-18 by voice: every delete is read back and asked first; "no" keeps everything; other features keep their phrases. */
public class DataReviewFeatureTest {
    private TestPhone.Ctx ctx;
    private FakeConversation c;
    private final DataReviewFeature f = new DataReviewFeature();

    @Before
    public void setUp() {
        ctx = TestPhone.fresh();
        c = new FakeConversation(ctx);
        DataReviewFeature.lockedForTests = false;
    }

    @After
    public void tearDown() {
        DataReviewFeature.lockedForTests = null;
        DataReview.setKnownForTests(null);
    }

    private String say(String s) {
        if (!c.user(s)) {
            assertTrue("not claimed: " + s, f.matches(s));
            f.handle(c, s);
        }
        return c.last();
    }

    private static long ms(LocalDate d) {
        return d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 3_600_000L * 10;
    }

    private void seedWorkLog() {
        LocalDate today = LocalDate.now();
        LocalDate lastWeek = today.with(DayOfWeek.MONDAY).minusWeeks(1).plusDays(2);
        DevStore.setLog(ctx, Arrays.asList(new WorkLog.Entry(1, ms(lastWeek), 30, "fixed the login bug"),
                new WorkLog.Entry(2, ms(lastWeek.plusDays(1)), 0, "deployed the payments service"),
                new WorkLog.Entry(3, ms(today), 0, "reviewed Ravi's PR")));
    }

    @Test
    public void forgetLastWeekAsksAndDeletesOnlyLastWeek() {
        seedWorkLog();
        String q = say("forget everything about last week");
        assertTrue(q, q.contains("2 things") && q.contains("work log") && q.endsWith("?"));
        assertTrue(c.waiting());
        assertEquals(3, DevStore.log(ctx).size()); // nothing gone before the yes
        String done = say("yes");
        assertTrue(done, done.contains("deleted 2"));
        List<WorkLog.Entry> left = DevStore.log(ctx);
        assertEquals(1, left.size());
        assertEquals("reviewed Ravi's PR", left.get(0).text);
    }

    @Test
    public void noKeepsEverything() {
        seedWorkLog();
        say("delete my work log");
        assertTrue(c.waiting());
        assertTrue(say("no").contains("nothing was deleted"));
        assertEquals(3, DevStore.log(ctx).size());
    }

    @Test
    public void aboutMeSummarisesEveryStoreAndTopicFindsAcrossStores() {
        seedWorkLog();
        JsonStore.of(ctx, "friend").put("nick", "Chief");
        String s = say("what do you remember about me");
        assertTrue(s, s.contains("3 work log") && s.contains("life events") && s.contains("forget"));
        String t = say("what have you saved about ravi");
        assertTrue(t, t.contains("1 thing") && t.contains("reviewed Ravi's PR"));
        assertTrue(say("what do you remember about the moon").contains("don't keep anything"));
    }

    @Test
    public void forgetTopicReadsBackThenDeletes() {
        seedWorkLog();
        String q = say("forget the login bug");
        assertTrue(q, q.startsWith("Shall I forget this") && q.contains("login"));
        say("yes");
        assertEquals(2, DevStore.log(ctx).size());
        assertTrue(say("forget the login bug").contains("nothing to forget"));
    }

    @Test
    public void forgetEverythingAsksTwice() {
        seedWorkLog();
        say("forget everything about me");
        say("yes");
        assertEquals(3, DevStore.log(ctx).size());
        assertTrue(c.last(), c.last().contains("can't be undone"));
        say("yes");
        assertTrue(DevStore.log(ctx).isEmpty());
    }

    @Test
    public void lockedPhoneTalksAboutNothingKeptButAnswersCapabilities() {
        seedWorkLog();
        DataReviewFeature.lockedForTests = true;
        assertTrue(say("what do you remember about me").contains("unlock"));
        assertTrue(say("delete my work log").contains("unlock"));
        assertEquals(3, DevStore.log(ctx).size());
        assertTrue(say("can you read tamil").startsWith("Not yet"));
    }

    @Test
    public void teachThisAndTheConfirmedTestList() {
        long now = System.currentTimeMillis();
        MissLog.record(ctx, "buzz Priya 9876543210 now", Arrays.asList("call {name}=0.62"), now);
        assertTrue(say("what did you not understand this week").contains("buzz Priya"));
        say("no");
        String q = say("teach this");
        assertTrue(q, q.contains("what should I do"));
        assertTrue(say("call priya").startsWith("Got it"));
        String ask = say("add this to the test list");
        assertTrue(ask, ask.contains("buzz {name} [number] now") || ask.contains("buzz {name} {n} now"));
        assertTrue(ReplayCorpus.list(ctx).isEmpty()); // only after the yes
        say("yes");
        assertEquals(1, ReplayCorpus.list(ctx).size());
        assertFalse(ReplayCorpus.export(ctx).contains("9876"));
        assertFalse(ReplayCorpus.export(ctx).toLowerCase().contains("priya"));
        assertTrue(say("how many phrases are in the test list").contains("1 phrase"));
        say("wipe the test list");
        say("yes");
        assertTrue(ReplayCorpus.list(ctx).isEmpty());
    }

    @Test
    public void secretsNeverEnterTheMissesOrTheTestList() {
        long now = System.currentTimeMillis();
        assertFalse(MissLog.record(ctx, "my cvv is 123", null, now));
        assertFalse(MissLog.record(ctx, "card number 4111 1111 1111 1111 expiry 12/29", null, now));
        assertTrue(MissLog.list(ctx, now).isEmpty());
        assertNull(ReplayCorpus.preview("my cvv is 123"));
        assertNull(ReplayCorpus.addConfirmed(ctx, "my cvv is 123", "", now));
        assertTrue(ReplayCorpus.list(ctx).isEmpty());
        // the private file is the backup-excluded one
        assertEquals("datareview_private", PrivateLines.PREFS);
    }

    @Test
    public void ownPhrasesAreClaimed() {
        for (String s : new String[]{"what do you remember about me", "what do you know about me", "what data do you have about me",
                "forget everything about last week", "delete everything from yesterday", "forget the last 3 days", "delete my work log",
                "forget everything about me", "delete all my data", "what did you not understand this week", "teach this",
                "add this to the test list", "wipe the test list", "clear the misses", "can you read tamil", "can you understand tamil",
                "forget ravi", "forget everything about the login bug", "what have you saved about ravi"}) {
            assertNotNull(s, DataReviewFeature.parse(s, true));
        }
    }

    @Test
    public void otherFeaturesKeepTheirPhrases() {
        for (String s : new String[]{"forget my locker number", "forget my interview", "forget about my mother", "forget everything about my life",
                "forget everything you know about my life", "forget my blood group", "forget all my price notes", "forget my bike mileage",
                "forget what i taught you", "forget the word kaushik", "forget the nickname amma", "delete all reminders", "what do you remember",
                "forget it", "forget that", "forget everything", "what do you know about messi", "what do you know about black holes",
                "delete the last expense", "clear my shopping list", "what can you do", "what's going on in my life",
                "what do you remember about my life", "what did i miss", "delete my passport details", "remember my locker number is 4521"}) {
            assertNull(s, DataReviewFeature.parse(s, true));
        }
    }

    @Test
    public void knowAboutXOnlyWhenSomethingIsKept() {
        assertNull(DataReviewFeature.parse("what do you know about ravi", true));
        DataReview.setKnownForTests(new HashSet<>(Arrays.asList("ravi", "pr")));
        assertNotNull(DataReviewFeature.parse("what do you know about ravi", true));
        assertNull(DataReviewFeature.parse("what do you know about messi", true));
    }

    @Test
    public void repliesNeverSaySir() {
        seedWorkLog();
        for (String s : new String[]{"what do you remember about me", "forget everything about last week", "no", "teach this",
                "what did you not understand", "can you read tamil", "can you speak tamil", "do price alerts work"}) {
            String r = say(s);
            assertFalse(r, r.toLowerCase().matches("(?s).*\\bsir\\b.*"));
        }
    }
}
