package com.example.voiceassistant.features.expenses;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.example.voiceassistant.features.money.Period;

import org.junit.Test;

/** Which spending and card-bill questions are ours. */
public class ExpenseIntentTest {
    private static ExpenseIntent ok(String c, ExpenseIntent.Type type) {
        ExpenseIntent i = ExpenseIntent.parse(c);
        assertNotNull(c, i);
        assertEquals(c, type, i.type);
        return i;
    }

    @Test
    public void totals() {
        assertEquals(Period.Kind.THIS_MONTH, ok("how much did i spend this month", ExpenseIntent.Type.TOTAL).period.kind);
        assertEquals(Period.Kind.THIS_MONTH, ok("how much did i really spend this month", ExpenseIntent.Type.TOTAL).period.kind);
        assertEquals(Period.Kind.LAST_WEEK, ok("how much did i spend last week", ExpenseIntent.Type.TOTAL).period.kind);
        assertEquals(Period.Kind.THIS_MONTH, ok("how much have i spent", ExpenseIntent.Type.TOTAL).period.kind);
    }

    @Test
    public void categoryAndPayeeFilters() {
        assertEquals(SpendCategories.FOOD, ok("how much did i spend on food", ExpenseIntent.Type.TOTAL).filter.category);
        assertEquals(SpendCategories.FUEL, ok("how much did i spend on petrol last month", ExpenseIntent.Type.TOTAL).filter.category);
        assertEquals("swiggy", ok("how much did i spend at swiggy", ExpenseIntent.Type.TOTAL).filter.term);
        assertEquals(SpendCategories.GROCERIES, ok("what are my grocery expenses this month", ExpenseIntent.Type.TOTAL).filter.category);
    }

    @Test
    public void whereAndBiggest() {
        ok("where did my money go", ExpenseIntent.Type.WHERE);
        ok("where did all my money go last month", ExpenseIntent.Type.WHERE);
        ok("my biggest expenses this month", ExpenseIntent.Type.BIGGEST);
        ok("spending summary", ExpenseIntent.Type.TOTAL);
    }

    @Test
    public void unusual() {
        ok("any unusual spending", ExpenseIntent.Type.UNUSUAL);
        ok("am i overspending", ExpenseIntent.Type.UNUSUAL);
    }

    @Test
    public void cardBills() {
        assertEquals("", ok("how much is my credit card bill", ExpenseIntent.Type.CARD).card);
        assertEquals("hdfc", ok("when is my hdfc card bill due", ExpenseIntent.Type.CARD).card);
        ok("did i pay my credit card bill", ExpenseIntent.Type.CARD);
        assertEquals("hdfc", ok("i paid my hdfc card bill", ExpenseIntent.Type.CARD_PAID).card);
        ok("mark my credit card bill paid", ExpenseIntent.Type.CARD_PAID);
        assertEquals("4321", ok("what is the minimum due on credit card 4321", ExpenseIntent.Type.CARD).card);
    }

    @Test
    public void alerts() {
        ok("stop spending alerts", ExpenseIntent.Type.ALERTS_OFF);
        ok("turn on card bill reminders", ExpenseIntent.Type.ALERTS_ON);
    }

    @Test
    public void notOurs() {
        assertNull(ExpenseIntent.parse("i spent 200 on tea"));
        assertNull(ExpenseIntent.parse("remind me to pay my credit card bill tomorrow"));
        assertNull(ExpenseIntent.parse("block my credit card"));
        assertNull(ExpenseIntent.parse("what's the weather"));
        assertNull(ExpenseIntent.parse("set a budget of 5000 for food"));
        assertNull(ExpenseIntent.parse(""));
    }
}
