package com.example.voiceassistant.features.datareview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.dayplan.PriceBook;
import com.example.voiceassistant.features.devkit.DevStore;
import com.example.voiceassistant.features.devkit.Tasks;
import com.example.voiceassistant.features.devkit.WorkLog;
import com.example.voiceassistant.features.ledger.LedgerStore;
import com.example.voiceassistant.features.lists.MemoryFeature;
import com.example.voiceassistant.features.persona.Persona;
import com.example.voiceassistant.features.profile.OwnerProfile;
import com.example.voiceassistant.features.shop.CardBook;
import com.example.voiceassistant.features.shop.PayCard;
import com.example.voiceassistant.features.shop.ShopSession;
import com.example.voiceassistant.features.understand.UnderstandData;
import com.example.voiceassistant.utils.NotesStore;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Decision 17: one deletion test per store adapter. Each seeds the store through its own API, deletes one item, then all. */
public class StoreDeletionTest {
    private static final long DAY = 86_400_000L;

    /** Deletes the item whose text contains {@code which}; the rest must stay; then forgetAll empties the store. */
    private static void deletesOneThenAll(DataStore s, TestPhone.Ctx ctx, int seeded, String which) {
        List<DataItem> all = s.list(ctx);
        assertEquals(s.id() + " seeded " + all, seeded, all.size());
        DataItem target = null;
        for (DataItem d : all) if (d.text.toLowerCase().contains(which.toLowerCase())) target = d;
        assertTrue(s.id() + ": no item with " + which + " in " + all, target != null);
        assertEquals(s.id(), 1, s.forget(ctx, Collections.singletonList(target)));
        List<DataItem> left = s.list(ctx);
        assertEquals(s.id() + " left " + left, seeded - 1, left.size());
        for (DataItem d : left) assertFalse(s.id() + " still has " + which, d.key.equals(target.key));
        // an item of another store is never deleted by this one
        assertEquals(0, s.forget(ctx, Collections.singletonList(new DataItem("other", left.isEmpty() ? "x" : left.get(0).key, "x", 0))));
        if (seeded > 1) assertEquals(seeded - 1, s.forgetAll(ctx));
        assertTrue(s.id() + " empty", s.list(ctx).isEmpty());
    }

