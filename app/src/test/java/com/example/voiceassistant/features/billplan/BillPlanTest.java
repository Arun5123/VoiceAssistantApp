package com.example.voiceassistant.features.billplan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.billdue.DueBill;
import com.example.voiceassistant.features.billplan.BillPlanIntent.Period;
import com.example.voiceassistant.features.billplan.BillPlanIntent.Type;
import com.example.voiceassistant.features.billplan.BillPlanner.Money;
import com.example.voiceassistant.features.billplan.BillPlanner.Plan;
import com.example.voiceassistant.features.expenses.CardBill;
import com.example.voiceassistant.features.subscriptions.Services;
import com.example.voiceassistant.features.subscriptions.Subscription;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BillPlanTest {
    /** A Friday. */
    private static final LocalDate T = LocalDate.of(2026, 11, 13);
    private static final LocalDate FROM = LocalDate.of(2026, 11, 1), TO = LocalDate.of(2026, 11, 30);

    static String prepare(String spoken) {
        String normalized = TextMatcher.normalize(spoken.replaceAll("(?<=\\d),(?=\\d)", "")).replace(" dot ", ".");
        return QueryRewriter.clean(normalized);
    }

    private static BillPlanIntent parse(String spoken) {
        return BillPlanIntent.parse(prepare(spoken));
    }

    private static DueBill bill(String kind, double amount, int day, boolean paid) {
        return new DueBill(kind, kind, amount, LocalDate.of(2026, 11, day), 0, "sender", paid);
    }

    private static CardBill card(String bank, double total, int day, boolean paid) {
        return new CardBill(bank, "4321", total, total / 20, LocalDate.of(2026, 11, day), 0, paid);
    }

    private static Subscription sub(String name, Services.Kind kind, double amount, LocalDate last, LocalDate next) {
        return new Subscription(name, kind, amount, Subscription.Cadence.MONTHLY, 0, last, next, 6, false);
    }

    private static void has(String text, String... parts) {
        for (String p : parts) assertTrue("missing '" + p + "' in: " + text, text.contains(p));
        assertFalse(text, text.toLowerCase().contains("sir"));
        assertFalse(text, text.contains("NaN"));
    }

    /** Electricity due tomorrow, a card due on the 18th, a paid broadband bill, an overdue water bill, Netflix and a SIP coming. */
    private static Plan sample() {
        List<DueBill> bills = Arrays.asList(bill("electricity", 1240, 14, false), bill("broadband", 999, 5, true),
                bill("water", 300, 10, false), bill("credit card", 12000, 18, false));
        List<CardBill> cards = Arrays.asList(card("HDFC", 12000, 18, false));
        List<Subscription> subs = Arrays.asList(
                sub("Netflix", Services.Kind.SUBSCRIPTION, 649, LocalDate.of(2026, 10, 20), LocalDate.of(2026, 11, 20)),
                sub("Axis MF", Services.Kind.SIP, 5000, LocalDate.of(2026, 11, 5), LocalDate.of(2026, 12, 5)),
                sub("Gym", Services.Kind.SUBSCRIPTION, 1500, LocalDate.of(2026, 10, 28), LocalDate.of(2026, 11, 28)));
        return BillPlanner.build(bills, cards, subs, FROM, TO, T);
    }

    @Test
    public void intents() {
        assertEquals(Type.PLAN, parse("Plan my bills this month").type);
        assertEquals(Period.MONTH, parse("Plan my bills this month").period);
        assertEquals(Period.WEEK, parse("What bills are due this week?").period);
        assertEquals(Type.PLAN, parse("What bills are due this week?").type);
        assertEquals(Period.NEXT_MONTH, parse("what bills do I have next month").period);
        assertEquals(Type.PLAN, parse("bill planner").type);
        assertEquals(Type.PLAN, parse("what do I have to pay this month").type);
        assertEquals(Type.PLAN, parse("schedule my bill payments").type);
        assertEquals(Type.AFFORD, parse("Can I afford my bills?").type);
        assertEquals(Type.AFFORD, parse("what's left after my bills").type);
        assertEquals(Type.AFFORD, parse("do I have enough for my bills this month").type);
        assertEquals(Type.PAY_ORDER, parse("which bill should I pay first").type);
        BillPlanIntent s = parse("My salary comes on the 1st");
        assertEquals(Type.SET_SALARY, s.type);
        assertEquals(1, s.salaryDay);
        assertEquals(0, s.salary, 0);
        s = parse("my salary is 60,000 and comes on the 1st");
        assertEquals(1, s.salaryDay);
        assertEquals(60000, s.salary, 0);
        s = parse("I get paid on the 5th of every month");
        assertEquals(5, s.salaryDay);
        assertEquals(31, parse("my salary is credited on the last day of the month").salaryDay);
        assertEquals(75000, parse("my salary of 75 thousand comes on the 30th").salary, 0);
    }

    @Test
    public void otherBillPhrasesAreLeftAlone() {
        String[] notOurs = {"any bills due this week", "any bills due next week", "is any bill due today", "any bills due", "my bills", "upcoming bills",
                "when is my electricity bill due", "did I pay my electricity bill", "stop bill alerts", "pay my bills", "pay the electricity bill",
                "how much did I spend this month", "how much did I spend on bills this week", "remind me to pay the bill tomorrow",
                "split the bill with Ravi", "my salary is 60000", "got 5000 salary", "when is my credit card bill due", "plan my day",
                "plan a trip to Ooty", "what subscriptions do I have", "can I afford a car", "which movie should I watch first",
                "what do I have to do this week", "schedule a meeting tomorrow at 10 am", "I get paid tomorrow", "bill gates net worth"};
        for (String s : notOurs) {
            BillPlanIntent i = parse(s);
            assertNull("'" + s + "' wrongly taken as " + i, i);
        }
    }

    @Test
    public void planOrdersByDateAndTotalsPaidAndUnpaid() {
        Plan p = sample();
        // broadband (paid 5th), SIP (taken 5th), water (overdue 10th), electricity 14th, HDFC card 18th, Netflix 20th, Gym 28th
        assertEquals(7, p.items.size());
        assertEquals("HDFC credit card", p.items.get(4).name); // the plain "credit card bill" reminder is the same statement
        for (PlanItem i : p.items) assertFalse(i.name, i.name.equals("credit card bill"));
        assertEquals(2, p.paidCount);
        assertEquals(999 + 5000, p.paidTotal, 0.01);
        assertEquals(5, p.unpaidCount);
        assertEquals(300 + 1240 + 12000 + 649 + 1500, p.unpaidTotal, 0.01);
        assertEquals(649 + 1500, p.autoTotal, 0.01);
        assertEquals(p.paidTotal + p.unpaidTotal, p.total, 0.01);
        for (int k = 1; k < p.items.size(); k++) assertFalse(p.items.get(k).due.isBefore(p.items.get(k - 1).due));
    }

    @Test
    public void payOrderIsDueDateThenLateFeeRisk() {
        Plan p = sample();
        List<PlanItem> order = p.payOrder();
        assertEquals(Arrays.asList("water bill", "electricity bill", "HDFC credit card"), names(order)); // auto-debits aren't paid by hand
        // Same due date: the card (interest and a late fee) before the DTH pack.
        Plan same = BillPlanner.build(Arrays.asList(bill("dth", 450, 18, false), bill("electricity", 900, 18, false)),
                Arrays.asList(card("ICICI", 8000, 18, false)), new ArrayList<>(), FROM, TO, T);
        assertEquals(Arrays.asList("ICICI credit card", "electricity bill", "dth bill"), names(same.payOrder()));
    }

    private static List<String> names(List<PlanItem> items) {
        List<String> out = new ArrayList<>();
        for (PlanItem i : items) out.add(i.name);
        return out;
    }

    @Test
    public void heaviestWeekIsTheMondayWeekWithMostLeftToPay() {
        Plan p = sample();
        // Week of 9 Nov: water + electricity = 1,540; week of 16 Nov: card + Netflix = 12,649; week of 23 Nov: gym 1,500.
        assertEquals(LocalDate.of(2026, 11, 16), p.heaviestWeek);
        assertEquals(12649, p.heaviestWeekTotal, 0.01);
    }

    @Test
    public void duplicatesAndWindows() {
        // A mobile bill reminder and the recurring charge found for the same amount three days apart: listed once.
        Plan p = BillPlanner.build(Arrays.asList(bill("mobile", 499, 20, false)), new ArrayList<>(),
                Arrays.asList(sub("Airtel", Services.Kind.RECHARGE, 499, LocalDate.of(2026, 10, 22), LocalDate.of(2026, 11, 22))), FROM, TO, T);
        assertEquals(1, p.items.size());
        assertEquals("mobile bill", p.items.get(0).name);
        // The week view: only the next 7 days, plus what is overdue.
        Plan week = BillPlanner.build(Arrays.asList(bill("electricity", 1240, 14, false), bill("water", 300, 10, false), bill("dth", 450, 25, false)),
                new ArrayList<>(), new ArrayList<>(), T, T.plusDays(6), T);
        assertEquals(Arrays.asList("water bill", "electricity bill"), names(week.items));
        // Next month's view doesn't drag this month's overdue bill along; a paid overdue bill never shows.
        Plan next = BillPlanner.build(Arrays.asList(bill("water", 300, 10, false)), new ArrayList<>(), new ArrayList<>(),
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), T);
        assertTrue(next.items.isEmpty());
        // Bills without a date can't be planned.
        Plan undated = BillPlanner.build(Arrays.asList(new DueBill("gas", "gas", 900, null, 0, "s", false)), new ArrayList<>(), new ArrayList<>(), FROM, TO, T);
        assertTrue(undated.items.isEmpty());
        // EMIs and SIPs keep their kind in the name and their risk.
        PlanItem emi = BillPlanner.item(sub("Bajaj Finance", Services.Kind.EMI, 4200, T.minusDays(20), T.plusDays(10)), false);
        assertEquals("Bajaj Finance EMI", emi.name);
        assertEquals(3, emi.risk);
        assertTrue(emi.auto);
    }

    @Test
    public void spokenPlan() {
        String s = BillPlanText.plan(sample(), Period.MONTH, new Money(60000, 1, 0, 0, 0), T, false);
        has(s, "This month you have 7 payments, about 21,688 rupees in all", "2 are paid already, 5,999 rupees",
                "Still to pay, 13,540 rupees: water bill, 300 rupees, overdue since 10 November; electricity bill, 1,240 rupees, due tomorrow; "
                        + "HDFC credit card, 12,000 rupees, due on Wednesday",
                "Coming out by themselves: Netflix 649 rupees on 20 November and Gym 1,500 rupees on 28 November; keep 2,149 rupees in the account",
                "The heaviest week is the one starting 16 November: 12,649 rupees",
                "Suggested order, by due date and then by what costs most to miss: water bill first, then electricity bill, then HDFC credit card",
                "Against your salary of 60,000 rupees, that leaves about 38,312 rupees for everything else",
                "15,689 rupees of it falls due before your next salary on 1 December");
        String ta = BillPlanText.plan(sample(), Period.MONTH, new Money(60000, 1, 0, 0, 0), T, true);
        has(ta, "இந்த மாதம் 7 கட்டணங்கள்", "21,688 ரூபாய்", "மின்சார பில்", "கட்ட வேண்டிய வரிசை");
        assertFalse(ta, ta.matches(".*\\b(?:rupees|due|tomorrow|overdue|your|bill)\\b.*"));
        has(BillPlanText.plan(BillPlanner.build(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), FROM, TO, T), Period.MONTH, null, T, false),
                "can't see any bill due");
        String week = BillPlanText.plan(BillPlanner.build(Arrays.asList(bill("electricity", 1240, 14, false)), new ArrayList<>(), new ArrayList<>(),
                T, T.plusDays(6), T), Period.WEEK, null, T, false);
        has(week, "In the next 7 days you have 1 payment, about 1,240 rupees in all", "electricity bill, 1,240 rupees, due tomorrow");
        assertFalse(week, week.contains("heaviest") || week.contains("Suggested order"));
    }

    @Test
    public void payFirstAndAfford() {
        has(BillPlanText.payOrder(sample(), T, false), "First, water bill, 300 rupees, overdue since 10 November: it's already overdue",
                "After that: electricity bill, 1,240 rupees, due tomorrow; HDFC credit card");
        Plan cardOnly = BillPlanner.build(new ArrayList<>(), Arrays.asList(card("HDFC", 12000, 18, false)), new ArrayList<>(), FROM, TO, T);
        has(BillPlanText.payOrder(cardOnly, T, false), "paying it late costs interest and a late fee");
        has(BillPlanText.payOrder(BillPlanner.build(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), FROM, TO, T), T, false), "don't see any unpaid bill");

        Plan p = sample();
        has(BillPlanText.afford(p, new Money(0, 0, 0, 0, 0), T, false), "Your bills this month come to 21,688 rupees, with 15,689 rupees still to pay",
                "I can see what you owe but not what you have", "my salary is 60000 and comes on the 1st");
        has(BillPlanText.afford(p, new Money(20000, 30, 0, 0, 0), T, false), "That's 1,688 rupees more than your salary of 20,000 rupees",
                "falls due before your next salary on 30 November");
        has(BillPlanText.afford(p, new Money(0, 0, 50000, 30000, 40000), T, false), "50,000 rupees came in this month and you've spent 30,000 rupees",
                "after the unpaid bills about 4,311 rupees is left", "Your monthly budget is 40,000 rupees", "45,689 rupees, over budget");
        has(BillPlanText.afford(p, new Money(0, 0, 20000, 10000, 0), T, false), "you're about 5,689 rupees short for the unpaid bills");
        has(BillPlanText.salarySaved(1, 60000, false), "a salary of 60,000 rupees, arriving on day 1 of the month");
        has(BillPlanText.salarySaved(31, 0, false), "the last day of the month");
    }

    @Test
    public void nextSalaryDay() {
        assertEquals(LocalDate.of(2026, 12, 1), BillPlanner.nextSalary(1, T));
        assertEquals(LocalDate.of(2026, 11, 30), BillPlanner.nextSalary(31, T));
        assertEquals(T, BillPlanner.nextSalary(13, T));
        assertEquals(LocalDate.of(2027, 2, 28), BillPlanner.nextSalary(30, LocalDate.of(2027, 2, 1)));
        assertNull(BillPlanner.nextSalary(0, T));
        assertNotNull(BillPlanner.nextSalary(15, T));
    }
}
