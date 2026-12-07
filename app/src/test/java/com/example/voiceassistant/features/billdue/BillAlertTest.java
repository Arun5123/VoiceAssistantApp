package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** The evening heads-up and the morning reminder, with a scripted user. */
public class BillAlertTest {
    /** A scripted user (no Android): records what Jarvis says and passes the next line to the pending question. */
    static final class Talk implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "please",
                "go ahead", "do it", "remind me");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "not yet", "stop");
        final List<String> said = new ArrayList<>();
        final List<Boolean> kept = new ArrayList<>();
        private Reply pending;

        boolean user(String text) {
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text);
        }

        String last() {
            return said.isEmpty() ? "" : said.get(said.size() - 1);
        }

        boolean waiting() {
            return pending != null;
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); kept.add(true); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); kept.add(keep); if (after != null) after.run(); }
        @Override public void progress(String text, Runnable afterSpoken) { said.add(text); if (afterSpoken != null) afterSpoken.run(); }
        @Override public void ask(String question, Reply handler) { said.add(question); kept.add(true); pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return ""; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }

    /** Records what the flows asked the phone to do. */
    static final class Recorder implements BillAlert.Actions {
        final List<String> reminders = new ArrayList<>();
        final List<String> paid = new ArrayList<>();

        @Override
        public void remind(List<DueBill> bills, LocalDateTime at) {
            for (DueBill b : bills) reminders.add(b.key() + "@" + at);
        }

        @Override
        public void markPaid(List<DueBill> bills) {
            for (DueBill b : bills) paid.add(b.key());
        }
    }

    static final LocalDate TODAY = LocalDate.of(2026, 11, 4);

    static DueBill bill(String kind, double amount, LocalDate due) {
        return new DueBill(kind, kind, amount, due, 0, "VM-X", false);
    }

    @Test
    public void eveningHeadsUpAndRemindTomorrowMorning() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.evening(c, Collections.singletonList(bill("electricity", 1240, TODAY.plusDays(1))), TODAY, a);
        assertEquals("Heads up: your electricity bill of 1,240 rupees is due tomorrow. Shall I remind you again tomorrow morning?", c.last());
        assertTrue(c.user("yes please"));
        assertEquals(Collections.singletonList("electricity|2026-11-05@2026-11-05T09:00"), a.reminders);
        assertEquals("Okay, I'll remind you tomorrow at 9 in the morning.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void eveningNoMeansNoReminder() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.evening(c, Collections.singletonList(bill("electricity", 1240, TODAY.plusDays(1))), TODAY, a);
        assertTrue(c.user("no thanks"));
        assertTrue(a.reminders.isEmpty());
        assertEquals("Okay, I won't remind you again.", c.last());
    }

    @Test
    public void eveningAlreadyPaid() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.evening(c, Collections.singletonList(bill("electricity", 1240, TODAY.plusDays(1))), TODAY, a);
        assertTrue(c.user("I already paid it"));
        assertEquals(Collections.singletonList("electricity|2026-11-05"), a.paid);
        assertTrue(a.reminders.isEmpty());
    }

    @Test
    public void eveningUnrelatedReplyRunsAsACommand() {
        Talk c = new Talk();
        BillAlert.evening(c, Collections.singletonList(bill("electricity", 1240, TODAY.plusDays(1))), TODAY, new Recorder());
        assertFalse(c.user("what's the weather"));
    }

    @Test
    public void eveningDueTodayAsksIfPaid() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.evening(c, Collections.singletonList(bill("credit card", 12400, TODAY)), TODAY, a);
        assertEquals("Heads up: your credit card bill of 12,400 rupees is due today. Have you paid it already?", c.last());
        assertTrue(c.user("not yet"));
        assertEquals("Okay, please pay it tonight to avoid a late fee.", c.last());
        assertTrue(a.paid.isEmpty());
    }

    @Test
    public void eveningTwoBillsInOneSentence() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.evening(c, Arrays.asList(bill("credit card", 12400, TODAY), bill("electricity", 0, TODAY.plusDays(1))), TODAY, a);
        assertEquals("Heads up: your credit card bill of 12,400 rupees is due today, and your electricity bill is due tomorrow."
                + " Shall I remind you again tomorrow morning?", c.last());
        assertTrue(c.user("sure"));
        assertEquals("only the bill due tomorrow", Collections.singletonList("electricity|2026-11-05@2026-11-05T09:00"), a.reminders);
    }

    @Test
    public void morningReminderPaid() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.reminder(c, Collections.singletonList(bill("electricity", 1240, TODAY)), TODAY.atTime(9, 0), "Arun", a);
        assertEquals("Good morning, Arun! A reminder: your electricity bill of 1,240 rupees is due today. Have you paid it?", c.last());
        assertTrue(c.user("yes done"));
        assertEquals(Collections.singletonList("electricity|2026-11-04"), a.paid);
        assertEquals("Great, that's one less thing to worry about.", c.last());
    }

    @Test
    public void morningReminderNotYetThenRemindInTwoHours() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.reminder(c, Collections.singletonList(bill("electricity", 1240, TODAY)), TODAY.atTime(9, 0), "", a);
        assertTrue(c.last().startsWith("Good morning! A reminder"));
        assertTrue(c.user("not yet"));
        assertEquals("Okay. Shall I remind you again in two hours?", c.last());
        assertTrue(c.user("yes"));
        assertEquals(Collections.singletonList("electricity|2026-11-04@2026-11-04T11:00"), a.reminders);
        assertEquals("Okay, I'll remind you again in two hours.", c.last());
    }

    @Test
    public void morningReminderLaterInTheEveningDoesNotPushPastNine() {
        Talk c = new Talk();
        Recorder a = new Recorder();
        BillAlert.reminder(c, Collections.singletonList(bill("gas", 900, TODAY)), TODAY.atTime(20, 0), "", a);
        assertTrue(c.last().startsWith("Hi! A reminder"));
        assertTrue(c.user("later"));
        assertTrue(a.reminders.isEmpty());
        assertTrue(c.last().startsWith("It's getting late"));
    }

    @Test
    public void paidAnswersAreReadCarefully() {
        Talk c = new Talk();
        assertTrue(BillAlert.saysPaid(c, "i paid it"));
        assertTrue(BillAlert.saysPaid(c, "already paid"));
        assertFalse(BillAlert.saysPaid(c, "i haven't paid it"));
        assertFalse(BillAlert.saysPaid(c, "not paid yet"));
        assertFalse(BillAlert.saysPaid(c, "no"));
    }
}
