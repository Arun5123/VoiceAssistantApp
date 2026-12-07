package com.example.voiceassistant.features.callnotes;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public class CallNotesTest {
    private TimeZone tz;
    private long now;

    @Before
    public void setUp() {
        tz = TimeZone.getDefault();
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, 14, 0, 0); // Tuesday 2 PM
        c.set(Calendar.MILLISECOND, 0);
        now = c.getTimeInMillis();
    }

    private Calendar at(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return c;
    }

    // ------------------------------------------------------------------ parsing the answer

    @Test
    public void wholeAnswerIsTheNoteAndRemindersAreFound() {
        CallNoteParser.Parsed p = CallNoteParser.parse(
                "Ravi will send the papers by Friday and remind me to transfer the advance tomorrow at 10 am", now);
        assertTrue(p.note.startsWith("Ravi will send the papers"));
        assertEquals(1, p.reminders.size());
        CallNoteParser.Reminder r = p.reminders.get(0);
        assertEquals("transfer the advance", r.task);
        assertTrue(r.timeSpoken);
        assertEquals(11, at(r.at).get(Calendar.DAY_OF_MONTH));
        assertEquals(10, at(r.at).get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void reminderWithoutTimeIsTomorrowAtNine() {
        CallNoteParser.Parsed p = CallNoteParser.parse("remind me to call him back", now);
        assertEquals(1, p.reminders.size());
        CallNoteParser.Reminder r = p.reminders.get(0);
        assertEquals("call him back", r.task);
        assertFalse(r.timeSpoken);
        assertEquals(11, at(r.at).get(Calendar.DAY_OF_MONTH));
        assertEquals(9, at(r.at).get(Calendar.HOUR_OF_DAY));
    }

    @Test
    public void durationReminder() {
        CallNoteParser.Parsed p = CallNoteParser.parse("remind me in 2 hours to send the photos", now);
        assertEquals(1, p.reminders.size());
        assertEquals(now + 2 * 3_600_000L, p.reminders.get(0).at);
        assertEquals("send the photos", p.reminders.get(0).task);
    }

    @Test
    public void twoReminders() {
        CallNoteParser.Parsed p = CallNoteParser.parse("remind me to book tickets and remind me to pay the rent on friday", now);
        assertEquals(2, p.reminders.size());
        assertEquals("book tickets", p.reminders.get(0).task);
        assertEquals("pay the rent", p.reminders.get(1).task);
        assertEquals(Calendar.FRIDAY, at(p.reminders.get(1).at).get(Calendar.DAY_OF_WEEK));
    }

    @Test
    public void plainNoteHasNoReminders() {
        assertTrue(CallNoteParser.parse("Amma is coming on Sunday", now).reminders.isEmpty());
    }

    @Test
    public void nothingAnswers() {
        for (String s : new String[]{"no", "nothing", "no thanks", "not now", "nothing much", "nope", "இல்லை", "no, thank you"}) {
            assertTrue(s, CallNoteParser.isNothing(s));
        }
        assertFalse(CallNoteParser.isNothing("no he wants the money back"));
        assertFalse(CallNoteParser.isNothing("nothing urgent but call him on sunday"));
    }

    @Test
    public void stopAsking() {
        assertTrue(CallNoteParser.isStopAsking("stop asking after calls"));
        assertTrue(CallNoteParser.isStopAsking("don't ask me that again"));
        assertTrue(CallNoteParser.isStopAsking("dont ask me after every call"));
        assertTrue(CallNoteParser.isStopAsking("turn off call notes"));
        assertFalse(CallNoteParser.isStopAsking("he said don't ask about the money"));
    }

    // ------------------------------------------------------------------ commands

    @Test
    public void commands() {
        assertKind(CallNoteCommand.Kind.STOP_ASKING, "stop asking after calls");
        assertKind(CallNoteCommand.Kind.STOP_ASKING, "don't ask me after calls");
        assertKind(CallNoteCommand.Kind.START_ASKING, "ask me after calls again");
        assertKind(CallNoteCommand.Kind.START_ASKING, "start asking after calls");
        assertKind(CallNoteCommand.Kind.LAST, "what did i note from my last call");
        assertKind(CallNoteCommand.Kind.LIST, "read my call notes");
        assertKind(CallNoteCommand.Kind.LIST, "call notes");
        assertKind(CallNoteCommand.Kind.ADD, "add a note from my last call");
        assertEquals("ravi", CallNoteCommand.parse("add a call note for ravi").person);
        assertEquals("ravi", CallNoteCommand.parse("what did ravi say on the call").person);
        assertEquals("amma", CallNoteCommand.parse("what did amma say during the call").person);
        assertEquals("ravi kumar", CallNoteCommand.parse("call notes for ravi kumar").person);
        assertEquals("ravi", CallNoteCommand.parse("what did i note from my call with ravi").person);
        assertEquals("priya", CallNoteCommand.parse("notes from my call with priya").person);
        assertEquals(CallNoteCommand.Kind.SEARCH, CallNoteCommand.parse("notes from my last call with priya").kind);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"call ravi", "when did i last call ravi", "what did ravi say", "read my notes",
                "take a note buy milk", "stop", "missed calls", "remind me to call amma", "who called me today"}) {
            assertNull(s, CallNoteCommand.parse(s));
        }
    }

    private void assertKind(CallNoteCommand.Kind kind, String s) {
        CallNoteCommand c = CallNoteCommand.parse(s);
        assertNotNull(s, c);
        assertEquals(s, kind, c.kind);
    }

    // ------------------------------------------------------------------ rules, store, book

    @Test
    public void askOnlyAfterRealCalls() {
        assertTrue(CallPromptRules.shouldAsk(45, true, false, "+919876543210", "Ravi", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(12, true, false, "+919876543210", "Ravi", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(0, true, false, "+919876543210", "Ravi", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(45, false, false, "+919876543210", "Ravi", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(45, true, true, "+919876543210", "Ravi", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(45, true, false, "121", "", Long.MAX_VALUE));
        assertTrue(CallPromptRules.shouldAsk(45, true, false, "9876543210", "", Long.MAX_VALUE));
        assertFalse(CallPromptRules.shouldAsk(45, true, false, "9876543210", "Ravi", 10_000));
    }

    @Test
    public void drivingModeState() {
        assertTrue(CallPromptRules.commsModeOn("mode\tdriving\nreason\t\nstarted\t1\nuntil\t" + (now + 1000) + "\n", now));
        assertFalse(CallPromptRules.commsModeOn("mode\tdriving\nuntil\t" + (now - 1000) + "\n", now));
        assertFalse(CallPromptRules.commsModeOn("mode\t\nuntil\t0\n", now));
        assertFalse(CallPromptRules.commsModeOn("", now));
    }

    @Test
    public void storeRoundTrip() {
        List<CallNote> notes = new ArrayList<>();
        notes = CallNote.add(notes, new CallNote("Ravi Kumar", "+91 98765 43210", now, 60, "Papers\tby Friday"));
        notes = CallNote.add(notes, new CallNote("", "044 2345 6789", now + 5, 30, "Gas delivery"));
        List<CallNote> back = CallNote.decode(CallNote.encode(notes));
        assertEquals(2, back.size());
        assertEquals("Ravi Kumar", back.get(0).name);
        assertEquals("Papers by Friday", back.get(0).text);
        assertEquals(30, back.get(1).seconds);
    }

    @Test
    public void findByFirstNameNicknameOrNumber() {
        List<CallNote> notes = Arrays.asList(
                new CallNote("Ravi Kumar", "9876543210", now - 86_400_000L, 60, "Old one."),
                new CallNote("Lakshmi", "9000000001", now - 3_600_000L, 60, "Amma's note."),
                new CallNote("Ravi Kumar", "9876543210", now, 60, "New one."));
        List<CallNote> ravi = CallNoteBook.find(notes, "ravi", null);
        assertEquals(2, ravi.size());
        assertEquals("New one.", ravi.get(0).text);
        assertEquals(1, CallNoteBook.find(notes, "amma", "Lakshmi").size());
        assertEquals(0, CallNoteBook.find(notes, "ravi shankar", null).size());
        assertEquals(2, CallNoteBook.find(notes, "3210", null).size());
        String said = CallNoteBook.sayFor("Ravi", ravi, now, tz, false);
        assertTrue(said, said.startsWith("From your call today with Ravi: \"New one.\""));
        assertTrue(said, said.contains("yesterday"));
        assertTrue(CallNoteBook.sayFor("Priya", Collections.emptyList(), now, tz, false).contains("don't have any notes"));
    }

    @Test
    public void spokenLines() {
        assertEquals("Anything to remember from that call with Ravi?", CallPromptRules.question("Ravi", false));
        assertEquals("Ravi", CallNoteBook.who("Ravi Kumar", "", false));
        assertEquals("the number ending in 3 2 1 0", CallNoteBook.who("", "+919876543210", false));
        CallNoteParser.Reminder r = new CallNoteParser.Reminder("send the papers", now + 86_400_000L - 4 * 3_600_000L, true);
        String s = CallPromptRules.saved("Ravi", Collections.singletonList(r), now, tz, false);
        assertTrue(s, s.contains("I'll remind you to send the papers tomorrow at 10 AM."));
        assertEquals("Send the papers (from your call with Ravi)", CallPromptRules.reminderText("send the papers", "Ravi", false));
    }

    // ------------------------------------------------------------------ the conversation

    @Test
    public void flowSavesNoteAndReminder() {
        FakeEnv env = new FakeEnv();
        CallNoteFlow.env = env;
        FakeConversation c = new FakeConversation();
        CallNoteFlow.start(c, new CallNoteFlow.Call("Ravi Kumar", "9876543210", now, 90), true);
        assertEquals("Anything to remember from that call with Ravi?", c.last);
        assertTrue(c.answer("he will send the documents by friday, remind me to check my email tomorrow at 6 pm"));
        assertEquals(1, env.saved.size());
        assertEquals("Ravi Kumar", env.saved.get(0).name);
        assertTrue(env.saved.get(0).text.startsWith("He will send the documents"));
        assertEquals(1, env.reminders.size());
        assertTrue(env.reminders.get(0).startsWith("Check my email (from your call with Ravi)"));
        assertTrue(c.last, c.last.startsWith("Got it."));
    }

    @Test
    public void flowNoEndsPolitely() {
        FakeEnv env = new FakeEnv();
        CallNoteFlow.env = env;
        FakeConversation c = new FakeConversation();
        CallNoteFlow.start(c, new CallNoteFlow.Call("Amma", "9000000001", now, 90), true);
        assertTrue(c.answer("no"));
        assertTrue(env.saved.isEmpty());
        assertEquals("Alright.", c.last);
        assertFalse(c.keep);
    }

    @Test
    public void flowStopAsking() {
        FakeEnv env = new FakeEnv();
        CallNoteFlow.env = env;
        FakeConversation c = new FakeConversation();
        CallNoteFlow.start(c, new CallNoteFlow.Call("Amma", "9000000001", now, 90), true);
        assertTrue(c.answer("stop asking after calls"));
        assertEquals(Boolean.FALSE, env.asking);
        assertTrue(env.saved.isEmpty());
    }

    @Test
    public void flowBareYesAsksForTheNote() {
        FakeEnv env = new FakeEnv();
        CallNoteFlow.env = env;
        FakeConversation c = new FakeConversation();
        CallNoteFlow.start(c, new CallNoteFlow.Call("Amma", "9000000001", now, 90), true);
        assertTrue(c.answer("yes"));
        assertEquals("Go ahead, what should I note?", c.last);
        assertTrue(c.answer("she needs the medicines on saturday"));
        assertEquals(1, env.saved.size());
    }

    private final class FakeEnv implements CallNoteFlow.Env {
        final List<CallNote> saved = new ArrayList<>();
        final List<String> reminders = new ArrayList<>();
        Boolean asking;

        @Override
        public void save(Context context, CallNote note) {
            saved.add(note);
        }

        @Override
        public void remind(Context context, String text, long at) {
            reminders.add(text);
        }

        @Override
        public void setAsking(Context context, boolean on) {
            asking = on;
        }

        @Override
        public long now() {
            return now;
        }
    }

    static final class FakeConversation implements Conversation {
        String last;
        boolean keep = true;
        Reply pending;

        boolean answer(String text) {
            Reply r = pending;
            pending = null;
            return r.handle(text);
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { last = text; keep = true; }
        @Override public void say(String text, boolean keepConversation, Runnable after) { last = text; keep = keepConversation; }
        @Override public void progress(String text, Runnable afterSpoken) { last = text; }
        @Override public void ask(String question, Reply handler) { last = question; pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { last = message; keep = false; }
        @Override public String original() { return null; }
        @Override public boolean isYes(String reply) { return reply.matches("(?i)(yes|yeah|ok|okay|sure)( .*)?"); }
        @Override public boolean isNo(String reply) { return reply.matches("(?i)(no|nope|cancel)( .*)?"); }
    }
}
