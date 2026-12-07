package com.example.voiceassistant.features.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public class LedgerTest {
    private static final TimeZone IST = TimeZone.getTimeZone("Asia/Kolkata");

    private static long at(int y, int m, int d, int h) {
        Calendar c = Calendar.getInstance(IST);
        c.clear();
        c.set(y, m - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    // Friday 30 October 2026, 18:00 IST.
    private static final long NOW = at(2026, 10, 30, 18);

    private List<Entry> sample() {
        List<Entry> l = new ArrayList<>();
        l.add(new Entry(1, 250, false, Categories.FOOD, "lunch", at(2026, 10, 30, 13)));
        l.add(new Entry(2, 1200, false, Categories.TRAVEL, "petrol", at(2026, 10, 29, 9)));
        l.add(new Entry(3, 12000, false, Categories.BILLS, "rent", at(2026, 10, 1, 10)));
        l.add(new Entry(4, 50000, true, Categories.INCOME, "salary", at(2026, 10, 1, 9)));
        l.add(new Entry(5, 900, false, Categories.FOOD, "dinner", at(2026, 9, 20, 20)));
        l.add(new Entry(6, 300, false, Categories.TRAVEL, "auto", at(2026, 10, 26, 8)));
        return l;
    }

    private double total(Period.Kind kind, Ledger.Filter f) {
        long[] r = Period.of(kind).range(NOW, IST);
        return Ledger.sum(Ledger.select(sample(), false, r[0], r[1], f));
    }

    @Test
    public void periods() {
        assertEquals(250, total(Period.Kind.TODAY, Ledger.Filter.NONE), 0.001);
        assertEquals(1200, total(Period.Kind.YESTERDAY, Ledger.Filter.NONE), 0.001);
        // Week starts Monday 26 October.
        assertEquals(1750, total(Period.Kind.THIS_WEEK, Ledger.Filter.NONE), 0.001);
        assertEquals(13750, total(Period.Kind.THIS_MONTH, Ledger.Filter.NONE), 0.001);
        assertEquals(900, total(Period.Kind.LAST_MONTH, Ledger.Filter.NONE), 0.001);
        long[] oct = new Period(Period.Kind.MONTH, 9).range(NOW, IST);
        assertEquals(at(2026, 10, 1, 0), oct[0]);
        assertEquals(at(2026, 11, 1, 0), oct[1]);
        long[] dec = new Period(Period.Kind.MONTH, 11).range(NOW, IST);
        assertEquals(at(2025, 12, 1, 0), dec[0]);
        long[] lastWeek = Period.of(Period.Kind.LAST_WEEK).range(NOW, IST);
        assertEquals(at(2026, 10, 19, 0), lastWeek[0]);
        assertEquals(at(2026, 10, 26, 0), lastWeek[1]);
    }

    @Test
    public void filters() {
        assertEquals(250, total(Period.Kind.THIS_MONTH, new Ledger.Filter(Categories.FOOD, null)), 0.001);
        assertEquals(1500, total(Period.Kind.THIS_MONTH, new Ledger.Filter(Categories.TRAVEL, null)), 0.001);
        assertEquals(1200, total(Period.Kind.THIS_MONTH, new Ledger.Filter(null, "petrol")), 0.001);
    }

    @Test
    public void biggestAndCategories() {
        long[] r = Period.of(Period.Kind.THIS_MONTH).range(NOW, IST);
        List<Entry> month = Ledger.select(sample(), false, r[0], r[1], Ledger.Filter.NONE);
        assertEquals(3, Ledger.biggest(month).id);
        Iterator<Map.Entry<String, Double>> it = Ledger.byCategory(month).entrySet().iterator();
        assertEquals(Categories.BILLS, it.next().getKey());
        Map.Entry<String, Double> second = it.next();
        assertEquals(Categories.TRAVEL, second.getKey());
        assertEquals(1500, second.getValue(), 0.001);
        assertNull(Ledger.biggest(new ArrayList<>()));
        assertEquals(50000, Ledger.sum(Ledger.select(sample(), true, r[0], r[1], null)), 0.001);
    }

    @Test
    public void lastAndRemove() {
        assertEquals(6, Ledger.last(sample(), null).id);
        assertEquals(4, Ledger.last(sample(), true).id);
        assertEquals(5, Ledger.without(sample(), 6).size());
        assertEquals(1, Ledger.newest(sample(), 2).get(0).id);
    }

    @Test
    public void budgetAlerts() {
        assertEquals(0, BudgetAlert.level(20000, 10000, 0));
        assertEquals(80, BudgetAlert.level(20000, 16000, 0));
        assertEquals(0, BudgetAlert.level(20000, 17000, 80));
        assertEquals(100, BudgetAlert.level(20000, 20500, 80));
        assertEquals(100, BudgetAlert.level(20000, 20500, 0));
        assertEquals(0, BudgetAlert.level(20000, 25000, 100));
        assertEquals(0, BudgetAlert.level(0, 25000, 0));
        assertEquals(85, BudgetAlert.percent(20000, 17000));
    }

    @Test
    public void labels() {
        assertEquals("today", Period.dayLabel(at(2026, 10, 30, 9), NOW, IST, false));
        assertEquals("yesterday", Period.dayLabel(at(2026, 10, 29, 9), NOW, IST, false));
        assertEquals("on 1 October", Period.dayLabel(at(2026, 10, 1, 9), NOW, IST, false));
        assertEquals("2026-10", Period.monthKey(NOW, IST));
        assertEquals("in October", new Period(Period.Kind.MONTH, 9).label(false));
        assertEquals("on food", Period.strip("on food this month"));
        assertEquals("on petrol", Period.strip("on petrol in the last 7 days"));
    }

    @Test
    public void categories() {
        assertEquals(Categories.FOOD, Categories.of("swiggy order"));
        assertEquals(Categories.TRAVEL, Categories.of("uber"));
        assertEquals(Categories.GROCERIES, Categories.of("milk"));
        assertEquals(Categories.BILLS, Categories.of("eb bill"));
        assertEquals(Categories.BILLS, Categories.of("water bill"));
        assertEquals(Categories.HEALTH, Categories.of("pharmacy"));
        assertEquals(Categories.SHOPPING, Categories.of("flipkart"));
        assertEquals(Categories.OTHER, Categories.of("ravi"));
        assertEquals(Categories.TRAVEL, Categories.fromName("fuel"));
        assertNull(Categories.fromName("petrol"));
    }
}
