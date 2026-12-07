package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Card bill answers, "mark it paid" and the 3-day / 1-day reminders, with a scripted user. */
public class CardFlowsTest {
    /** A scripted user: records what Jarvis says and passes the next line to the pending question. */
    static final class Talk implements Conversation {
        private static final Pattern YES = TextMatcher.keywords("yes", "yeah", "yep", "ok", "okay", "sure", "done");
        private static final Pattern NO = TextMatcher.keywords("no", "nope", "not yet", "cancel");
        final List<String> said = new ArrayList<>();
        private Reply pending;

        boolean user(String text) {
            Reply p = pending;
            pending = null;
            boolean handled = p != null && p.handle(text);
            if (p != null && !handled && pending == null) pending = p;
            return handled;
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
        @Override public void progress(String text, Runnable afterSpoken) { said.add(text); if (afterSpoken != null) afterSpoken.run(); }
        @Override public void ask(String question, Reply handler) { said.add(question); pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return ""; }
        @Override public boolean isYes(String reply) { return !TextMatcher.contains(reply, NO) && TextMatcher.contains(reply, YES); }
        @Override public boolean isNo(String reply) { return TextMatcher.contains(reply, NO); }
    }

    static final LocalDate TODAY = LocalDate.of(2026, 11, 10); // a Tuesday

    static CardBill hdfc() {
        return new CardBill("HDFC", "4321", 18240, 912, LocalDate.of(2026, 11, 13), 0, false);
    }

    static CardBill icici() {
        return new CardBill("ICICI", "9876", 7450.5, 372, LocalDate.of(2026, 11, 20), 0, false);
    }

    final List<String> paid = new ArrayList<>();
    final CardFlows.Actions actions = b -> paid.add(b.key());

    @Test
    public void answerAsksIfPaidAndMarksIt() {
        Talk t = new Talk();
        CardFlows.answer(t, "hdfc", Arrays.asList(hdfc(), icici()), TODAY, actions);
        assertEquals("Your HDFC card bill of 18,240 rupees is due on Friday. The minimum due is 912 rupees. "
                + "Have you paid it already?", t.last());
        assertTrue(t.user("yes I paid it"));
        assertEquals(Collections.singletonList("hdfc|4321|2026-11-13"), paid);
        assertEquals("Great, I've marked it paid.", t.last());
    }

    @Test
    public void notYetGetsGentleNudge() {
        Talk t = new Talk();
        CardFlows.answer(t, "", Collections.singletonList(hdfc()), TODAY, actions);
        assertTrue(t.user("not yet"));
        assertTrue(paid.isEmpty());
        assertEquals("Okay, I'll remind you again the day before.", t.last());
    }

    @Test
    public void unrelatedReplyIsNotTaken() {
        Talk t = new Talk();
        CardFlows.answer(t, "", Collections.singletonList(hdfc()), TODAY, actions);
        assertFalse(t.user("what's the weather"));
        assertTrue(paid.isEmpty());
    }

    @Test
    public void severalOpenBillsListed() {
        Talk t = new Talk();
        CardFlows.answer(t, "", Arrays.asList(hdfc(), icici()), TODAY, actions);
        String s = t.last();
        assertTrue(s, s.contains("HDFC card bill of 18,240 rupees is due on Friday"));
        assertTrue(s, s.contains("ICICI card bill of 7,451 rupees is due on 20 November"));
        assertFalse(t.waiting());
    }

    @Test
    public void noBills() {
        Talk t = new Talk();
        CardFlows.answer(t, "", Collections.emptyList(), TODAY, actions);
        assertTrue(t.last().startsWith("I couldn't find a credit card statement"));
    }

    @Test
    public void alreadyPaidBill() {
        Talk t = new Talk();
        CardFlows.answer(t, "hdfc", Collections.singletonList(hdfc().asPaid()), TODAY, actions);
        assertEquals("Your HDFC card bill of 18,240 rupees (due on Friday) is already paid.", t.last());
    }

    @Test
    public void markPaidNamedCard() {
        Talk t = new Talk();
        CardFlows.markPaid(t, "icici", Arrays.asList(hdfc(), icici()), TODAY, actions);
        assertEquals(Collections.singletonList("icici|9876|2026-11-20"), paid);
        assertTrue(t.last().startsWith("Done, I've marked your ICICI card bill"));
    }

    @Test
    public void markPaidAsksWhichCard() {
        Talk t = new Talk();
        CardFlows.markPaid(t, "", Arrays.asList(hdfc(), icici()), TODAY, actions);
        assertEquals("Which card did you pay: HDFC or ICICI?", t.last());
        assertFalse(t.user("play some music"));
        assertTrue(t.user("the HDFC one"));
        assertEquals(Collections.singletonList("hdfc|4321|2026-11-13"), paid);
    }

    @Test
    public void markPaidOnlyOneOpen() {
        Talk t = new Talk();
        CardFlows.markPaid(t, "", Collections.singletonList(hdfc()), TODAY, actions);
        assertEquals(1, paid.size());
    }

    @Test
    public void remindersOneCardAtATime() {
        Talk t = new Talk();
        LocalDate today = LocalDate.of(2026, 11, 12);
        CardBill other = new CardBill("Axis", "7788", 5600, 280, LocalDate.of(2026, 11, 15), 0, false);
        List<CardBills.Reminder> rs = CardBills.reminders(Arrays.asList(hdfc(), other), today, Collections.emptySet());
        assertEquals(2, rs.size());
        CardFlows.remind(t, rs, today, false, actions);
        assertEquals("Heads up: Your HDFC card bill of 18,240 rupees is due tomorrow. The minimum due is 912 rupees. "
                + "Have you paid it already?", t.last());
        assertTrue(t.user("no"));
        assertTrue(t.last(), t.last().startsWith("Heads up: Your Axis card bill of 5,600 rupees is due on Sunday"));
        assertTrue(t.user("mark it paid"));
        assertEquals(Collections.singletonList("axis|7788|2026-11-15"), paid);
    }

    @Test
    public void ackOnlyIsNotPaid() {
        Talk t = new Talk();
        assertFalse(CardFlows.saysPaid(t, "okay"));
        assertTrue(CardFlows.saysNotYet(t, "okay"));
        assertTrue(CardFlows.saysPaid(t, "yes"));
        assertFalse(CardFlows.saysPaid(t, "I haven't paid it"));
    }
}
