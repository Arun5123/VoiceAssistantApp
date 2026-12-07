package com.example.voiceassistant.features.dayplan;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

public class DayPlanTest {
    private static String route(String c) {
        DayIntent.Type t = DayIntent.parse(c);
        return t == null ? "-" : t.name();
    }

    @Test
    public void intents() {
        assertEquals("PLAN_REST", route("plan the rest of my day"));
        assertEquals("PLAN_REST", route("what's left today"));
        assertEquals("PLAN_REST", route("what else is left for my day"));
        assertEquals("PLAN_REST", route("plan my evening"));
        assertEquals("PLAN_REST", route("make a plan for my day"));
        assertEquals("PLAN_TOMORROW", route("plan tomorrow"));
        assertEquals("PLAN_TOMORROW", route("what does tomorrow look like"));
        assertEquals("NEXT", route("what's next on my schedule"));
        assertEquals("NEXT", route("what's next for me"));
        assertEquals("NOW", route("what should i do now"));
        assertEquals("RECAP", route("recap my day"));
        assertEquals("RECAP", route("evening recap"));
        assertEquals("RECAP", route("how did my day go"));
        assertEquals("FORGOT", route("did i forget anything today"));
        assertEquals("FORGOT", route("anything i forgot"));
        assertEquals("FORGOT", route("what did i forget"));
        // left to others
        assertEquals("PLAN_REST", route("plan my day"));
        assertEquals("-", route("brief me"));
        assertEquals("-", route("what's next"));
        assertEquals("-", route("next song"));
        assertEquals("-", route("end my work day"));
        assertEquals("-", route("recap my work day"));
        assertEquals("-", route("what should i do"));
        assertEquals("-", route("what did i miss"));
        assertEquals("-", route("forget my interview"));
    }

    private static DayFacts facts() {
        DayFacts f = new DayFacts();
        f.today.add(Slot.at(Slot.Kind.EVENT, 9 * 60, "stand-up"));
        f.today.add(Slot.at(Slot.Kind.EVENT, 16 * 60, "design review"));
        f.today.add(Slot.at(Slot.Kind.REMINDER, 18 * 60, "call Amma"));
        f.today.add(new Slot(Slot.Kind.MED, 8 * 60, "BP tablet", "BP tablet", true, false));
        f.today.add(new Slot(Slot.Kind.MED, 14 * 60, "vitamin D", "vitamin D", false, false));
        f.today.add(new Slot(Slot.Kind.MED, 21 * 60, "BP tablet", "BP tablet", false, false));
        f.today.add(new Slot(Slot.Kind.BILL, -1, "electricity bill 1,240 rupees", "மின் பில்", false, true));
        f.anytime.add(Slot.anytime(Slot.Kind.TASK, "review Ravi's PR", "review Ravi's PR", true));
        f.anytime.add(Slot.anytime(Slot.Kind.TASK, "update docs", "update docs", false));
        f.tomorrow.add(Slot.at(Slot.Kind.EVENT, 8 * 60 + 30, "dentist"));
        f.tasksDoneToday = 2;
        return f;
    }

    @Test
    public void planListsTimedThenLoose() {
        String s = DayText.plan(facts(), false, 13 * 60, false);
        assertTrue(s, s.startsWith("Here's the rest of your day."));
        assertTrue(s, s.contains("At 2 PM, vitamin D"));
        assertTrue(s, s.contains("At 4 PM, design review"));
        assertFalse(s, s.contains("stand-up"));
        assertTrue(s, s.indexOf("2 PM") < s.indexOf("4 PM"));
        assertTrue(s, s.contains("Whenever you can: electricity bill 1,240 rupees, review Ravi's PR and update docs"));
    }

    @Test
    public void planNotesFreeTimeAndEmptyDay() {
        DayFacts f = new DayFacts();
        f.today.add(Slot.at(Slot.Kind.EVENT, 17 * 60, "gym"));
        assertTrue(DayText.plan(f, false, 13 * 60, false).contains("You're free until 5 PM."));
        assertTrue(DayText.plan(new DayFacts(), false, 13 * 60, false).contains("Nothing is lined up for the rest of today."));
        DayFacts u = new DayFacts();
        u.unavailable.add("calendar");
        assertTrue(DayText.plan(u, true, 0, false).contains("I couldn't read your calendar"));
    }

