package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.billdue.DueBill;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The one bills answer (bills merge, batch 17): same shape for every general phrase, periods, totals, paid notes, locked phone. */
public class BillsAnswerTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);

    private static PendingBill bill(String type, String biller, double amount, LocalDate due, boolean recharge) {
        return new PendingBill(type, biller, "", amount, due, PendingBill.Source.SMS, recharge, false, 0, null, null);
    }

    private static final List<PendingBill> ALL = Arrays.asList(
            bill(BillTypes.GAS, "Indane", 905, TODAY.minusDays(2), false),
            bill(BillTypes.ELECTRICITY, "TNEB", 1240, TODAY.plusDays(1), false),
            bill(BillTypes.MOBILE, "Airtel", 299, TODAY.plusDays(4), true),
            bill(BillTypes.CARD, "HDFC credit card", 4000, TODAY.plusDays(10), false),
            bill(BillTypes.WATER, "Metro water", 300, TODAY.plusDays(40), false));

    private static String say(String phrase, boolean locked) {
        BillCardsIntent i = BillCardsIntent.parse(phrase);
        return BillsAnswer.compose(BillsAnswer.select(ALL, i, TODAY), ALL, null, i, TODAY, locked, false);
    }

    @Test
    public void everyGeneralPhraseGetsTheSameAnswer() {
        String first = say("any pending bills", false);
        for (String s : new String[]{"any bills due", "my bills", "pay my bills", "what bills are pending", "do i have any bills to pay",
                "upcoming bills", "bills to pay", "what do i have to pay", "bill due dates"}) {
            assertEquals(s, first, say(s, false));
        }
        assertTrue(first, first.startsWith("You have 5 pending bills, 6,744 rupees in all. "));
        assertTrue(first, first.contains("Indane gas bill 905 rupees due 30 November, overdue"));
        assertTrue(first, first.contains("tomorrow"));
        assertTrue(first, first.endsWith("2 more on the cards."));
    }

    @Test
    public void weekPhrasesShareTheWeekAnswer() {
        String week = say("any bills due this week", false);
        assertEquals(week, say("what bills are due this week", false));
        assertEquals(week, say("what do i need to pay this week", false));
        // Overdue gas, electricity tomorrow, recharge in 4 days; not the card on the 12th.
        assertTrue(week, week.startsWith("You have 3 bills due this week, 2,444 rupees in all. "));
        assertFalse(week, week.contains("HDFC"));
    }

    @Test
    public void emptyPeriodNamesTheNextOne() {
        List<PendingBill> later = Collections.singletonList(bill(BillTypes.WATER, "Metro water", 300, TODAY.plusDays(40), false));
        BillCardsIntent i = BillCardsIntent.parse("any bills due this week");
        String s = BillsAnswer.compose(BillsAnswer.select(later, i, TODAY), later, null, i, TODAY, false, false);
        assertTrue(s, s.startsWith("I don't see any bills due this week. The next one is Metro water water bill 300 rupees due 11 January."));
        assertEquals("I don't see any pending bills.", BillsAnswer.compose(Collections.<PendingBill>emptyList(),
                Collections.<PendingBill>emptyList(), null, BillCardsIntent.all(), TODAY, false, false));
    }

    @Test
    public void nextWeekLeavesOutOverdue() {
        String s = say("what bills are due next week", false);
        assertTrue(s, s.startsWith("You have 1 bill due next week. "));
        assertTrue(s, s.contains("HDFC credit card 4,000 rupees due 12 December"));
    }

    @Test
    public void typeFilter() {
        String s = say("any pending electricity bills", false);
        assertTrue(s, s.startsWith("You have 1 pending bill. "));
        assertTrue(s, s.contains("TNEB"));
    }

    @Test
    public void lockedPhoneSpeaksNoMoneyOrNames() {
        for (String p : new String[]{"any pending bills", "any bills due this week", "my bills"}) {
            String s = say(p, true);
            assertFalse(s, s.matches(".*\\d,\\d{3}.*") || s.contains("rupees") || s.contains("TNEB") || s.contains("Indane"));
            assertTrue(s, s.contains("Unlock your phone"));
        }
        List<PendingBill> later = Collections.singletonList(bill(BillTypes.WATER, "Metro water", 300, TODAY.plusDays(40), false));
        BillCardsIntent i = BillCardsIntent.parse("any bills due this week");
        String s = BillsAnswer.compose(BillsAnswer.select(later, i, TODAY), later, null, i, TODAY, true, false);
        assertFalse(s, s.contains("Metro") || s.contains("300"));
    }

    @Test
    public void paidBillsAreMentioned() {
        List<DueBill> paid = Collections.singletonList(new DueBill("electricity", "electricity", 1240, TODAY.plusDays(3), 0, "TNEB", true));
        BillCardsIntent i = BillCardsIntent.parse("any bills due this week");
        String s = BillsAnswer.compose(BillsAnswer.select(ALL, i, TODAY), ALL, paid, i, TODAY, false, false);
        assertTrue(s, s.endsWith(" Your electricity bill looks paid already."));
        assertFalse(BillsAnswer.compose(BillsAnswer.select(ALL, i, TODAY), ALL, paid, i, TODAY, true, false).contains("paid already"));
        BillCardsIntent next = BillCardsIntent.parse("bills next month");
        assertEquals("", BillsAnswer.paidNote(paid, next, TODAY, false));
    }

    @Test
    public void tamilHasNoEnglishLeftovers() {
        BillCardsIntent i = BillCardsIntent.parse("any bills due this week");
        String s = BillsAnswer.compose(BillsAnswer.select(ALL, i, TODAY), ALL, null, i, TODAY, false, true);
        assertTrue(s, s.startsWith("இந்த வாரம் 3 பில் கட்ட வேண்டும், மொத்தம் 2,444 ரூபாய்."));
        assertFalse(s, s.contains("bills due") || s.contains("in all"));
    }
}
