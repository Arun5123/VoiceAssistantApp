package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** Medicine refills: parsing, the count going down with taken doses, the running-low offer and the pharmacy order. */
public class RefillTest {
    private static final List<String> KNOWN = Arrays.asList("metformin", "vitamin d");

    // ------------------------------------------------------------------ parser

    private static RefillParser.Cmd p(String s) {
        return RefillParser.parse(s, KNOWN);
    }

    @Test
    public void parsesCounts() {
        RefillParser.Cmd c = p("I have 30 tablets of Metformin");
        assertEquals(RefillParser.Kind.STOCK_SET, c.kind);
        assertEquals("metformin", c.name);
        assertEquals(30, c.count);
        c = p("i have 30 metformin tablets left");
        assertEquals(RefillParser.Kind.STOCK_SET, c.kind);
        assertEquals(30, c.count);
        c = p("i have thirty tablets of thyronorm");
        assertEquals("thyronorm", c.name);
        assertEquals(30, c.count);
        c = p("there are 12 tablets left");
        assertEquals(RefillParser.Kind.STOCK_SET, c.kind);
        assertNull(c.name);
    }

    @Test
    public void parsesRefills() {
        RefillParser.Cmd c = p("I refilled Metformin, 60 tablets");
        assertEquals(RefillParser.Kind.REFILL, c.kind);
        assertEquals("metformin", c.name);
        assertEquals(60, c.count);
        assertFalse(c.total);
        c = p("i bought 60 tablets of metformin");
        assertEquals(RefillParser.Kind.REFILL, c.kind);
        assertEquals(60, c.count);
        c = p("i refilled my metformin now i have 64 tablets");
        assertEquals(64, c.count);
        assertTrue(c.total);
        c = p("i refilled my vitamin d");
        assertEquals(RefillParser.Kind.REFILL, c.kind);
        assertEquals(-1, c.count);
    }

    @Test
    public void parsesQuestionsPharmacyAndOrders() {
        assertEquals(RefillParser.Kind.STOCK_ASK, p("how many metformin tablets are left").kind);
        assertEquals("metformin", p("how many tablets of metformin do i have left").name);
        assertEquals(RefillParser.Kind.STOCK_ASK, p("when do i need to refill my metformin").kind);
        assertEquals(RefillParser.Kind.STOCK_ASK, p("my medicine stock").kind);
        RefillParser.Cmd ph = p("my pharmacy is Apollo, 98765 43210");
        assertEquals(RefillParser.Kind.PHARMACY_SET, ph.kind);
        assertEquals("apollo", ph.pharmacy);
        assertEquals("9876543210", ph.number);
        assertFalse(ph.whatsapp);
        ph = p("my pharmacy is apollo pharmacy on whatsapp");
        assertEquals("apollo pharmacy", ph.pharmacy);
        assertTrue(ph.whatsapp);
        assertEquals(RefillParser.Kind.PHARMACY_ASK, p("who is my pharmacy").kind);
        assertEquals(RefillParser.Kind.ORDER, p("message the pharmacy").kind);
        assertEquals("metformin", p("message the pharmacy for metformin").name);
        assertEquals(RefillParser.Kind.ORDER, p("order my metformin").kind);
        assertEquals(RefillParser.Kind.STOCK_STOP, p("stop counting my metformin tablets").kind);
    }

    @Test
    public void leavesOtherCommandsAlone() {
        String[] notOurs = {
                "how many tablets of dolo can i take", "i got my salary", "i bought milk", "order food from swiggy",
                "how much money is left", "am i running out of milk", "i have 3 meetings today", "i took my bp tablet",
                "remind me to buy metformin tomorrow", "how many steps today", "i have 2 kids", "order a pizza",
                "what is the price of 30 tablets of metformin",
        };
        for (String s : notOurs) assertNull(s, p(s));
    }

    // ------------------------------------------------------------------ stock math