    @Test
    public void nextAndNow() {
        DayFacts f = facts();
        String n = DayText.next(f, 15 * 60 + 30, false, false);
        assertTrue(n, n.startsWith("Next is design review at 4 PM, in 30 minutes."));
        assertTrue(n, n.contains("After that, call Amma at 6 PM."));
        String now = DayText.next(f, 14 * 60 + 15, true, false);
        assertTrue(now, now.contains("You have time until 4 PM"));
        assertTrue(now, now.contains("electricity bill") || now.contains("review Ravi's PR"));
        assertTrue(DayText.next(new DayFacts(), 600, false, false).startsWith("You're clear"));
    }

    @Test
    public void recapCountsWhatHappened() {
        String s = DayText.recap(facts(), 19 * 60, false);
        assertTrue(s, s.contains("You had 2 events today, the last was design review."));
        assertTrue(s, s.contains("You took 1 of 3 medicines. Not marked: vitamin D."));
        assertTrue(s, s.contains("You finished 2 tasks. 2 are still open."));
        assertTrue(s, s.contains("Tomorrow starts with dentist at 8:30 AM."));
        assertTrue(DayText.recap(new DayFacts(), 19 * 60, false).contains("little to recap"));
    }

    @Test
    public void forgotFindsLooseEnds() {
        String s = DayText.forgot(facts(), 19 * 60, false);
        assertTrue(s, s.contains("Medicine not marked as taken: vitamin D (2 PM)."));
        assertTrue(s, s.contains("Bills coming up: electricity bill"));
        assertTrue(s, s.contains("Tasks that can't wait: review Ravi's PR."));
        assertTrue(s, s.contains("Tomorrow morning: at 8:30 AM, dentist."));
        assertTrue(DayText.forgot(new DayFacts(), 19 * 60, false).startsWith("Nothing that I can see"));
    }

    @Test
    public void everyAnswerHasTamilAndNoSir() {
        DayFacts f = facts();
        for (String s : new String[] {DayText.plan(f, false, 800, true), DayText.plan(f, true, 800, true), DayText.next(f, 800, false, true),
                DayText.next(f, 900, true, true), DayText.recap(f, 1100, true), DayText.forgot(f, 1100, true)}) {
            assertTrue(s, s.matches("(?s).*[\\u0B80-\\u0BFF].*"));
            assertFalse(s.toLowerCase().contains("sir"));
        }
        assertEquals("மாலை 4:30 மணி", DayText.clock(16 * 60 + 30, true));
        assertEquals("12 noon", DayText.clock(12 * 60, false));
    }

    // ------------------------------------------------------------------ everyday gaps

    private static String math(String c) {
        BillMath.Ask a = BillMath.parse(c);
        return a == null ? "-" : BillMath.answer(a).en;
    }

    @Test
    public void gstDiscountTip() {
        assertTrue(math("add 18 percent gst to 5000"), math("add 18 percent gst to 5000").contains("is 900 rupees, so you pay 5,900 rupees"));
        assertTrue(math("gst on 2000 at 12 percent").contains("is 240 rupees, so you pay 2,240"));
        assertTrue(math("1000 plus gst").contains("is 180 rupees"));
        assertTrue(math("remove gst from 1180").contains("is 1,000 rupees before GST"));
        assertTrue(math("1180 includes 18 percent gst").contains("1,000 rupees before GST"));
        assertTrue(math("30 percent off 1200").contains("you pay 840 rupees"));
        assertTrue(math("price after 20 percent discount on 1500").contains("you pay 1,200 rupees"));
        assertTrue(math("1500 with 20 percent discount").contains("you pay 1,200 rupees"));
        assertTrue(math("tip on 850 at 10 percent").contains("is 85 rupees. The total comes to 935"));
        assertTrue(math("what should i tip on 640").contains("I used 10 percent"));
        assertTrue(math("add 18 percent gst to 2 lakh").contains("2,00,000"));
        assertEquals("-", math("tip of the day"));
        assertEquals("-", math("give me a tip"));
        assertEquals("-", math("18 percent of 2500"));
        assertEquals("-", math("what is gst"));
        assertEquals("-", math("turn off the lights"));
        assertEquals("-", math("tax on 2 lakh long term gain"));
        BillMath.Ask a = BillMath.parse("remove 5 percent gst from 1050");
        assertNotNull(a);
        assertEquals(5, a.percent, 0.001);
        assertEquals(1050, a.amount, 0.001);
    }

