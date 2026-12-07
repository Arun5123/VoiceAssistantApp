package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.Test;

/** Test doubles shared by the meds tests (the feature kit compiles only *Test.java files), and a check of them. */
public class MedsFakesTest {

    @Test
    public void fakesBehave() {
        TestConversation c = new TestConversation();
        assertTrue(c.isYes("yes please"));
        assertTrue(c.isNo("not yet"));
        MemoryRepo r = new MemoryRepo();
        r.save(r.load());
        assertEquals(1, r.saves);
        assertEquals(20261028, MedsTime.dayKey(Clock.wed(0, 1)));
    }

    /** A scripted user for the meds conversation tests (same behaviour as assist.FakeConversation). */
    static final class TestConversation implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure",
                "confirm", "go ahead", "do it");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "cancel", "don't", "dont", "stop", "not yet", "later");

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

        @Override
        public void say(String text, boolean keepConversation, Runnable after) {
            said.add(text);
            if (after != null) after.run();
        }

        @Override
        public void progress(String text, Runnable afterSpoken) {
            said.add(text);
            if (afterSpoken != null) afterSpoken.run();
        }

        @Override
        public void ask(String question, Reply handler) {
            said.add(question);
            pending = handler;
        }

        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }

    /** In-memory repo: keeps the book and records which alarms would be booked or cancelled. */
    static final class MemoryRepo implements MedsRepo {
        MedsBook book = new MedsBook();
        final List<Integer> booked = new ArrayList<>();
        final List<Integer> cancelled = new ArrayList<>();
        final List<Integer> settled = new ArrayList<>();
        int saves;

        @Override public MedsBook load() { return book; }
        @Override public void save(MedsBook b) { book = b; saves++; }
        @Override public void booked(Dose d) { booked.add(d.id); }
        @Override public void cancelled(Dose d) { cancelled.add(d.id); }
        @Override public void settled(Dose d) { settled.add(d.id); }
    }

    /** Fixed local times for the tests. */
    static final class Clock {
        private Clock() {}

        /** Wednesday 28 Oct 2026 at hour:minute, local time. */
        static long wed(int hour, int minute) {
            return at(2026, 10, 28, hour, minute);
        }

        static long at(int y, int month, int d, int hour, int minute) {
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(y, month - 1, d, hour, minute, 0);
            return c.getTimeInMillis();
        }
    }
}