    /** Metformin at 8 AM and 8 PM, added Monday 26 Oct. */
    private static MedsBook twiceDaily() {
        MedsBook b = new MedsBook();
        b.add("metformin", 8, 0, Clock.at(2026, 10, 26, 7, 0));
        b.add("metformin", 20, 0, Clock.at(2026, 10, 26, 7, 0));
        return b;
    }

    @Test
    public void countGoesDownWithTakenDoses() {
        MedsBook b = twiceDaily();
        Dose am = b.doses.get(0);
        Dose pm = b.doses.get(1);
        int today = MedsTime.dayKey(Clock.wed(9, 0));
        b.mark(am, today, MedsBook.Mark.TAKEN); // taken before the count was given: not subtracted
        MedsStock st = new MedsStock();
        MedsStock.Entry e = st.set(b, "Metformin", 12, Clock.wed(9, 0), false);
        assertEquals(12, MedsStock.remaining(b, e));
        b.mark(pm, today, MedsBook.Mark.TAKEN);
        assertEquals(11, MedsStock.remaining(b, e));
        b.mark(am, MedsTime.minusDays(today, -1), MedsBook.Mark.TAKEN);
        b.mark(pm, MedsTime.minusDays(today, -1), MedsBook.Mark.SKIPPED); // skipped doses don't use a tablet
        assertEquals(10, MedsStock.remaining(b, e));
        assertEquals(2, MedsStock.perDay(b, e));
        assertEquals(5, MedsStock.daysLeft(b, e));
        assertEquals(1, MedsStock.level(b, e));
        assertEquals(1, st.needWarning(b).size());
        st.markWarned(b, st.needWarning(b));
        assertTrue(st.needWarning(b).isEmpty());
        // two days left: warned once more
        b.mark(am, MedsTime.minusDays(today, -2), MedsBook.Mark.TAKEN);
        b.mark(am, MedsTime.minusDays(today, -3), MedsBook.Mark.TAKEN);
        b.mark(pm, MedsTime.minusDays(today, -3), MedsBook.Mark.TAKEN);
        b.mark(am, MedsTime.minusDays(today, -4), MedsBook.Mark.TAKEN);
        b.mark(pm, MedsTime.minusDays(today, -4), MedsBook.Mark.TAKEN);
        assertEquals(5, MedsStock.remaining(b, e));
        assertEquals(2, MedsStock.level(b, e));
        assertEquals(1, st.needWarning(b).size());
    }

    @Test
    public void refillAddsToWhatsLeftAndRebaseKeepsTheCount() {
        MedsBook b = twiceDaily();
        int today = MedsTime.dayKey(Clock.wed(21, 0));
        MedsStock st = new MedsStock();
        st.set(b, "metformin", 6, Clock.wed(7, 0), false);
        b.mark(b.doses.get(0), today, MedsBook.Mark.TAKEN);
        b.mark(b.doses.get(1), today, MedsBook.Mark.TAKEN);
        MedsStock.Entry e = st.refill(b, "metformin", 60, false, Clock.wed(21, 0));
        assertEquals(64, MedsStock.remaining(b, e));
        assertEquals(60, MedsStock.orderAmount(b, e));
        assertEquals(0, e.warned);
        e = st.refill(b, "metformin", 60, true, Clock.wed(21, 5));
        assertEquals(60, MedsStock.remaining(b, e));
        long later = Clock.wed(21, 5) + 31 * MedsTime.DAY;
        assertTrue(st.rebase(b, later));
        assertEquals(60, MedsStock.remaining(b, st.find("metformin")));
    }

    @Test
    public void noDoseTimesMeansNoCountdown() {
        MedsBook b = new MedsBook();
        MedsStock st = new MedsStock();
        MedsStock.Entry e = st.set(b, "Thyronorm", 30, Clock.wed(9, 0), false);
        assertEquals(-1, MedsStock.daysLeft(b, e));
        assertEquals(0, MedsStock.level(b, e));
        assertEquals(0, MedsStock.orderAmount(b, e));
    }