    @Test
    public void priceNotes() {
        PriceBook.Save s = PriceBook.parseSave("note the price of rice 62 rupees a kilo at nilgiris");
        assertNotNull(s);
        assertEquals("rice", s.item);
        assertEquals(62, s.price, 0.001);
        assertEquals("kg", s.unit);
        assertEquals("nilgiris", s.shop);
        s = PriceBook.parseSave("rice is 60 rupees per kilo at reliance fresh");
        assertNotNull(s);
        assertEquals("reliance fresh", s.shop);
        assertNotNull(PriceBook.parseSave("save the price of milk as 54"));
        assertNull(PriceBook.parseSave("petrol is 105 rupees a litre"));
        assertNull(PriceBook.parseSave("it is 50 rupees a kilo"));
        assertNull(PriceBook.parseSave("I bought milk for 50 rupees"));
        assertNull(PriceBook.parseSave("my salary is 60000"));
        assertEquals("rice", PriceBook.parseAsk("what did i pay for rice last time"));
        assertEquals("tomatoes", PriceBook.parseAsk("how much did i pay for tomatoes last time"));
        assertEquals("rice", PriceBook.parseAsk("what was the price of rice last time"));
        assertEquals("rice", PriceBook.parseAsk("price history of rice"));
        assertNull(PriceBook.parseAsk("what did i pay for"));
        assertNull(PriceBook.parseAsk("did i pay the electricity bill"));
    }

    @Test
    public void priceReplies() {
        List<PriceBook.Entry> es = Arrays.asList(new PriceBook.Entry("rice", 60, "kg", "reliance", 100), new PriceBook.Entry("rice", 62, "kg", "nilgiris", 110),
                new PriceBook.Entry("milk", 54, "", "", 105));
        assertEquals(2, PriceBook.find(es, "rice").size());
        assertEquals(1, PriceBook.find(es, "milks").size());
        String ask = PriceBook.askReply(PriceBook.find(es, "rice"), "rice", LocalDate.ofEpochDay(112)).en;
        assertTrue(ask, ask.contains("The last price I have for rice is 62 rupees a kg at nilgiris, noted 2 days ago. Before that it was 60 rupees at reliance, so it went up 2 rupees."));
        assertTrue(PriceBook.askReply(PriceBook.find(es, "wheat"), "wheat", LocalDate.ofEpochDay(112)).en.startsWith("I have no price saved for wheat"));
        PriceBook.Save save = PriceBook.parseSave("note the price of rice 65 rupees a kilo");
        assertTrue(PriceBook.savedReply(save, es).en.contains("3 rupees more than last time"));
        List<PriceBook.Entry> round = PriceBook.decode(PriceBook.encode(es));
        assertEquals(3, round.size());
        assertEquals("nilgiris", round.get(1).shop);
        assertTrue(PriceBook.askReply(PriceBook.find(es, "rice"), "rice", LocalDate.ofEpochDay(112)).ta.matches("(?s).*[\\u0B80-\\u0BFF].*"));
    }

    @Test
    public void fuel() {
        Fuel.Ask a = Fuel.parse("my bike gives 45 km per litre");
        assertEquals(Fuel.Type.SET_MILEAGE, a.type);
        assertEquals(45, a.value, 0.001);
        assertEquals(Fuel.Type.SET_MILEAGE, Fuel.parse("my car mileage is 18").type);
        a = Fuel.parse("petrol price is 105");
        assertEquals(Fuel.Type.SET_PRICE, a.type);
        a = Fuel.parse("how much petrol for 120 km");
        assertEquals(Fuel.Type.COST, a.type);
        assertEquals(120, a.value, 0.001);
        a = Fuel.parse("fuel cost for 300 km at 15 km per litre petrol 100");
        assertEquals(300, a.value, 0.001);
        assertEquals(15, a.mileage, 0.001);
        assertEquals(100, a.price, 0.001);
        String s = Fuel.cost(120, 40, 100).en;
        assertTrue(s, s.contains("3 litres") && s.contains("300 rupees"));
        assertNull(Fuel.parse("book a cab for 12 km"));
        assertNull(Fuel.parse("how far is chennai in km"));
        assertNull(Fuel.parse("petrol price today"));
    }
}
