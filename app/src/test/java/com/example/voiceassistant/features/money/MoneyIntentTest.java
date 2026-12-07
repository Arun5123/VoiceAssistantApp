package com.example.voiceassistant.features.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class MoneyIntentTest {
    private static MoneyIntent parse(String s) {
        return MoneyIntent.parse(s);
    }

    private static void expense(String cmd, double amount, String category, String note) {
        MoneyIntent i = parse(cmd);
        assertNotNull(cmd, i);
        assertEquals(cmd, MoneyIntent.Type.ADD_EXPENSE, i.type);
        assertEquals(cmd, amount, i.amount, 0.001);
        assertEquals(cmd, category, i.category);
        if (note != null) assertEquals(cmd, note, i.note);
    }

    private static void income(String cmd, double amount, String note) {
        MoneyIntent i = parse(cmd);
        assertNotNull(cmd, i);
        assertEquals(cmd, MoneyIntent.Type.ADD_INCOME, i.type);
        assertEquals(cmd, amount, i.amount, 0.001);
        assertEquals(cmd, note, i.note);
    }

    private static MoneyIntent query(String cmd, MoneyIntent.Type type) {
        MoneyIntent i = parse(cmd);
        assertNotNull(cmd, i);
        assertEquals(cmd, type, i.type);
        return i;
    }

    @Test
    public void expenses() {
        expense("i spent 250 rupees on lunch", 250, Categories.FOOD, "lunch");
        expense("add expense 1200 for petrol", 1200, Categories.TRAVEL, "petrol");
        expense("paid 500 for the electricity bill", 500, Categories.BILLS, "electricity bill");
        expense("spent two thousand on shopping", 2000, Categories.SHOPPING, "shopping");
        expense("i bought vegetables for 300", 300, Categories.GROCERIES, "vegetables");
        expense("paid 800 for the hotel bill", 800, Categories.FOOD, "hotel bill");
        expense("paid 600 for doctor appointment", 600, Categories.HEALTH, null);
        expense("spent 450 on movie tickets", 450, Categories.ENTERTAINMENT, null);
        expense("paid 15000 rent", 15000, Categories.BILLS, "rent");
        expense("i paid 500 to ravi", 500, Categories.OTHER, "to ravi");
        expense("spent 5000", 5000, Categories.OTHER, "");
        expense("can you add expense 300 for school fees", 300, Categories.EDUCATION, "school fees");
        expense("paid 349 for netflix", 349, Categories.ENTERTAINMENT, "netflix");
        expense("paid 1100 for gas cylinder", 1100, Categories.BILLS, "gas cylinder");
    }

    @Test
    public void expenseYesterday() {
        MoneyIntent i = parse("i spent 200 on dinner yesterday");
        assertEquals(MoneyIntent.Type.ADD_EXPENSE, i.type);
        assertEquals(1, i.daysAgo);
        assertEquals("dinner", i.note);
    }

    @Test
    public void expenseWithoutAmountAsks() {
        MoneyIntent i = parse("i paid the electricity bill");
        assertEquals(MoneyIntent.Type.NEED_AMOUNT, i.type);
        assertEquals("electricity bill", i.note);
        assertEquals(Categories.BILLS, i.category);
        assertNull(parse("how much should i spend on a laptop"));
    }

    @Test
    public void incomes() {
        income("got 5000 salary", 5000, "salary");
        income("received 2000 from ravi", 2000, "from ravi");
        income("add income 10000", 10000, "");
        income("i got 500 rupees cashback", 500, "cashback");
        income("ravi paid me 300", 300, "ravi");
        income("salary of 45000 credited", 45000, "salary");
    }

    @Test
    public void queries() {
        MoneyIntent t = query("how much did i spend today", MoneyIntent.Type.TOTAL);
        assertEquals(Period.Kind.TODAY, t.period.kind);
        assertEquals(true, t.filter.isNone());
        t = query("how much did i spend on food this month", MoneyIntent.Type.TOTAL);
        assertEquals(Categories.FOOD, t.filter.category);
        assertEquals(Period.Kind.THIS_MONTH, t.period.kind);
        t = query("how much have i spent on petrol last month", MoneyIntent.Type.TOTAL);
        assertEquals("petrol", t.filter.term);
        assertEquals(Period.Kind.LAST_MONTH, t.period.kind);
        assertEquals(Period.Kind.YESTERDAY, query("how much did i spend yesterday", MoneyIntent.Type.TOTAL).period.kind);
        assertEquals(Period.Kind.THIS_WEEK, query("how much did i spend this week", MoneyIntent.Type.TOTAL).period.kind);
        assertNull(query("how much did i spend", MoneyIntent.Type.TOTAL).period);
        assertEquals(Categories.FOOD, query("what are my food expenses this month", MoneyIntent.Type.TOTAL).filter.category);
        query("show my expenses", MoneyIntent.Type.LIST);
        query("expenses", MoneyIntent.Type.LIST);
        query("biggest expense this month", MoneyIntent.Type.BIGGEST);
        query("what's my balance", MoneyIntent.Type.BALANCE);
        assertEquals(Period.Kind.THIS_WEEK, query("show my expenses this week", MoneyIntent.Type.LIST).period.kind);
        query("what's my biggest expense this month", MoneyIntent.Type.BIGGEST);
        query("whats my biggest expense this month", MoneyIntent.Type.BIGGEST);
        query("my balance this month", MoneyIntent.Type.BALANCE);
        query("how much did i earn this month", MoneyIntent.Type.INCOME_TOTAL);
        query("where did i spend the most this month", MoneyIntent.Type.BY_CATEGORY);
        assertEquals(Period.Kind.MONTH, query("how much did i spend in october", MoneyIntent.Type.TOTAL).period.kind);
    }

    @Test
    public void deleteAndBudget() {
        MoneyIntent d = query("delete the last expense", MoneyIntent.Type.DELETE_LAST);
        assertEquals(Boolean.FALSE, d.incomeScope);
        assertEquals(Boolean.TRUE, query("remove the last income", MoneyIntent.Type.DELETE_LAST).incomeScope);
        assertNull(query("undo the last entry", MoneyIntent.Type.DELETE_LAST).incomeScope);
        query("clear all my expenses", MoneyIntent.Type.CLEAR_ALL);
        assertEquals(20000, query("set my monthly budget to 20000", MoneyIntent.Type.SET_BUDGET).amount, 0.001);
        assertEquals(15000, query("my budget is 15000", MoneyIntent.Type.SET_BUDGET).amount, 0.001);
        assertEquals(25000, query("set budget to twenty five thousand", MoneyIntent.Type.SET_BUDGET).amount, 0.001);
        query("what's my budget", MoneyIntent.Type.BUDGET_STATUS);
        query("how much budget is left", MoneyIntent.Type.BUDGET_STATUS);
        query("how much more can i spend this month", MoneyIntent.Type.BUDGET_STATUS);
        query("remove my budget", MoneyIntent.Type.CLEAR_BUDGET);
    }

    @Test
    public void notOurs() {
        assertNull(parse("how much is 50 euros in rupees"));
        assertNull(parse("convert 100 dollars to rupees"));
        assertNull(parse("what is 250 times 4"));
        assertNull(parse("spent 2 hours on homework"));
        assertNull(parse("i received 3 messages from ravi"));
        assertNull(parse("remind me to pay 500 rent tomorrow"));
        assertNull(parse("note down i spent 200 on lunch"));
        assertNull(parse("what's my bank balance"));
        assertNull(parse("send money to ravi"));
        assertNull(parse("call ravi"));
        assertNull(parse("what is the weather today"));
        assertNull(parse("how much does an iphone cost"));
        assertNull(parse("set alarm for 6"));
        assertNull(parse("i spent 50 dollars on a book"));
        assertNull(parse("play the song five hundred miles"));
        assertNull(parse("how to balance a bicycle"));
        assertNull(parse("what is the total government spending in india"));
        assertNull(parse("what is the union budget"));
        assertNull(parse("how to write an expense report"));
        assertNull(parse("what is the total income tax"));
        assertNull(parse("what is the biggest expense for a wedding"));
    }

    @Test
    public void tamilFallbackWithoutTranslation() {
        MoneyIntent i = parse("சாப்பாடு 250 ரூபாய் செலவு");
        assertNotNull(i);
        assertEquals(MoneyIntent.Type.ADD_EXPENSE, i.type);
        assertEquals(Categories.FOOD, i.category);
    }

    @Test
    public void countsBeforeNounsAreNotPrices() {
        expense("i bought 2 shirts for 900", 900, Categories.SHOPPING, "2 shirts");
        expense("bought 2 coffees for 60 rupees", 60, Categories.FOOD, "2 coffees");
        expense("i paid 20 for 2 coffees", 20, Categories.FOOD, "2 coffees");
        assertNull(parse("i bought 3 shirts"));
        assertNull(parse("i spent 2 hours"));
        MoneyIntent q = parse("my expenses for the last 3 days");
        assertNotNull(q);
        assertEquals(MoneyIntent.Type.TOTAL, q.type);
    }
}
