package com.example.voiceassistant.features.companion.dues;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.subscriptions.Services;
import com.example.voiceassistant.features.subscriptions.Subscription;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The dues report: buckets (week edges with a fixed clock), wording, balances. Pure JVM. */
public class DuesReportTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    /** A Friday: this week ends Sunday 15 Nov, next week ends Sunday 22 Nov. */
    private static final LocalDate FRI = LocalDate.of(2026, 11, 13);
    private static final long NOW = FRI.atTime(10, 0).atZone(ZONE).toInstant().toEpochMilli();

    private static long millis(LocalDate d) {
        return d.atStartOfDay(ZONE).toInstant().toEpochMilli();
    }

    private static DuesReport.Line line(String what, double rupees, LocalDate due, String bucket) {
        return new DuesReport.Line(what, Math.round(rupees * 100), millis(due), bucket, "bill SMS");
    }

    private static DueBill bill(String kind, double amount, LocalDate due, boolean paid) {
        return new DueBill(kind, kind, amount, due, millis(due) - 86_400_000L, "ELECTRIC", paid);
    }

    // ------------------------------------------------------------------ buckets

    @Test
    public void weekEdgesFallInTheRightBucket() {
        LocalDate today = FRI;
        LocalDate sunday = LocalDate.of(2026, 11, 15), monday = LocalDate.of(2026, 11, 16);
        LocalDate nextSunday = LocalDate.of(2026, 11, 22), nextMonday = LocalDate.of(2026, 11, 23);
        LocalDate endThis = sunday, endNext = nextSunday;
        assertEquals(DuesCore.OVERDUE, DuesCore.bucket(LocalDate.of(2026, 11, 12), today, endThis, endNext));
        assertEquals(DuesCore.THIS_WEEK, DuesCore.bucket(today, today, endThis, endNext));
        assertEquals(DuesCore.THIS_WEEK, DuesCore.bucket(sunday, today, endThis, endNext));
        assertEquals(DuesCore.NEXT_WEEK, DuesCore.bucket(monday, today, endThis, endNext));
        assertEquals(DuesCore.NEXT_WEEK, DuesCore.bucket(nextSunday, today, endThis, endNext));
        assertEquals(DuesCore.LATER, DuesCore.bucket(nextMonday, today, endThis, endNext));
    }

    @Test
    public void sundayItselfIsThisWeekAndMondayStartsNextWeek() {
        LocalDate sunday = LocalDate.of(2026, 11, 15);
        List<DuesReport.Line> lines = DuesCore.lines(
                Arrays.asList(bill("electricity", 900, sunday, false), bill("electricity", 800, sunday.plusDays(1), false)),
                Collections.<CardBill>emptyList(), Collections.<Subscription>emptyList(), sunday, ZONE);
        assertEquals(2, lines.size());
        assertEquals(DuesCore.THIS_WEEK, lines.get(0).bucket);
        assertEquals(DuesCore.NEXT_WEEK, lines.get(1).bucket);
    }

    @Test
    public void billsAreBucketedAndPaidOnesLeftOut() {
        List<DueBill> bills = Arrays.asList(
                bill("electricity", 1000, LocalDate.of(2026, 11, 18), false), // next week
                bill("electricity", 700, LocalDate.of(2026, 11, 10), false),  // overdue, 3 days late
                bill("electricity", 500, LocalDate.of(2026, 11, 13), false),  // today: this week
                bill("electricity", 300, LocalDate.of(2026, 11, 20), true),   // paid: not listed
                bill("electricity", 400, LocalDate.of(2026, 12, 20), false)); // later
        List<DuesReport.Line> lines = DuesCore.lines(bills, Collections.<CardBill>emptyList(),
                Collections.<Subscription>emptyList(), FRI, ZONE);
        assertEquals(4, lines.size());
        assertEquals(DuesCore.OVERDUE, lines.get(0).bucket);
        assertEquals(DuesCore.THIS_WEEK, lines.get(1).bucket);
        assertEquals(DuesCore.NEXT_WEEK, lines.get(2).bucket);
        assertEquals(DuesCore.LATER, lines.get(3).bucket);
        assertEquals(70000L, lines.get(0).amountPaise);
        assertEquals("bill SMS", lines.get(0).source);
    }

    @Test
    public void cardStatementAndAutoDebitAreIncluded() {
        CardBill card = new CardBill("HDFC", "1234", 2000, 200, LocalDate.of(2026, 11, 19), millis(FRI), false);
        Subscription netflix = new Subscription("Netflix", Services.Kind.SUBSCRIPTION, 649,
                Subscription.Cadence.MONTHLY, 30, LocalDate.of(2026, 10, 14), LocalDate.of(2026, 11, 14), 3, false);
        List<DuesReport.Line> lines = DuesCore.lines(Collections.<DueBill>emptyList(), Arrays.asList(card),
                Arrays.asList(netflix), FRI, ZONE);
        assertEquals(2, lines.size());
        boolean sawCard = false, sawAuto = false;
        for (DuesReport.Line l : lines) {
            if (l.source.equals("card statement SMS") && l.bucket.equals(DuesCore.NEXT_WEEK) && l.amountPaise == 200000L) sawCard = true;
            if (l.source.equals("auto-debit") && l.bucket.equals(DuesCore.THIS_WEEK) && l.amountPaise == 64900L) sawAuto = true;
        }
        assertTrue(sawCard);
        assertTrue(sawAuto);
    }

    @Test
    public void nothingKnownGivesNoLines() {
        assertTrue(DuesCore.lines(Collections.<DueBill>emptyList(), Collections.<CardBill>emptyList(),
                Collections.<Subscription>emptyList(), FRI, ZONE).isEmpty());
    }

    // ------------------------------------------------------------------ wording

    @Test
    public void speechMatchesTheExampleShape() {
        List<DuesReport.Line> lines = Arrays.asList(
                line("credit card bill", 2000, LocalDate.of(2026, 11, 15), DuesCore.THIS_WEEK),
                line("electricity bill", 1000, LocalDate.of(2026, 11, 18), DuesCore.NEXT_WEEK));
        List<DuesCore.Balance> balances = Collections.singletonList(
                new DuesCore.Balance("HDFC account ending 1 2 3 4", 15400, NOW - 86_400_000L, false));
        String text = DuesText.speak(lines, balances, FRI, ZONE, NOW);
        assertEquals("This week: credit card bill 2,000 rupees due Sunday. "
                + "Next week: electricity bill 1,000 rupees due 18 Nov. "
                + "Your accounts show about 15,400 rupees. "
                + "So after paying this week's bills you'd have about 13,400 rupees.", text);
    }

    @Test
    public void oldBalanceUnknownAccountAndNoAmountAreSaidHonestly() {
        List<DuesReport.Line> lines = Collections.singletonList(
                new DuesReport.Line("water bill", 0, millis(LocalDate.of(2026, 11, 10)), DuesCore.OVERDUE, "bill SMS"));
        List<DuesCore.Balance> balances = Arrays.asList(
                new DuesCore.Balance("SBI account ending 5 6 7 8", 5000, NOW - 10 * 86_400_000L, false),
                new DuesCore.Balance("Paytm wallet", Double.NaN, 0, false));
        String text = DuesText.speak(lines, balances, FRI, ZONE, NOW);
        assertTrue(text, text.startsWith("Overdue: water bill (no amount in the message) was due 10 Nov. "));
        assertTrue(text, text.contains("Your accounts show about 5,000 rupees. "));
        assertTrue(text, text.contains("The oldest of those is from an SMS on 3 Nov."));
        assertTrue(text, text.contains("1 account has no clear balance, so it is left out."));
        assertTrue(text, text.contains("So after paying the overdue and this week's bills you'd have about 5,000 rupees."));
        assertTrue(text, text.endsWith("Some of those bills have no amount in the message, so check them."));
    }

    @Test
    public void shortfallIsSpokenAsShort() {
        List<DuesReport.Line> lines = Collections.singletonList(line("credit card bill", 2000, FRI, DuesCore.THIS_WEEK));
        List<DuesCore.Balance> balances = Collections.singletonList(new DuesCore.Balance("SBI account", 1500, NOW, false));
        String text = DuesText.speak(lines, balances, FRI, ZONE, NOW);
        assertTrue(text, text.contains("paying this week's bills would leave you about 500 rupees short."));
        assertTrue(text, text.contains("This week: credit card bill 2,000 rupees due today."));
    }

    @Test
    public void unknownBalanceIsNotAddedUp() {
        List<DuesCore.Balance> balances = Collections.singletonList(new DuesCore.Balance("HDFC account", Double.NaN, 0, false));
        String text = DuesText.speak(Collections.<DuesReport.Line>emptyList(), balances, FRI, ZONE, NOW);
        assertEquals("I don't see any bill due this week. I don't see any bill due next week. "
                + "I can't add up your balances, none of them is clear enough.", text);
        assertEquals(0.0, DuesCore.knownTotal(balances), 0.0);
    }

    @Test
    public void flaggedBalanceIsShownButLeftOut() {
        List<DuesCore.Balance> balances = Arrays.asList(
                new DuesCore.Balance("HDFC account", -300, NOW, true),
                new DuesCore.Balance("ICICI account", 8000, NOW, false));
        assertEquals(8000.0, DuesCore.knownTotal(balances), 0.0);
        String text = DuesText.speak(Collections.<DuesReport.Line>emptyList(), balances, FRI, ZONE, NOW);
        assertTrue(text, text.contains("Your accounts show about 8,000 rupees. "));
        assertTrue(text, text.contains("1 account has no clear balance"));
    }

    @Test
    public void emptyEverythingSaysNothing() {
        assertEquals("", DuesText.speak(Collections.<DuesReport.Line>emptyList(),
                Collections.<DuesCore.Balance>emptyList(), FRI, ZONE, NOW));
    }

    @Test
    public void moreThanFourItemsEndWithAndMore() {
        List<DuesReport.Line> lines = new ArrayList<>();
        for (int i = 0; i < 6; i++) lines.add(line("bill " + i, 100 * (i + 1), FRI, DuesCore.THIS_WEEK));
        String text = DuesText.speak(lines, Collections.<DuesCore.Balance>emptyList(), FRI, ZONE, NOW);
        assertTrue(text, text.startsWith("This week: bill 0 100 rupees due today; bill 1 200 rupees due today; "));
        assertTrue(text, text.contains("bill 3 400 rupees due today; and 2 more."));
        assertFalse(text.contains("bill 4 "));
    }

    @Test
    public void laterOnlyIsCountedNotRead() {
        List<DuesReport.Line> lines = Collections.singletonList(line("insurance premium", 5000, LocalDate.of(2026, 12, 20), DuesCore.LATER));
        String text = DuesText.speak(lines, Collections.<DuesCore.Balance>emptyList(), FRI, ZONE, NOW);
        assertEquals("I don't see any bill due this week. I don't see any bill due next week. Later: 1 bill. "
                + "I can't see a bank balance in your messages.", text);
    }
}
