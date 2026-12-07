package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The phrases billcards owns (every general bills phrase since the batch 17 merge) and the narrow ones it leaves to specialists. Pure JVM. */
public class BillCardsIntentTest {
    private static void list(String s) {
        BillCardsIntent i = BillCardsIntent.parse(s);
        assertNotNull(s, i);
        assertEquals(s, BillCardsIntent.Type.LIST, i.type);
    }

    @Test
    public void listPhrases() {
        list("any pending bills");
        list("do i have any pending bills");
        list("what bills are pending");
        list("which bills are unpaid");
        list("do i have any bills to pay");
        list("show my pending bills");
        list("show my unpaid bills");
        list("bills to pay");
        list("what are my outstanding bills");
        list("show bill cards");
    }

    @Test
    public void namedTypeFilters() {
        assertEquals(BillTypes.ELECTRICITY, BillCardsIntent.parse("any pending electricity bills").only);
        assertEquals("", BillCardsIntent.parse("any pending bills").only);
    }

    @Test
    public void rechargePhrases() {
        for (String s : new String[]{"when is my recharge due", "is my recharge due", "any recharge due", "when do i need to recharge",
                "when should i recharge", "recharge due"}) {
            BillCardsIntent i = BillCardsIntent.parse(s);
            assertNotNull(s, i);
            assertEquals(s, BillCardsIntent.Type.RECHARGE, i.type);
        }
    }

    @Test
    public void mergedGeneralPhrases() {
        // Bills merge (batch 17): what billdue, billplan and the SMS feature used to answer in their own ways.
        for (String s : new String[]{"any bills due", "my bills", "pay my bills", "upcoming bills", "show my bills", "list my bills",
                "tell me my bills", "what are my bills", "how much are my bills", "do i have any bills", "what bills do i have",
                "bill due dates", "any bill payments due", "any dues", "what do i have to pay", "what bills are coming up",
                "any bills due this week", "what bills are due this week", "what do i need to pay this week", "any bills due tomorrow",
                "what bills are due next week", "what bills are due this month", "any pending bills this week", "bills due this month",
                "bills next month", "any bills due in the next 10 days", "when is my bill due"}) {
            list(s);
        }
    }

    private static BillCardsIntent.Period period(String s) {
        return BillCardsIntent.parse(s).period;
    }

    @Test
    public void periods() {
        assertEquals(BillCardsIntent.Period.ALL, period("any pending bills"));
        assertEquals(BillCardsIntent.Period.ALL, period("my bills"));
        assertEquals(BillCardsIntent.Period.WEEK, period("any bills due this week"));
        assertEquals(BillCardsIntent.Period.WEEK, period("what do i need to pay this week"));
        assertEquals(BillCardsIntent.Period.SOON, period("any bills due tomorrow"));
        assertEquals(BillCardsIntent.Period.NEXT_WEEK, period("what bills are due next week"));
        assertEquals(BillCardsIntent.Period.MONTH, period("what bills are due this month"));
        assertEquals(BillCardsIntent.Period.NEXT_MONTH, period("bills next month"));
        assertEquals(BillCardsIntent.Period.TWO_WEEKS, period("any bills due in the next two weeks"));
        BillCardsIntent d = BillCardsIntent.parse("any bills due in the next 10 days");
        assertEquals(BillCardsIntent.Period.DAYS, d.period);
        assertEquals(10, d.days);
    }

    @Test
    public void leftToOtherFeatures() {
        for (String s : new String[]{
                // billplan: plans, afford, pay order, salary
                "plan my bills this month", "can i afford my bills", "which bill should i pay first", "my salary comes on the 1st",
                "bill planner", "organise my bills",
                // billdue: one named bill's date, alerts
                "when is my electricity bill due", "when is my emi due", "what's my electricity bill due date",
                "how many days until my credit card bill is due", "is my electricity bill due tomorrow", "stop bill alerts",
                // billcheck / expenses
                "did i pay the electricity bill", "how much did i spend on bills", "when is my credit card bill due",
                // plan feature: validity and balance
                "when does my recharge expire", "what is my plan validity", "my recharge balance",
                // others: sms bank messages, reminders, the past, one bill to pay, splitting, scanning
                "bank messages", "remind me to pay my bills tomorrow", "set a reminder to pay my bills", "what bills did i pay last month", "recharge my phone",
                "add a pending bill", "pay electricity bill", "split the bills", "scan my bills", "explain this bill"}) {
            assertNull(s, BillCardsIntent.parse(s));
        }
    }

    @Test
    public void reminderToPayTheBillsIsOursWithTheOffer() {
        // P22: the lead is taken off and the answer offers billdue's morning reminder; a time keeps the built-in reminder.
        BillCardsIntent i = BillCardsIntent.parse("remind me to pay the pending bills");
        assertNotNull(i);
        assertTrue(i.remind);
        assertEquals(BillCardsIntent.Period.ALL, i.period);
        assertTrue(BillCardsIntent.parse("remind me to pay my bills").remind);
        assertFalse(BillCardsIntent.parse("any pending bills").remind);
        assertNull(BillCardsIntent.parse("remind me to pay my bills tomorrow"));
    }

    @Test
    public void markPaidNeedsAnOpenedBill() {
        assertTrue(BillCardsFeature.isMarkPaid("mark it paid"));
        assertTrue(BillCardsFeature.isMarkPaid("mark the bill as paid"));
        assertTrue(BillCardsFeature.isMarkPaid("i paid it"));
        assertFalse(BillCardsFeature.isMarkPaid("mark it paid by tomorrow"));
        BillCardsState.clearLast();
        assertFalse(new BillCardsFeature().matches("mark it paid"));
        BillCardsState.opened(new PendingBill("gas", "Indane Gas", "", 905, null, PendingBill.Source.SMS, false, false, 0, null, null), System.currentTimeMillis());
        assertTrue(new BillCardsFeature().matches("mark it paid"));
        BillCardsState.clearLast();
        assertTrue(new BillCardsFeature().matches("any pending bills"));
    }
}
