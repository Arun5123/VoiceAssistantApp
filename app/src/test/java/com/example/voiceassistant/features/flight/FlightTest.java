package com.example.voiceassistant.features.flight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

/** The recorder facade end to end on a temp folder, with a fake clock and writes on the calling thread. */
public class FlightTest {
    private File dir;
    private long now = 1_800_000_000_000L;
    private long debugUntil;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("flight").toFile();
        Flight.setUp(new FlightStore(new File(dir, "flight")), new Flight.Settings() {
            @Override
            public String salt() {
                return "test-salt";
            }

            @Override
            public long debugUntil() {
                return debugUntil;
            }

            @Override
            public void setDebugUntil(long until) {
                debugUntil = until;
            }
        }, Flight.DIRECT, () -> now, new File(new File(dir, "logs"), "flight-export.txt"));
    }

    @After
    public void tearDown() {
        Flight.wipe();
    }

    private List<FlightRecord> commands() {
        return FlightStats.commands(Flight.readAll());
    }

    private void command(String words, String handler, String pass, long replyAfterMs) {
        Flight.begin(words, false);
        Flight.claim(handler, pass);
        now += replyAfterMs;
        Flight.replied();
    }

    @Test
    public void oneRecordPerCommandWithHandlerPassLatencyAndLockState() {
        Flight.begin("what's the weather tomorrow", true);
        Flight.claim("weather", FlightRecord.EARLY);
        now += 850;
        Flight.replied();
        now += 3000;
        Flight.replied(); // a second reply changes nothing
        List<FlightRecord> cmds = commands();
        assertEquals(1, cmds.size());
        FlightRecord r = cmds.get(0);
        assertEquals("weather", r.handler);
        assertEquals(FlightRecord.EARLY, r.pass);
        assertEquals(850, r.latencyMs);
        assertTrue(r.locked);
        assertEquals(4, r.words);
        assertEquals(FlightRecord.OK, r.outcome());
        assertNull("no words by default", r.text);
        assertEquals(FlightRules.hash("test-salt", "what's the weather tomorrow"), r.hash);
    }

    @Test
    public void wordsNeverReachTheDiskByDefault() throws Exception {
        command("send ravi the address of the new office", "comms", FlightRecord.NORMAL, 100);
        Flight.flush();
        String disk = new String(Files.readAllBytes(new File(new File(dir, "flight"), FlightStore.CURRENT).toPath()), "UTF-8");
        assertFalse(disk, disk.contains("ravi"));
        assertFalse(disk, disk.contains("office"));
        assertTrue(disk, disk.contains("len=8"));
    }

    @Test
    public void repeatWithinTwentySecondsMarksTheCommandBefore() {
        command("open the camera app", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 300);
        now += 5_000;
        command("open the camera app", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 300);
        now += 30_000;
        command("open the camera app", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 300); // too late to be a repeat
        List<FlightRecord> cmds = commands();
        assertEquals(3, cmds.size());
        assertTrue(cmds.get(0).outcomes.contains(FlightRecord.REPEAT));
        assertFalse(cmds.get(1).outcomes.contains(FlightRecord.REPEAT));
        assertFalse(cmds.get(2).outcomes.contains(FlightRecord.REPEAT));
    }

    @Test
    public void yesTwiceIsNotARepeat() {
        command("yes", FlightRecord.ANSWER, FlightRecord.ANSWER, 100);
        now += 2_000;
        command("yes", FlightRecord.ANSWER, FlightRecord.ANSWER, 100);
        assertFalse(commands().get(0).problem());
    }

    @Test
    public void correctionWithinTwentySeconds() {
        command("call ravi", "call", FlightRecord.BUILTIN, 200);
        now += 4_000;
        command("no I said call ravi kumar", "call", FlightRecord.BUILTIN, 200);
        assertTrue(commands().get(0).outcomes.contains(FlightRecord.CORRECTION));
    }

    @Test
    public void thatWasWrongFlagsTheReplyBeforeEvenMuchLater() {
        command("who is the cm of kerala", FlightRecord.WEB, FlightRecord.WEB, 2000);
        now += 60_000;
        Flight.begin("that was wrong", false);
        Flight.claim("flight", FlightRecord.EARLY);
        assertTrue(Flight.flagPrevious(FlightRecord.WRONG));
        Flight.replied();
        List<FlightRecord> cmds = commands();
        assertEquals(2, cmds.size());
        assertTrue(cmds.get(0).outcomes.contains(FlightRecord.WRONG));
        assertTrue(cmds.get(0).problem());
        assertFalse(cmds.get(1).problem());
    }

    @Test
    public void flagWithNothingBeforeSaysSo() {
        Flight.begin("that was annoying", false);
        assertFalse(Flight.flagPrevious(FlightRecord.ANNOYING));
    }

    @Test
    public void didYouMeanAnswersMarkTheGuessedCommand() {
        Flight.begin("ring up the rava", false);
        Flight.claim("dym", FlightRecord.FALLBACK);
        Flight.didYouMeanAsked();
        Flight.replied();
        now += 3_000;
        Flight.begin("no", false);
        Flight.claim(FlightRecord.ANSWER, FlightRecord.ANSWER);
        Flight.didYouMeanAnswered(false);
        List<FlightRecord> cmds = commands();
        assertTrue(cmds.get(0).outcomes.contains(FlightRecord.DYM_ASKED));
        assertTrue(cmds.get(0).outcomes.contains(FlightRecord.DYM_NO));
    }

    @Test
    public void errorAndWebOutcomes() {
        Flight.begin("analyse tcs", false);
        Flight.claim("fundamentals", FlightRecord.EARLY);
        Flight.outcome(FlightRecord.ERROR);
        Flight.replied();
        Flight.begin("who won the match", false);
        Flight.claim(FlightRecord.WEB, FlightRecord.WEB);
        Flight.outcome(FlightRecord.WEB_NONE);
        List<FlightRecord> cmds = commands();
        assertEquals(FlightRecord.ERROR, cmds.get(0).outcome());
        assertEquals(FlightRecord.WEB_NONE, cmds.get(1).outcome());
        assertEquals(-1, cmds.get(1).latencyMs);
    }

    @Test
    public void debugTextKeepsScrubbedWordsForTwentyFourHoursOnly() {
        Flight.setDebugText(true);
        assertTrue(Flight.debugTextOn());
        command("remind me to email ravi@example.com", "reminders", FlightRecord.BUILTIN, 100);
        Flight.flush();
        FlightRecord r = commands().get(0);
        assertNotNull(r.text);
        assertFalse(r.text, r.text.contains("ravi@example.com"));
        assertTrue(r.text, r.text.contains("remind me"));
        // A day later the switch is off by itself and the words are gone.
        now += FlightRules.DEBUG_TEXT_MS + 1;
        assertFalse(Flight.debugTextOn());
        assertNull(commands().get(0).text);
        command("what time is it", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 100);
        assertNull(commands().get(1).text);
    }

    @Test
    public void turningDebugTextOffDropsKeptWordsAtOnce() {
        Flight.setDebugText(true);
        command("what time is it", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 100);
        Flight.flush();
        assertNotNull(commands().get(0).text);
        Flight.setDebugText(false);
        assertNull(commands().get(0).text);
    }

    @Test
    public void secretsAreNeverWrittenEvenWithDebugText() throws Exception {
        Flight.setDebugText(true);
        command("my atm pin is 4821", "secret", FlightRecord.GUARD, 100);
        Flight.note("the otp was 482913 and it read it out");
        Flight.flush();
        String disk = new String(Files.readAllBytes(new File(new File(dir, "flight"), FlightStore.CURRENT).toPath()), "UTF-8");
        assertFalse(disk, disk.contains("4821"));
        assertFalse(disk, disk.contains("482913"));
    }

    @Test
    public void noteKeepsTheLastEvents() {
        command("what's the nifty", "trader", FlightRecord.EARLY, 900);
        command("what's the nifty", "trader", FlightRecord.EARLY, 900);
        assertTrue(Flight.note("it didn't hear me at market open"));
        List<FlightRecord> notes = FlightStats.ofKind(Flight.readAll(), FlightRecord.NOTE, 0, Long.MAX_VALUE);
        assertEquals(1, notes.size());
        assertEquals("it didn't hear me at market open", notes.get(0).text);
        assertTrue(notes.get(0).context, notes.get(0).context.startsWith("trader:"));
    }

    @Test
    public void crashWritesStackAndLastTwentyEvents() {
        for (int i = 0; i < 25; i++) command("command number " + i, "f" + i, FlightRecord.NORMAL, 10);
        Flight.begin("open camera", false);
        Flight.crash(Thread.currentThread(), new IllegalStateException("boom while sending to ravi@example.com"));
        List<FlightRecord> all = Flight.readAll();
        List<FlightRecord> crashes = FlightStats.ofKind(all, FlightRecord.CRASH, 0, Long.MAX_VALUE);
        assertEquals(1, crashes.size());
        FlightRecord c = crashes.get(0);
        assertTrue(c.stack, c.stack.contains("FlightTest"));
        assertFalse(c.text, c.text.contains("ravi@example.com"));
        assertEquals(FlightRules.LAST_EVENTS, c.context.split(",").length);
        assertFalse(c.context.contains("f0:"));
        // The command that was running when it crashed is kept as an error.
        List<FlightRecord> cmds = FlightStats.commands(all);
        assertEquals(FlightRecord.ERROR, cmds.get(cmds.size() - 1).outcome());
        assertTrue(Flight.lastEvents().contains("crash"));
    }

    @Test
    public void exportAndWipe() {
        command("what time is it", FlightRecord.BUILTIN, FlightRecord.BUILTIN, 100);
        File out = Flight.export();
        assertNotNull(out);
        assertTrue(out.isFile());
        Flight.setDebugText(true);
        Flight.wipe();
        assertFalse(out.isFile());
        assertTrue(Flight.readAll().isEmpty());
        assertFalse(Flight.debugTextOn());
        assertEquals("", Flight.lastEvents());
    }

    @Test
    public void callsBeforeInitDoNothing() {
        Flight.setUp(null, null, Flight.DIRECT, () -> now, null);
        Flight.begin("hello", false);
        Flight.claim("x", FlightRecord.EARLY);
        Flight.replied();
        Flight.outcome(FlightRecord.ERROR);
        assertFalse(Flight.flagPrevious(FlightRecord.WRONG));
        assertTrue(Flight.readAll().isEmpty());
        assertNull(Flight.export());
    }
}
