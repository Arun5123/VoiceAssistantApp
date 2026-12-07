package com.example.voiceassistant.features.family;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.assist.MessagingApps;
import com.example.voiceassistant.models.Contact;
import com.example.voiceassistant.utils.Conversation;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.TimeZone;

public class FamilyCheckInTest {
    private static final long DAY = CheckInLogic.DAY;
    private TimeZone tz;
    private long now;

    @Before
    public void setUp() {
        tz = TimeZone.getDefault();
        Calendar c = Calendar.getInstance();
        c.set(2026, Calendar.NOVEMBER, 10, 18, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        now = c.getTimeInMillis();
    }

    private CheckInRule amma(int days, boolean callsOnly, long created) {
        return new CheckInRule("Amma", "Lakshmi Kumar", "42", "+91 90000 00001", days, callsOnly, created);
    }

    // ------------------------------------------------------------------ commands

    @Test
    public void addCommands() {
        assertAdd("remind me if i haven't called amma in 3 days", "amma", 3, true);
        assertAdd("remind me if i havent called amma in 3 days", "amma", 3, true);
        assertAdd("remind me if i haven't spoken to my appa for a week", "appa", 7, true);
        assertAdd("message amma if i haven't called her in 3 days", "amma", 3, true);
        assertAdd("check in with appa every week", "appa", 7, false);
        assertAdd("check in with paati every 2 days", "paati", 2, false);
        assertAdd("remind me to check in with ravi kumar every two weeks", "ravi kumar", 14, false);
        assertAdd("make sure i call amma every other day", "amma", 2, true);
        assertAdd("tell me if i don't talk to akka for a couple of weeks", "akka", 14, true);
        assertAdd("keep in touch with priya once a month", "priya", 30, false);
        assertAdd("check in with appa daily", "appa", 1, false);
    }

    private void assertAdd(String s, String person, int days, boolean callsOnly) {
        CheckInCommand c = CheckInCommand.parse(s);
        assertNotNull(s, c);
        assertEquals(s, CheckInCommand.Kind.ADD, c.kind);
        assertEquals(s, person, c.person);
        assertEquals(s, days, c.days);
        assertEquals(s, callsOnly, c.callsOnly);
    }

    @Test
    public void otherCommands() {
        assertEquals(CheckInCommand.Kind.LATELY, CheckInCommand.parse("who haven't i called lately").kind);
        assertEquals(CheckInCommand.Kind.LATELY, CheckInCommand.parse("who have i not spoken to in a while").kind);
        assertEquals(CheckInCommand.Kind.LATELY, CheckInCommand.parse("who should i call").kind);
        assertEquals(CheckInCommand.Kind.LIST, CheckInCommand.parse("who am i checking in with").kind);
        assertEquals(CheckInCommand.Kind.LIST, CheckInCommand.parse("show my check ins").kind);
        CheckInCommand r = CheckInCommand.parse("stop checking in with ravi");
        assertEquals(CheckInCommand.Kind.REMOVE, r.kind);
        assertEquals("ravi", r.person);
        assertEquals("amma", CheckInCommand.parse("cancel the check in for amma").person);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"remind me to call amma in 3 days", "remind me to call amma at 5 pm", "call amma",
                "when did i last call amma", "who called me today", "remind me in 3 days to pay rent", "check my messages",
                "remind me if i haven't called her in 3 days"}) {
            assertNull(s, CheckInCommand.parse(s));
        }
    }

    @Test
    public void periods() {
        assertEquals(3, CheckInCommand.days("in 3 days"));
        assertEquals(7, CheckInCommand.days("a week"));
        assertEquals(21, CheckInCommand.days("three weeks"));
        assertEquals(30, CheckInCommand.days("a month"));
        assertEquals(14, CheckInCommand.days("fortnight"));
        assertEquals(1, CheckInCommand.days("every day"));
        assertEquals(3, CheckInCommand.days("every few days"));
        assertEquals(0, CheckInCommand.days("soon"));
    }

    // ------------------------------------------------------------------ logic

    @Test
    public void lastContactUsesTalkedCallsByNumberOrName() {
        CheckInRule r = amma(3, true, now - 30 * DAY);
        List<CheckInLogic.Call> calls = Arrays.asList(
                new CheckInLogic.Call("Lakshmi Kumar", "09000000001", 3, now - DAY, 0),      // missed: not talking
                new CheckInLogic.Call("", "+919000000001", 2, now - 4 * DAY, 120),           // outgoing, by number
                new CheckInLogic.Call("Ravi", "9876543210", 1, now - 2 * DAY, 300));
        assertEquals(now - 4 * DAY, CheckInLogic.lastContact(r, calls, Collections.emptyList()));
        List<CheckInLogic.Call> byName = Collections.singletonList(new CheckInLogic.Call("lakshmi kumar", "", 1, now - 2 * DAY, 60));
        assertEquals(now - 2 * DAY, CheckInLogic.lastContact(r, byName, Collections.emptyList()));
    }

    @Test
    public void sentMessagesCountOnlyForCheckIns() {
        List<CheckInLogic.Sent> sent = Collections.singletonList(new CheckInLogic.Sent("9000000001", now - DAY));
        assertEquals(0, CheckInLogic.lastContact(amma(3, true, 0), Collections.emptyList(), sent));
        assertEquals(now - DAY, CheckInLogic.lastContact(amma(3, false, 0), Collections.emptyList(), sent));
    }

    @Test
    public void overdueByCalendarDaysAndNotBeforeTheRuleExists() {
        CheckInRule r = amma(3, true, now - 30 * DAY);
        assertTrue(CheckInLogic.overdue(r, now - 3 * DAY, now, tz));
        assertFalse(CheckInLogic.overdue(r, now - 2 * DAY, now, tz));
        assertTrue(CheckInLogic.overdue(r, 0, now, tz));
        CheckInRule fresh = amma(3, true, now - DAY);
        assertFalse(CheckInLogic.overdue(fresh, 0, now, tz));
        r.lastNagDay = CheckInLogic.dayIndex(now, tz);
        assertFalse(CheckInLogic.due(r, now - 5 * DAY, now, tz));
        assertEquals(5, CheckInLogic.daysSince(now - 5 * DAY, now, tz));
        assertEquals(-1, CheckInLogic.daysSince(0, now, tz));
    }

    @Test
    public void latelyListsOverdueThenQuietRegulars() {
        CheckInRule r = amma(3, true, now - 60 * DAY);
        List<CheckInLogic.Call> calls = new ArrayList<>();
        calls.add(new CheckInLogic.Call("Lakshmi Kumar", "9000000001", 2, now - 5 * DAY, 60));
        for (int i = 0; i < 4; i++) calls.add(new CheckInLogic.Call("Ravi", "9876543210", 1, now - (20 + i * 5) * DAY, 60));
        for (int i = 0; i < 3; i++) calls.add(new CheckInLogic.Call("Priya", "9876500000", 1, now - (2 + i) * DAY, 60));
        for (int i = 0; i < 2; i++) calls.add(new CheckInLogic.Call("Shop", "9800000000", 1, now - 40 * DAY, 60));
        List<CheckInLogic.Quiet> quiet = CheckInLogic.lately(Collections.singletonList(r), calls, Collections.emptyList(), now, tz);
        assertEquals(2, quiet.size());
        assertEquals("Amma", quiet.get(0).name);
        assertEquals(5, quiet.get(0).days);
        assertEquals("Ravi", quiet.get(1).name);
        assertEquals(20, quiet.get(1).days);
        assertEquals("You haven't called Amma in 5 days and Ravi in 2 weeks.", CheckInWriter.lately(quiet, false));
    }

    @Test
    public void rulesRoundTripAndReplace() {
        CheckInRule a = amma(3, true, now);
        a.lastNagDay = 123;
        a.lastMessageAt = 456;
        List<CheckInRule> rules = CheckInRule.put(new ArrayList<>(), a);
        rules = CheckInRule.put(rules, new CheckInRule("Appa", "Kumar", "43", "9000000002", 7, false, now));
        rules = CheckInRule.put(rules, amma(5, true, now));
        List<CheckInRule> back = CheckInRule.decode(CheckInRule.encode(rules));
        assertEquals(2, back.size());
        assertEquals(5, CheckInRule.find(back, "amma").days);
        assertEquals("Appa", CheckInRule.find(back, "my appa").alias);
        assertNotNull(CheckInRule.find(back, "lakshmi"));
        CheckInRule d = CheckInRule.decode(CheckInRule.encode(Collections.singletonList(a))).get(0);
        assertEquals(123, d.lastNagDay);
        assertEquals(456, d.lastMessageAt);
    }

    // ------------------------------------------------------------------ words

    @Test
    public void nudgeLines() {
        assertEquals("You haven't called Amma in 3 days. Shall I call her, or send her a message?",
                CheckInWriter.nudge(amma(3, true, 0), 3, false));
        CheckInRule ravi = new CheckInRule("Ravi Kumar", "Ravi Kumar", "1", "9876543210", 7, false, 0);
        assertEquals("You haven't been in touch with Ravi in 2 weeks. Shall I call Ravi, or send a message?",
                CheckInWriter.nudge(ravi, 14, false));
        assertTrue(CheckInWriter.nudge(amma(3, true, 0), -1, false).contains("in over 3 days"));
        assertEquals("him", CheckInWriter.pronoun("Appa"));
        assertNull(CheckInWriter.pronoun("Ravi"));
        assertTrue(CheckInWriter.drafts(amma(3, true, 0), false).get(0).contains("Have you eaten?"));
        assertTrue(CheckInWriter.drafts(ravi, false).get(0).startsWith("Hey Ravi"));
        assertEquals("You're keeping in touch with Amma every 3 days and Appa every week.",
                CheckInWriter.list(Arrays.asList(amma(3, true, 0), new CheckInRule("Appa", "K", "", "", 7, false, 0)), false));
    }

    // ------------------------------------------------------------------ the conversation

    @Test
    public void callAfterTheUserAsks() {
        FakeEnv env = new FakeEnv();
        FamilyFlow.env = env;
        FakeConversation c = new FakeConversation();
        FamilyFlow.offer(c, amma(3, true, 0), 3);
        assertEquals("You haven't called Amma in 3 days. Shall I call her, or send her a message?", c.last);
        assertTrue(c.answer("call her"));
        assertEquals("+91 90000 00001", env.called);
        assertNull(env.sentText);
    }

    @Test
    public void messageIsReadBackAndSentOnlyAfterYes() {
        FakeEnv env = new FakeEnv();
        FamilyFlow.env = env;
        FakeConversation c = new FakeConversation();
        FamilyFlow.offer(c, amma(3, true, 0), 3);
        assertTrue(c.answer("send her a message"));
        assertTrue(c.last, c.last.startsWith("Here's a message for Amma: \"Hi Amma"));
        assertNull(env.sentText);
        assertTrue(c.answer("another one"));
        assertTrue(c.last, c.last.contains("Sorry I haven't called"));
        assertTrue(c.answer("yes"));
        assertNotNull(env.sentText);
        assertTrue(env.sentText.contains("Sorry I haven't called"));
        assertEquals(MessagingApps.App.WHATSAPP, env.sentApp);
        assertTrue(env.messaged);
    }

    @Test
    public void laterAndNoSendNothing() {
        FakeEnv env = new FakeEnv();
        FamilyFlow.env = env;
        FakeConversation c = new FakeConversation();
        FamilyFlow.offer(c, amma(3, true, 0), 3);
        assertTrue(c.answer("later"));
        assertEquals("Okay, I'll remind you again tomorrow.", c.last);
        assertNull(env.called);
        assertNull(env.sentText);

        FamilyFlow.offer(c, amma(3, true, 0), 3);
        assertTrue(c.answer("stop reminding me about her"));
        assertTrue(env.removed);
    }

    @Test
    public void declinedDraftIsNotSent() {
        FakeEnv env = new FakeEnv();
        FamilyFlow.env = env;
        FakeConversation c = new FakeConversation();
        FamilyFlow.offer(c, amma(3, true, 0), 3);
        assertTrue(c.answer("message"));
        assertTrue(c.answer("no"));
        assertNull(env.sentText);
        assertEquals("Okay, I won't send it.", c.last);
    }

    @Test
    public void pickAmongContacts() {
        List<String> names = Arrays.asList("Ravi Kumar", "Ravi Shankar");
        assertEquals(1, FamilyFeature.pick("shankar", names));
        assertEquals(0, FamilyFeature.pick("the first one", names));
        assertEquals(-1, FamilyFeature.pick("ravi", names));
    }

    private static final class FakeEnv implements FamilyFlow.Env {
        String called;
        String sentText;
        MessagingApps.App sentApp;
        boolean messaged;
        boolean removed;

        @Override
        public List<MessagingApps.App> apps(Context context) {
            return Collections.singletonList(MessagingApps.App.WHATSAPP);
        }

        @Override
        public void send(Conversation c, MessagingApps.App app, Contact contact, String text) {
            sentApp = app;
            sentText = text;
        }

        @Override
        public void call(Conversation c, String name, String number) {
            called = number;
        }

        @Override
        public void messaged(Context context, CheckInRule rule) {
            messaged = true;
        }

        @Override
        public void remove(Context context, CheckInRule rule) {
            removed = true;
        }
    }

    static final class FakeConversation implements Conversation {
        String last;
        Reply pending;

        boolean answer(String text) {
            Reply r = pending;
            pending = null;
            return r.handle(text);
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { last = text; }
        @Override public void say(String text, boolean keepConversation, Runnable after) { last = text; }
        @Override public void progress(String text, Runnable afterSpoken) { last = text; }
        @Override public void ask(String question, Reply handler) { last = question; pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { last = message; }
        @Override public String original() { return null; }
        @Override public boolean isYes(String reply) { return reply.matches("(?i)(yes|yeah|ok|okay|sure)( .*)?"); }
        @Override public boolean isNo(String reply) { return reply.matches("(?i)(no|nope|cancel)( .*)?"); }
    }
}