    @Test
    public void friendLifeEvents() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long later = System.currentTimeMillis() + 5 * DAY;
        JsonStore.of(ctx, "friend").put("events",
                "INTERVIEW\t\tyour interview\tஉங்கள் நேர்காணல்\t2030-01-10\t" + later + "\t0\t0\t1000\n"
                        + "SURGERY\tfather\tyour father's surgery\tஅப்பாவின் அறுவை\t2030-01-12\t" + later + "\t0\t0\t2000\n");
        JsonStore.of(ctx, "friend").put("nick", "Chief");
        deletesOneThenAll(new FriendEventsStore(), ctx, 3, "surgery");
    }

    @Test
    public void persona() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        Persona.set(ctx, Persona.DEVELOPER, true);
        Persona.set(ctx, Persona.TRADER, true);
        deletesOneThenAll(new PersonaStore(), ctx, 2, "trader");
        assertFalse(Persona.has(ctx, Persona.TRADER));
    }

    @Test
    public void learnedPhrases() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        UnderstandData.resetForTests();
        assertTrue(UnderstandData.teach(ctx, "get me the morning paper thing", "read the news"));
        assertTrue(UnderstandData.teach(ctx, "how is the sky looking", "what is the weather"));
        deletesOneThenAll(new LearnedPhrasesStore(), ctx, 2, "sky");
        UnderstandData.resetForTests();
    }

    @Test
    public void workLog() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long now = System.currentTimeMillis();
        DevStore.setLog(ctx, Arrays.asList(new WorkLog.Entry(1, now - DAY, 30, "fixed the login bug"), new WorkLog.Entry(2, now, 0, "reviewed Ravi's PR")));
        deletesOneThenAll(new WorkLogStore(), ctx, 2, "login");
    }

    @Test
    public void devTasks() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long day = java.time.LocalDate.now().toEpochDay();
        DevStore.setTasks(ctx, Arrays.asList(new Tasks.Task(1, "review the PR", Tasks.HIGH, 0, day, 0, false),
                new Tasks.Task(2, "waiting for the API keys", Tasks.HIGH, 0, day, 0, true)));
        deletesOneThenAll(new DevTasksStore(), ctx, 2, "api keys");
    }

    @Test
    public void priceNotes() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long day = java.time.LocalDate.now().toEpochDay();
        JsonStore.of(ctx, "dayplan").put("prices", PriceBook.encode(Arrays.asList(new PriceBook.Entry("rice", 62, "kilo", "", day),
                new PriceBook.Entry("milk", 30, "litre", "Aavin", day))));
        deletesOneThenAll(new PriceNotesStore(), ctx, 2, "milk");
    }

    @Test
    public void mileage() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        JsonStore.of(ctx, "dayplan").put("mileage", "42.5");
        JsonStore.of(ctx, "dayplan").put("fuel_price", "102");
        deletesOneThenAll(new MileageStore(), ctx, 2, "mileage");
    }

    @Test
    public void memoryBook() {
        assumeTrue("needs org.json on the test classpath", TestPhone.jsonWorks());
        TestPhone.Ctx ctx = TestPhone.fresh();
        FakeConversation c = new FakeConversation(ctx);
        MemoryFeature m = new MemoryFeature();
        m.handle(c, "remember that my locker number is 4521");
        m.handle(c, "remember that my car is parked on level 2");
        deletesOneThenAll(new MemoryBookStore(), ctx, 2, "car");
    }

    @Test
    public void notes() {
        assumeTrue("needs org.json on the test classpath", TestPhone.jsonWorks());
        TestPhone.Ctx ctx = TestPhone.fresh();
        NotesStore.add(ctx, "buy milk");
        NotesStore.add(ctx, "call the plumber");
        NotesStore.add(ctx, "pay the EB bill");
        deletesOneThenAll(new NotesDataStore(), ctx, 3, "plumber");
    }

    @Test
    public void reminders() {
        assumeTrue("needs org.json on the test classpath", TestPhone.jsonWorks());
        TestPhone.Ctx ctx = TestPhone.fresh();
        long at = System.currentTimeMillis() + DAY;
        ctx.getSharedPreferences("Reminders", 0).edit().putString("101", "{\"text\":\"drink water\",\"at\":" + at + "}")
                .putString("102", "{\"text\":\"call Amma\",\"at\":" + at + "}").apply();
        List<Integer> cancelled = new ArrayList<>();
        RemindersStore s = new RemindersStore((c, recurring, id) -> {
            cancelled.add(id);
            c.getSharedPreferences("Reminders", 0).edit().remove(String.valueOf(id)).apply();
        });
        deletesOneThenAll(s, ctx, 2, "amma");
        assertEquals(Arrays.asList(102, 101), cancelled);
    }

    @Test
    public void ledgerAccountNames() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        LedgerStore.clear(ctx);
        LedgerStore.write(ctx, b -> {
            b.setName("BANK|HDFC|1234", "salary account");
            b.setName("*|5678", "rent card");
            return null;
        });
        deletesOneThenAll(new LedgerNamesStore(), ctx, 2, "rent");
        LedgerStore.clear(ctx);
    }

    @Test
    public void shopCards() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        CardBook b = new CardBook();
        b.add(new PayCard("HDFC", PayCard.Type.CREDIT, "visa", "Millennia", "1234"));
        b.add(new PayCard("SBI", PayCard.Type.DEBIT, "rupay", "", "9876"));
        ShopSession.saveCards(ctx, b);
        deletesOneThenAll(new ShopCardsStore(), ctx, 2, "sbi");
    }

    @Test
    public void ownerProfile() {
        assumeTrue("needs org.json on the test classpath", TestPhone.jsonWorks());
        TestPhone.Ctx ctx = TestPhone.fresh();
        OwnerProfile.set(ctx, OwnerProfile.BLOOD_GROUP, "B positive");
        OwnerProfile.set(ctx, OwnerProfile.ADDRESS, "12 Gandhi Street");
        deletesOneThenAll(new ProfileStore(), ctx, 2, "blood");
        com.example.voiceassistant.utils.Secrets.clearPrivate();
    }

    @Test
    public void missesList() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long now = System.currentTimeMillis();
        assertTrue(MissLog.record(ctx, "do the thing with the lamp", null, now - 60_000));
        assertTrue(MissLog.record(ctx, "make the fan go zoom", null, now));
        deletesOneThenAll(new MissesStore(), ctx, 2, "zoom");
    }

    @Test
    public void replayCorpus() {
        TestPhone.Ctx ctx = TestPhone.fresh();
        long now = System.currentTimeMillis();
        ReplayCorpus.addConfirmed(ctx, "buzz Ravi on the phone", "call ravi", now - 1000);
        ReplayCorpus.addConfirmed(ctx, "how's the sky", "", now);
        deletesOneThenAll(new CorpusStore(), ctx, 2, "sky");
    }

    @Test
    public void flightRecorderUsageLog() throws Exception {
        TestPhone.Ctx ctx = TestPhone.fresh();
        com.example.voiceassistant.features.flight.Flight.init(ctx);
        com.example.voiceassistant.features.flight.Flight.begin("what time is it", false);
        com.example.voiceassistant.features.flight.Flight.claim("builtin", "builtin");
        com.example.voiceassistant.features.flight.Flight.note("it didn't hear me at market open");
        com.example.voiceassistant.features.flight.Flight.flush();
        // writes are queued on the recorder thread: wait for them
        java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        com.example.voiceassistant.features.flight.Flight.onRecorderThread(done::countDown);
        assertTrue(done.await(10, java.util.concurrent.TimeUnit.SECONDS));
        FlightDataStore s = new FlightDataStore();
        List<DataItem> items = s.list(ctx);
        assertEquals(items.toString(), 1, items.size());
        assertTrue(items.get(0).text.contains("Usage log"));
        assertEquals(0, s.forget(ctx, Collections.singletonList(new DataItem("other", "all", "x", 0))));
        assertEquals(1, s.list(ctx).size());
        assertEquals(1, s.forget(ctx, items));
        assertTrue(s.list(ctx).isEmpty());
    }

    @Test
    public void everyRegisteredStoreHasADeletionTest() {
        List<String> tested = Arrays.asList("friend_events", "persona", "learned_phrases", "work_log", "dev_tasks", "price_notes", "mileage",
                "memory_book", "notes", "reminders", "account_names", "shop_cards", "profile", "misses", "test_list", "usage_log");
        for (DataStore s : DataReview.stores()) assertTrue("no deletion test for " + s.id(), tested.contains(s.id()));
    }
}
