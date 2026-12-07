package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/** What the spending answers sound like. */
public class ExpenseTextTest {
    static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    static long at(int day, int hour) {
        return LocalDate.of(2026, 11, day).atTime(hour, 0).atZone(IST).toInstant().toEpochMilli();
    }

    static final List<Txn> TXNS = Arrays.asList(
            new Txn(Txn.Kind.DEBIT, 6200, "Swiggy", SpendCategories.FOOD, "HDFC", at(2, 13)),
            new Txn(Txn.Kind.DEBIT, 5100, "Amazon", SpendCategories.SHOPPING, "HDFC", at(3, 13)),
            new Txn(Txn.Kind.DEBIT, 3000, "Bharat Petroleum", SpendCategories.FUEL, "ICICI", at(4, 9)),
            new Txn(Txn.Kind.DEBIT, 12000, "Ravi Kumar", SpendCategories.TRANSFERS, "SBI", at(9, 9)),
            new Txn(Txn.Kind.REFUND, 500, "Amazon", SpendCategories.SHOPPING, "HDFC", at(5, 9)));

    static Spending.Summary summary(Spending.Filter f) {
        return Spending.summarise(TXNS, at(1, 0), at(11, 0), f);
    }

    @Test
    public void total() {
        assertEquals("This month you've spent 25,800 rupees across 4 payments. Most of it went on transfers 12,000, "
                + "food 6,200 and shopping 4,600. That's after 500 rupees of refunds.",
                ExpenseText.total(summary(Spending.Filter.NONE), "this month", Spending.Filter.NONE, false));
    }

    @Test
    public void totalOnCategory() {
        Spending.Filter f = new Spending.Filter(SpendCategories.FUEL, null);
        assertEquals("This month you spent 3,000 rupees on fuel, in 1 payment.",
                ExpenseText.total(summary(f), "this month", f, false));
    }

    @Test
    public void nothingFound() {
        Spending.Filter f = new Spending.Filter(SpendCategories.TRAVEL, null);
        assertEquals("I don't see any spending on travel this month in your bank messages.",
                ExpenseText.total(summary(f), "this month", f, false));
    }

    @Test
    public void where() {
        String s = ExpenseText.where(summary(Spending.Filter.NONE), "this month", "Ravi Kumar", false);
        assertTrue(s, s.startsWith("This month you spent 25,800 rupees. The biggest share: transfers 12,000 (47%)"));
        assertTrue(s, s.endsWith("You spent the most with Ravi Kumar."));
    }

    @Test
    public void biggest() {
        assertEquals("Your biggest payments this month: 12,000 rupees to Ravi Kumar yesterday, 6,200 rupees at Swiggy "
                + "on 2 November and 5,100 rupees at Amazon on 3 November.",
                ExpenseText.biggest(summary(Spending.Filter.NONE), "this month", TODAY, IST, false));
    }

    @Test
    public void tamilCardLine() {
        CardBill b = new CardBill("HDFC", "4321", 18240, 912, LocalDate.of(2026, 11, 11), 0, false);
        assertEquals("உங்கள் HDFC கிரெடிட் கார்டு பில் 18,240 ரூபாய் நாளை கட்ட வேண்டும். குறைந்தபட்சம் 912 ரூபாய்.",
                ExpenseText.cardLine(b, TODAY, false, true));
    }

    @Test
    public void overdueCard() {
        CardBill b = new CardBill("HDFC", "4321", 18240, 0, LocalDate.of(2026, 11, 8), 0, false);
        assertEquals("Your HDFC card ending 4321 bill of 18,240 rupees was due on 8 November, and I don't see a payment yet.",
                ExpenseText.cardLine(b, TODAY, true, false));
    }
}