    @Test
    public void orderTextIsPolite() {
        List<MedsRefill.Item> one = Collections.singletonList(new MedsRefill.Item("metformin", 60));
        assertEquals("Hello, this is Arun. Could you please keep 60 tablets of Metformin ready for me? I'll come by to pick it up. Thank you!",
                MedsRefill.orderText("Arun", one));
        List<MedsRefill.Item> two = Arrays.asList(new MedsRefill.Item("metformin", 60), new MedsRefill.Item("vitamin d3", 0));
        assertEquals("Hello. Could you please keep these ready for me: 60 tablets of Metformin and Vitamin D3? I'll come by to pick them up. Thank you!",
                MedsRefill.orderText("", two));
    }

    // ------------------------------------------------------------------ conversations

    static final class FakeSender implements RefillSender {
        final List<String> sent = new ArrayList<>();
        String contactNumber;
        String failure;

        @Override public String owner() { return "Arun"; }
        @Override public String lookupNumber(String name) { return contactNumber; }

        @Override
        public void send(String name, String number, boolean whatsapp, String text, Consumer<String> done) {
            sent.add(number + (whatsapp ? " (wa)" : "") + ": " + text);
            done.accept(failure);
        }
    }

    private MemoryRepo meds;
    private RefillRepo stock;
    private FakeSender sender;
    private long now;

    private MedsFeature feature(long at) {
        now = at;
        meds = meds == null ? new MemoryRepo() : meds;
        stock = stock == null ? RefillRepo.memory() : stock;
        sender = sender == null ? new FakeSender() : sender;
        return new MedsFeature(meds, () -> now, stock, sender);
    }

    @Test
    public void lowCountAfterTakenOffersToMessageThePharmacy() {
        MedsFeature f = feature(Clock.wed(7, 0));
        meds.book = twiceDaily();
        TestConversation c = new TestConversation();
        f.handle(c, "my pharmacy is apollo 98765 43210");
        assertTrue(c.last(), c.last().contains("Apollo, 9876543210"));

        f.handle(c, "i have 11 tablets of metformin");
        assertTrue(c.last(), c.last().contains("11 tablets of metformin") && c.last().contains("about 5 days"));
        assertTrue(c.last(), c.last().contains("Shall I message the pharmacy?"));
        assertTrue(c.user("no thanks"));
        assertTrue(c.last(), c.last().contains("I refilled metformin"));

        // the 8 AM dose: 10 left, 5 days, already warned at this level: no second offer
        now = Clock.wed(8, 5);
        f.handle(c, "i took my metformin");
        assertEquals("Great, I've marked your metformin as taken.", c.last());
        assertFalse(c.waiting());

        // three more doses: 7 left, 3 days... then 5 left (2 days): offered again
        meds.book.mark(meds.book.doses.get(1), MedsTime.dayKey(now), MedsBook.Mark.TAKEN);
        meds.book.mark(meds.book.doses.get(0), MedsTime.dayKey(now) + 1, MedsBook.Mark.TAKEN);
        meds.book.mark(meds.book.doses.get(1), MedsTime.dayKey(now) + 1, MedsBook.Mark.TAKEN);
        meds.book.mark(meds.book.doses.get(0), MedsTime.dayKey(now) + 2, MedsBook.Mark.TAKEN);
        now = Clock.at(2026, 10, 30, 20, 0);
        f.handle(c, "i took my metformin");
        assertTrue(c.last(), c.last().startsWith("Great, I've marked your metformin as taken. You have about 2 days of metformin left."));
        assertTrue(c.user("yes"));
        assertTrue(c.last(), c.last().contains("Here's the message for Apollo: \"Hello, this is Arun. Could you please keep 60 tablets"));
        assertTrue(sender.sent.isEmpty());
        assertTrue(c.user("yes send it"));
        assertEquals(1, sender.sent.size());
        assertTrue(sender.sent.get(0), sender.sent.get(0).startsWith("9876543210: Hello, this is Arun."));
        assertTrue(c.last(), c.last().startsWith("Sent to Apollo."));
    }

