package com.example.voiceassistant.features.missed;

import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.at;
import static com.example.voiceassistant.features.missed.MissedFlowTest.Fixtures.daysAgo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** The spoken catch-up and its follow-ups, end to end with a scripted user. Nothing is ever called or run. */
public class MissedFlowTest {
    private final FakeChat c = new FakeChat();
    private final FakeActions phone = new FakeActions();

    private static Report busyDay() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 15)));
        r.notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Amma"));
        r.notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Ravi"));
        r.notes.add(new Report.Note("com.whatsapp", "WhatsApp", "Amma"));
        r.notes.add(new Report.Note("com.google.android.gm", "Gmail", "HDFC Bank"));
        r.reminders.add(new Report.Reminder("pay the bill", at(19, 30)));
        r.reminders.add(new Report.Reminder("tomorrow's thing", at(23, 59) + 3_600_000L));
        r.sms.add(new Report.Sms("VM-TNEBLT", "Your electricity bill of Rs.1,240.00 is due on 01-11-2026.", daysAgo(4)));
        return r;
    }

    @Test
    public void summaryCoversEverythingAndOffersTheCallBack() {
        MissedFlow.start(c, busyDay(), phone);
        String s = c.last();
        assertTrue(s, s.contains("You missed a call from Ravi at 4:15 PM."));
        assertTrue(s, s.contains("You have 4 unread notifications: 3 on WhatsApp from Amma and Ravi and 1 on Gmail from HDFC Bank."));
        assertTrue(s, s.contains("Reminder today: pay the bill at 7:30 PM."));
        assertTrue(s, s.contains("Your Electricity bill of 1,240 rupees is due tomorrow."));
        assertFalse(s, s.contains("tomorrow's thing"));
        assertTrue(s, s.endsWith("Shall I call Ravi back?"));
        assertTrue(c.waiting());
    }

    @Test
    public void yesCallsBackOnlyThen() {
        MissedFlow.start(c, busyDay(), phone);
        assertTrue(phone.calls.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals(List.of("9876543210"), phone.calls);
        assertEquals("Calling Ravi.", c.last());
    }

    @Test
    public void noMovesToReadingWhatsApp() {
        MissedFlow.start(c, busyDay(), phone);
        assertTrue(c.user("no"));
        assertEquals("Okay. Shall I read the WhatsApp messages?", c.last());
        assertTrue(c.user("yes please"));
        assertEquals(List.of("read my whatsapp notifications"), phone.commands);
        assertTrue(phone.calls.isEmpty());
    }

    @Test
    public void secondNoEndsQuietly() {
        MissedFlow.start(c, busyDay(), phone);
        c.user("no");
        assertTrue(c.user("not now"));
        assertEquals("Okay, I'll leave it for now.", c.last());
        assertFalse(c.waiting());
        assertTrue(phone.calls.isEmpty() && phone.commands.isEmpty());
    }

    @Test
    public void namingTheOtherOptionPicksIt() {
        MissedFlow.start(c, busyDay(), phone);
        assertTrue(c.user("read them"));
        assertEquals(List.of("read my whatsapp notifications"), phone.commands);
        assertTrue(phone.calls.isEmpty());
    }

    @Test
    public void callHimBackIsAYes() {
        MissedFlow.start(c, busyDay(), phone);
        assertTrue(c.user("call him back"));
        assertEquals(List.of("9876543210"), phone.calls);
    }

    @Test
    public void aDifferentRequestRunsAsANewCommand() {
        MissedFlow.start(c, busyDay(), phone);
        assertFalse(c.user("call amma"));
        assertFalse(c.user("read my email")); // nothing pending any more, still nothing done
        assertTrue(phone.calls.isEmpty() && phone.commands.isEmpty());

        FakeChat c2 = new FakeChat();
        MissedFlow.start(c2, busyDay(), phone);
        assertFalse(c2.user("what's the weather"));
        assertTrue(phone.calls.isEmpty());
    }

    @Test
    public void onlyNotificationsOffersReading() {
        Report r = Fixtures.report();
        r.notes.add(new Report.Note("com.google.android.gm", "Gmail", "Priya"));
        r.notes.add(new Report.Note("com.google.android.gm", "Gmail", "HDFC Bank"));
        MissedFlow.start(c, r, phone);
        assertEquals("You have 2 unread Gmail messages from Priya and HDFC Bank. Shall I read the Gmail messages?", c.last());
        c.user("ok");
        assertEquals(List.of("read my gmail notifications"), phone.commands);
    }

    @Test
    public void unknownCallerWithOtherAppsOffersReadingFirst() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("", "8012345678", Report.Call.MISSED, at(11, 0)));
        r.calls.add(new Report.Call("", "8012345678", Report.Call.MISSED, at(12, 0)));
        r.notes.add(new Report.Note("in.swiggy.android", "Swiggy", "On the way"));
        r.notes.add(new Report.Note("com.phonepe.app", "PhonePe", "Cashback"));
        MissedFlow.start(c, r, phone);
        String s = c.last();
        assertTrue(s, s.startsWith("You missed 2 calls from an unknown number, the last at 12 PM."));
        assertTrue(s, s.contains("You have 2 unread notifications: 1 on Swiggy and 1 on PhonePe."));
        assertTrue(s, s.endsWith("Shall I read them?"));
        c.user("no");
        assertEquals("Okay. Shall I call that number back?", c.last());
        c.user("yes");
        assertEquals(List.of("8012345678"), phone.calls);
    }

    @Test
    public void remindersAndBillsOnlyNeedNoQuestion() {
        Report r = Fixtures.report();
        r.reminders.add(new Report.Reminder("call the bank", at(18, 30)));
        r.reminders.add(new Report.Reminder("pay the bill", at(20, 0)));
        MissedFlow.start(c, r, phone);
        assertEquals("Still on for today: call the bank at 6:30 PM and pay the bill at 8 PM.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void manyCallersAreCounted() {
        Report r = Fixtures.report();
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(16, 0)));
        r.calls.add(new Report.Call("Ravi", "9876543210", Report.Call.MISSED, at(15, 0)));
        r.calls.add(new Report.Call("Amma", "9444012345", Report.Call.MISSED, at(14, 0)));
        MissedFlow.start(c, r, phone);
        assertEquals("You missed 3 calls: 2 from Ravi and 1 from Amma. Shall I call Ravi back?", c.last());
    }

    @Test
    public void allCaughtUp() {
        MissedFlow.start(c, Fixtures.report(), phone);
        assertEquals("You're all caught up, Arun. No missed calls, unread messages or reminders for today.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void caughtUpSaysWhatItCantSee() {
        Report r = Fixtures.report();
        r.canSeeNotifications = false;
        MissedFlow.start(c, r, phone);
        assertTrue(c.last(), c.last().endsWith("But I can't see everything yet: tap Allow notification reading in Settings so I can see your notifications."));
    }

    @Test
    public void onlyAboutRejectsOtherPeople() {
        Report r = busyDay();
        Summary s = Summary.of(c, r);
        Summary.Offer call = s.offers.get(0);
        assertTrue(MissedFlow.onlyAbout("call ravi back", call));
        assertFalse(MissedFlow.onlyAbout("call amma", call));
        Summary.Offer read = s.offers.get(1);
        assertTrue(MissedFlow.onlyAbout("read the whatsapp messages", read));
        assertFalse(MissedFlow.onlyAbout("read my email", read));
    }

    @Test
    public void timesAndAmounts() {
        Report r = Fixtures.report();
        assertEquals("12 AM", Summary.time(r, at(0, 0)));
        assertEquals("9:05 AM", Summary.time(r, at(9, 5)));
        assertEquals("1,240", Summary.rupees(1240));
        assertEquals("99.50", Summary.rupees(99.5));
    }

    // ------------------------------------------------------------------ test helpers
    // (Nested here: the feature kit compiles only *Test.java files.)

    /** Saturday 31 Oct 2026, 6 PM in Chennai. */
    static final class Fixtures {
        private Fixtures() {}

        static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
        static final long NOW = at(18, 0);

        static long at(int hour, int minute) {
            return LocalDateTime.of(2026, 10, 31, hour, minute).atZone(ZONE).toInstant().toEpochMilli();
        }

        static long daysAgo(int days) {
            return NOW - days * 86_400_000L;
        }

        static Report report() {
            Report r = new Report(NOW, ZONE, "Arun");
            r.canSeeCalls = true;
            r.canSeeNotifications = true;
            r.canSeeSms = true;
            return r;
        }
    }

    /** Records what the flow would do; never calls or runs anything. */
    static final class FakeActions implements MissedFlow.Actions {
        final List<String> commands = new ArrayList<>();
        final List<String> calls = new ArrayList<>();

        @Override
        public void run(Conversation c, String command) {
            commands.add(command);
        }

        @Override
        public void call(Conversation c, String name, String number) {
            calls.add(number);
            c.launchAndEnd(true, "Calling " + (name.isEmpty() ? number : name) + ".");
        }
    }

    /** A scripted user (no Android context): records what Jarvis says and answers pending questions. */
    static final class FakeChat implements Conversation {
        // The same words SpeechProcessor's isYes/isNo use: "please", "right" and "fine" count as yes there.
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "yup", "ya", "yah", "ok", "okay",
                "sure", "confirm", "go ahead", "do it", "do that", "please do", "yes please", "of course", "absolutely",
                "definitely", "certainly", "alright", "all right", "fine", "correct", "right", "proceed", "go on", "carry on",
                "let's go", "lets go", "why not", "sounds good", "perfect", "great", "sure thing", "go for it", "please",
                "ஆம்", "ஆமா", "சரி", "ஓகே", "பண்ணு", "செய்", "கண்டிப்பா", "கண்டிப்பாக", "அனுப்பு", "போடு", "ஆமாம்");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "nah", "cancel", "don't", "dont", "do not",
                "stop", "not now", "not yet", "later", "leave it", "never mind", "nevermind", "not needed", "no need",
                "skip it", "forget it", "வேண்டாம்", "வேணாம்", "இல்லை", "இல்ல", "நிறுத்து", "கேன்சல்", "பிறகு", "அப்புறம்");

        final List<String> said = new ArrayList<>();
        private Reply pending;
        private String original;

        /** The user says {@code text}; false when no question was waiting or the flow passed it on. */
        boolean user(String text) {
            original = text;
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
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void progress(String text, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void ask(String question, Reply handler) { said.add(question); pending = handler; }
        @Override public void launchAndEnd(boolean ok, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }
}
