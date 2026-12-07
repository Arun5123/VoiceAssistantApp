package com.example.voiceassistant.features.splitbill;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The split conversation with a scripted user: shares, ledger, requests sent only after yes. */
public class SplitFlowTest {
    static final class Env implements SplitFlow.Env {
        List<SplitLedger.Entry> ledger = new ArrayList<>();
        String upi = "";
        final List<String> sent = new ArrayList<>();

        @Override public List<SplitLedger.Entry> ledger() { return new ArrayList<>(ledger); }
        @Override public void saveLedger(List<SplitLedger.Entry> entries) { ledger = new ArrayList<>(entries); }
        @Override public String ownerUpi() { return upi; }
        @Override public void saveOwnerUpi(String vpa) { upi = vpa; }
        @Override public String channel() { return "WhatsApp"; }
        @Override public void send(Conversation c, String person, String text, Runnable next) {
            sent.add(person + ": " + text);
            next.run();
        }
        @Override public long now() { return 1000; }
    }

    final Env env = new Env();
    final FakeConversation c = new FakeConversation(null);

    @Test
    public void splitNotesAndSendsEachOnlyAfterYes() {
        SplitFlow.split(c, SplitParser.parse("split 2400 for dinner between ravi priya and me"), env);
        assertEquals("Ravi and Priya owe you 800 rupees each for dinner; your share is 800 rupees. I've noted it. "
                + "Shall I send them a payment request on WhatsApp?", c.last());
        assertEquals(2, env.ledger.size());
        assertTrue(env.sent.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals("What's your UPI ID, so I can add it? Say it like: arun at okaxis. Or say skip.", c.last());
        assertTrue(c.user("arun at okaxis"));
        assertEquals("arun@okaxis", env.upi);
        assertEquals("For Ravi: \"Hi Ravi, your share for dinner is ₹800. UPI: arun@okaxis. Thanks!\" Send it on WhatsApp?", c.last());
        assertTrue(env.sent.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals(Arrays.asList("Ravi: Hi Ravi, your share for dinner is ₹800. UPI: arun@okaxis. Thanks!"), env.sent);
        assertTrue(c.last().startsWith("For Priya:"));
        assertTrue(c.user("no"));
        assertEquals(1, env.sent.size());
        assertTrue(c.last().startsWith("All done."));
    }

    @Test
    public void noSendsNothing() {
        env.upi = "arun@okaxis";
        SplitFlow.split(c, SplitParser.parse("split 1500 dinner i paid ravi had extra 300"), env);
        assertEquals("Ravi owes you 900 rupees for dinner; your share is 600 rupees. I've noted it. "
                + "Shall I send Ravi a payment request on WhatsApp?", c.last());
        assertTrue(c.user("no"));
        assertTrue(env.sent.isEmpty());
        assertEquals(1, env.ledger.size());
        assertEquals(900, env.ledger.get(0).amount, 0.001);
    }

    @Test
    public void asksForMissingAmountAndPeople() {
        SplitFlow.split(c, SplitParser.parse("split the bill"), env);
        assertEquals("How much was it in total?", c.last());
        assertFalse(c.user("hmm"));
    }

    @Test
    public void asksForAmountThenPeople() {
        SplitFlow.split(c, SplitParser.parse("split the bill"), env);
        assertTrue(c.user("1800"));
        assertEquals("Who's sharing it? Say the names, like Ravi, Priya and me.", c.last());
        assertTrue(c.user("Ravi, Priya and me"));
        assertTrue(c.last(), c.last().startsWith("Ravi and Priya owe you 600 rupees each; your share is 600 rupees."));
    }

    @Test
    public void someoneElsePaidMeansIOwe() {
        SplitFlow.split(c, SplitParser.parse("split 1200 for the cab between ravi and me ravi paid"), env);
        assertEquals("You owe Ravi 600 rupees for cab. I've noted it. When you're ready, say \"pay Ravi 600\".", c.last());
        assertFalse(c.waiting());
        assertEquals(-600, SplitLedger.balance(env.ledger, "ravi"), 0.001);
    }

    @Test
    public void whoOwesMeAndPaidBack() {
        env.ledger.add(new SplitLedger.Entry("Ravi", 800, "dinner", 1));
        env.ledger.add(new SplitLedger.Entry("Priya", 500, "trip", 2));
        env.ledger.add(new SplitLedger.Entry("Kumar", -400, "cab", 3));
        SplitFlow.owed(c, env);
        assertEquals("Ravi owes you 800 rupees and Priya 500 rupees, 1,300 rupees in all. You owe Kumar 400 rupees.", c.last());
        SplitFlow.owedBy(c, env, "Ravi");
        assertEquals("Ravi owes you 800 rupees, for dinner.", c.last());
        SplitFlow.settled(c, env, "ravi", 500, false);
        assertEquals("Noted 500 rupees from Ravi. Ravi still owes you 300 rupees.", c.last());
        SplitFlow.settled(c, env, "ravi", Double.NaN, false);
        assertEquals("Great, Ravi is all square now.", c.last());
        assertEquals(0, SplitLedger.balance(env.ledger, "ravi"), 0.001);
        SplitFlow.settled(c, env, "Kumar", Double.NaN, true);
        assertEquals("Done, you and Kumar are all square.", c.last());
        SplitFlow.settled(c, env, "Suresh", Double.NaN, false);
        assertEquals("In my notes Suresh didn't owe you anything.", c.last());
        SplitFlow.owed(c, env);
        assertEquals("Priya owes you 500 rupees.", c.last());
    }

    @Test
    public void ledgerStorageRoundTrip() {
        List<SplitLedger.Entry> e = Arrays.asList(new SplitLedger.Entry("Ravi Kumar", 800, "dinner\tout", 5),
                new SplitLedger.Entry("Priya", -250.5, "", 6));
        List<SplitLedger.Entry> back = SplitLedger.decode(SplitLedger.encode(e));
        assertEquals(2, back.size());
        assertEquals("Ravi Kumar", back.get(0).who);
        assertEquals("dinner out", back.get(0).label);
        assertEquals(-250.5, back.get(1).amount, 0.001);
        assertTrue(SplitLedger.same("ravi", "Ravi Kumar"));
        assertFalse(SplitLedger.same("ravi", "Ravindra"));
        assertFalse(SplitLedger.same("ravi kumar", "ravi shankar"));
    }

    @Test
    public void draftsAndVpa() {
        assertEquals("Hi Ravi, your share of the bill is ₹1,250.", SplitText.draft("Ravi Kumar", 1250, "", "", false).replace(" Thanks!", ""));
        assertEquals("arun.k@ybl", SplitFlow.spokenVpa("arun dot k at ybl"));
        assertEquals("arun@okaxis", SplitFlow.spokenVpa("my upi id is arun@okaxis"));
        assertNull(SplitFlow.spokenVpa("skip"));
    }

    @Test
    public void intents() {
        assertEquals(SplitIntent.Type.SPLIT, SplitIntent.parse("split 2400 between ravi priya and me", null).type);
        assertEquals(SplitIntent.Type.OWED, SplitIntent.parse("who owes me money", null).type);
        assertEquals(SplitIntent.Type.OWED, SplitIntent.parse("does anyone owe me money", null).type);
        assertEquals(SplitIntent.Type.OWED, SplitIntent.parse("do i owe anyone", null).type);
        SplitIntent by = SplitIntent.parse("how much does ravi owe me", null);
        assertEquals(SplitIntent.Type.OWED_BY, by.type);
        assertEquals("Ravi", by.who);
        SplitIntent back = SplitIntent.parse("ravi paid me back", null);
        assertEquals(SplitIntent.Type.SETTLED, back.type);
        assertTrue(Double.isNaN(back.amount));
        SplitIntent part = SplitIntent.parse("ravi paid me back 500", null);
        assertEquals(500, part.amount, 0.001);
        assertEquals(500, SplitIntent.parse("ravi paid me 500 back", null).amount, 0.001);
        assertEquals(SplitIntent.Type.I_SETTLED, SplitIntent.parse("i paid kumar back", null).type);
        assertEquals(SplitIntent.Type.SETTLED, SplitIntent.parse("clear ravi's dues", null).type);
        assertNull(SplitIntent.parse("split screen", null));
        assertNull(SplitIntent.parse("how much do i owe on my credit card", null));
        assertNull(SplitIntent.parse("ravi paid 500 for petrol", null));
        assertNull(SplitIntent.parse("pay ravi 500", null));
        assertNull(SplitIntent.parse("i paid the electricity bill", null));
        assertNull(SplitIntent.parse("he paid me back", null));
    }
}