    @Test
    public void noMeansNothingIsSent() {
        MedsFeature f = feature(Clock.wed(9, 0));
        meds.book = twiceDaily();
        TestConversation c = new TestConversation();
        f.handle(c, "my pharmacy is apollo 98765 43210");
        f.handle(c, "order my metformin");
        assertTrue(c.last(), c.last().contains("Could you please keep Metformin ready for me?"));
        assertTrue(c.user("no"));
        assertEquals("Okay, I haven't sent it.", c.last());
        assertTrue(sender.sent.isEmpty());
    }

    @Test
    public void asksForThePharmacyWhenNoneSaved() {
        MedsFeature f = feature(Clock.wed(9, 0));
        meds.book = twiceDaily();
        sender = null;
        f = feature(Clock.wed(9, 0));
        sender.contactNumber = "+91 99999 11111";
        TestConversation c = new TestConversation();
        f.handle(c, "message the pharmacy");
        assertTrue(c.last(), c.last().startsWith("Which pharmacy should I message?"));
        assertTrue(c.user("MedPlus"));
        assertTrue(c.last(), c.last().contains("Here's the message for Medplus"));
        assertEquals("+919999911111", stock.load().pharmacyNumber);
        assertTrue(c.user("yes"));
        assertEquals(1, sender.sent.size());
    }

    @Test
    public void refillConversation() {
        MedsFeature f = feature(Clock.wed(9, 0));
        meds.book = twiceDaily();
        TestConversation c = new TestConversation();
        f.handle(c, "i have 6 tablets of metformin");
        assertTrue(c.user("no"));
        f.handle(c, "i refilled metformin");
        assertEquals("How many metformin tablets did you get?", c.last());
        assertTrue(c.user("60"));
        assertTrue(c.last(), c.last().startsWith("Great, metformin is topped up: 66 tablets with the 6 you had"));
        f.handle(c, "how many metformin tablets are left");
        assertEquals("You have about 66 tablets of metformin left, that's about 33 days.", c.last());
    }

    @Test
    public void countWithoutDoseTimesAsksWhenTaken() {
        MedsFeature f = feature(Clock.wed(9, 0));
        TestConversation c = new TestConversation();
        f.handle(c, "i have 30 tablets of thyronorm");
        assertTrue(c.said.toString(), c.said.get(c.said.size() - 2).startsWith("Noted, 30 tablets of thyronorm."));
        assertEquals("What time do you take your thyronorm?", c.last());
        assertTrue(c.user("7 am"));
        assertEquals(1, meds.book.doses.size());
        f.handle(c, "how many thyronorm tablets are left");
        assertEquals("You have about 30 tablets of thyronorm left, that's about 30 days.", c.last());
    }

    @Test
    public void medicineTimePromptOffersToo() {
        MedsFeature f = feature(Clock.wed(7, 0));
        meds.book = twiceDaily();
        TestConversation c = new TestConversation();
        f.handle(c, "i have 7 tablets of metformin");
        assertTrue(c.user("later"));
        MedsRefill r = new MedsRefill(meds, stock, sender, () -> now, null);
        assertTrue(r.pending().isEmpty());
        meds.book.mark(meds.book.doses.get(0), MedsTime.dayKey(now), MedsBook.Mark.TAKEN);
        meds.book.mark(meds.book.doses.get(1), MedsTime.dayKey(now), MedsBook.Mark.TAKEN);
        // 5 left = 2 days: the prompt's "yes" leads to the offer
        boolean[] taken = {false};
        MedsPrompt.ask(c, "metformin", false, new MedsPrompt.Actions() {
            @Override public void taken() { taken[0] = true; }
            @Override public void later(int minutes) { }
            @Override public void skip() { }
            @Override public void giveUp() { }
            @Override public boolean afterTaken(com.example.voiceassistant.utils.Conversation cc, String said) {
                return r.offerIfLow(cc, said);
            }
        });
        assertTrue(c.user("yes"));
        assertTrue(taken[0]);
        assertTrue(c.last(), c.last().startsWith("Great, I've marked it as taken. You have about 2 days of metformin left. Shall I message"));
        assertNotNull(stock.load().find("metformin"));
        assertEquals(2, stock.load().find("metformin").warned);
    }
}
