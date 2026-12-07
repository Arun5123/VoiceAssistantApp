package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Masking, days left, the spoken summary (no amounts while locked, no leftover placeholder text). Pure JVM. */
public class BillCardTextTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private static PendingBill bill(String type, String biller, String id, double amount, LocalDate due, boolean recharge) {
        return new PendingBill(type, biller, id, amount, due, PendingBill.Source.SMS, recharge, false, 0, null, null);
    }

    @Test
    public void maskingKeepsTheLastFour() {
        assertEquals("••••6789", BillCardText.idText("09-123-456-789", true));
        assertEquals("09-123-456-789", BillCardText.idText("09-123-456-789", false));
        assertEquals("••••", BillCardText.idText("123", true));
        assertEquals("", BillCardText.idText("", true));
    }

    @Test
    public void daysLeft() {
        assertEquals("today", BillCardText.daysLeft(TODAY, TODAY, false));
        assertEquals("tomorrow", BillCardText.daysLeft(TODAY.plusDays(1), TODAY, false));
        assertEquals("in 5 days", BillCardText.daysLeft(TODAY.plusDays(5), TODAY, false));
        assertEquals("1 day overdue", BillCardText.daysLeft(TODAY.minusDays(1), TODAY, false));
        assertEquals("3 days overdue", BillCardText.daysLeft(TODAY.minusDays(3), TODAY, false));
        assertEquals("", BillCardText.daysLeft(null, TODAY, false));
    }

    @Test
    public void clipboardAmountHasNoCommas() {
        assertEquals("1240", BillCardText.clipAmount(1240));
        assertEquals("860.50", BillCardText.clipAmount(860.5));
        assertEquals("", BillCardText.clipAmount(0));
    }

    @Test
    public void summaryReadsAmountsOnlyWhenUnlocked() {
        List<PendingBill> bills = Arrays.asList(
                bill(BillTypes.ELECTRICITY, "TNEB", "09123456789", 1240, TODAY.plusDays(3), false),
                bill(BillTypes.MOBILE, "Airtel", "9876543210", 299, TODAY.plusDays(1), true));
        String open = BillCardText.summary(bills, TODAY, false, false);
        assertTrue(open, open.startsWith("You have 2 pending bills."));
        assertTrue(open, open.contains("1,240 rupees"));
        assertTrue(open, open.contains("tomorrow"));
        String locked = BillCardText.summary(bills, TODAY, true, false);
        assertFalse(locked, locked.contains("1,240") || locked.contains("299") || locked.contains("TNEB"));
        assertTrue(locked, locked.contains("2 pending bills"));
    }

    @Test
    public void longListIsTrimmedAndEmptyIsHonest() {
        PendingBill b = bill(BillTypes.GAS, "Indane Gas", "", 905, TODAY.plusDays(2), false);
        String s = BillCardText.summary(Arrays.asList(b, b, b, b, b), TODAY, false, false);
        assertTrue(s, s.contains("2 more in the pop-up"));
        assertEquals("I don't see any pending bills.", BillCardText.summary(Collections.<PendingBill>emptyList(), TODAY, false, false));
    }

    @Test
    public void noPlaceholderTokensEnglishOrTamil() {
        PendingBill b = bill(BillTypes.CARD, "HDFC credit card", "XXXX4321", 5200, TODAY.minusDays(2), false);
        PendingBill r = bill(BillTypes.DTH, "Tata Play", "1234567890", 450, TODAY.plusDays(4), true);
        for (boolean ta : new boolean[]{false, true}) {
            for (String s : new String[]{BillCardText.summary(Arrays.asList(b, r), TODAY, false, ta), BillCardText.summary(Arrays.asList(b), TODAY, true, ta),
                    BillCardText.rechargeSummary(Arrays.asList(r), TODAY, false, ta), BillCardText.rechargeSummary(Collections.<PendingBill>emptyList(), TODAY, false, ta),
                    BillCardText.openedLine("Paytm", true, ta), BillCardText.openedLine("Paytm", false, ta), BillCardText.title(r, ta), BillCardText.spokenLine(b, TODAY, false, ta)}) {
                assertFalse(s, s.contains("%") || s.contains("{") || s.contains("null") || s.contains("$"));
                assertFalse(s, s.trim().isEmpty());
            }
        }
        assertTrue(BillCardText.spokenLine(b, TODAY, false, false).contains("overdue"));
    }

    @Test
    public void everyTypeHasLabelsAndIcons() {
        for (String t : BillTypes.ALL) {
            assertFalse(t, BillTypes.label(t, false).isEmpty());
            assertFalse(t, BillTypes.label(t, true).isEmpty());
            assertFalse(t, BillTypes.icon(t).isEmpty());
        }
        assertEquals("Mobile recharge", BillTypes.label(BillTypes.MOBILE, true, false));
        assertEquals(BillTypes.OTHER, BillTypes.normalize("hdfcbk"));
    }
}
