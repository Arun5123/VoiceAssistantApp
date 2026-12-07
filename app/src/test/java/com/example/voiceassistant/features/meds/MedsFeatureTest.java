package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;

import org.junit.Test;

public class MedsFeatureTest {
    private final MemoryRepo repo = new MemoryRepo();
    private long now = Clock.wed(10, 0);
    private final MedsFeature f = new MedsFeature(repo, () -> now);

    private TestConversation say(String command) {
        assertTrue(command, f.matches(command));
        TestConversation c = new TestConversation();
        f.handle(c, command);
        return c;
    }

    private void withBpAndVitaminD() {
        long added = Clock.at(2026, 10, 20, 7, 0);
        repo.book.add("bp tablet", 8, 0, added);
        repo.book.add("vitamin d", 21, 0, added);
    }

    @Test
    public void addReadsBackAndBooksTheAlarm() {
        TestConversation c = say("add my bp tablet at 8 am every day");
        assertEquals("Done. Every day at 8 AM I'll ask whether you've taken your BP tablet.", c.last());
        assertEquals(1, repo.book.doses.size());
        assertEquals(1, repo.booked.size());
        assertFalse(c.waiting());
    }

    @Test
    public void addTwoDoses() {
        say("add my metformin tablet at 8 am and 8 pm");
        assertEquals(2, repo.book.doses.size());
        assertEquals(2, repo.booked.size());
        assertTrue(repo.book.doses.get(0).id != repo.book.doses.get(1).id);
    }

    @Test
    public void addAsksForTheTime() {
        TestConversation c = say("add my iron tablet");
        assertEquals("What time do you take your iron tablet?", c.last());
        assertTrue(c.user("after dinner"));
        assertEquals("Done. Every day at 9 PM I'll ask whether you've taken your iron tablet.", c.last());
    }

    @Test
    public void addAsksForTheMedicine() {
        TestConversation c = say("add a medicine");
        assertEquals("Which medicine is it, and what time do you take it?", c.last());
        assertTrue(c.user("thyronorm tablet at 7 am"));
        assertTrue(c.last().contains("7 AM"));
        assertEquals("thyronorm tablet", repo.book.doses.get(0).name);
    }

    @Test
    public void unclearTimeTwiceGivesUp() {
        TestConversation c = say("add my iron tablet");
        assertTrue(c.user("hmm"));
        assertTrue(c.last().startsWith("Sorry, I didn't catch the time"));
        assertTrue(c.user("uh"));
        assertTrue(c.last().startsWith("Okay, let's leave it for now"));
        assertTrue(repo.book.doses.isEmpty());
    }

    @Test
    public void existingMedicineAsksExtraOrMove() {
        withBpAndVitaminD();
        TestConversation c = say("add my bp tablet at 9 pm");
        assertEquals("You already take your BP tablet at 8 AM. Is 9 PM an extra dose, or should I move it to 9 PM?", c.last());
        c.user("move it");
        assertEquals("Done, I've moved your BP tablet to 9 PM.", c.last());
        assertEquals(1, repo.book.find("bp").size());
        assertEquals(21, repo.book.find("bp").get(0).hour);
        assertEquals(1, repo.cancelled.size());

        c = say("add my bp tablet at 8 am");
        c.user("it's an extra dose");
        assertEquals(2, repo.book.find("bp").size());
    }

    @Test
    public void listMedicines() {
        assertTrue(say("list my medicines").last().startsWith("You haven't added any medicines yet"));
        withBpAndVitaminD();
        assertEquals("You take 2 medicines: BP tablet at 8 AM and vitamin D at 9 PM.", say("list my medicines").last());
    }

    @Test
    public void removeAsksFirst() {
        withBpAndVitaminD();
        TestConversation c = say("remove the vitamin d medicine");
        assertEquals("Remove your vitamin D (9 PM) from your medicines? I'll stop asking about it.", c.last());
        c.user("no");
        assertEquals(2, repo.book.doses.size());

        c = say("remove the vitamin d medicine");
        c.user("yes");
        assertEquals("Done, I've removed your vitamin D.", c.last());
        assertEquals(1, repo.book.doses.size());
        assertEquals(1, repo.cancelled.size());
    }

    @Test
    public void removeUnknown() {
        withBpAndVitaminD();
        assertEquals("I don't have cough syrup in your medicines. You have BP tablet and vitamin D.",
                say("remove the cough syrup medicine").last());
    }

    @Test
    public void statusAsksAndMarks() {
        withBpAndVitaminD();
        TestConversation c = say("did i take my medicines today");
        assertEquals("I haven't got your BP tablet (8 AM) marked as taken yet. Have you taken it?", c.last());
        c.user("yes i took it");
        assertEquals("Great, I've marked it as taken.", c.last());
        assertEquals(1, repo.settled.size());
        c = say("did i take my medicines today");
        assertEquals("Yes, you've taken everything due so far today: BP tablet. Your vitamin D is due at 9 PM.", c.last());
    }

    @Test
    public void statusOfOneMedicine() {
        withBpAndVitaminD();
        assertEquals("Nothing was due yet today. Your vitamin D is due at 9 PM.", say("did i take my vitamin d").last());
        TestConversation c = say("did i take my bp tablet");
        c.user("not yet");
        assertTrue(c.last().startsWith("Okay. Please take it when you can"));
    }

    @Test
    public void tookIt() {
        withBpAndVitaminD();
        assertEquals("Great, I've marked your BP tablet as taken. Next is your vitamin D at 9 PM.", say("i took my medicines").last());
        assertEquals("You've already marked that as taken today. Nicely done!", say("i took my bp tablet").last());
        assertEquals("Your vitamin D isn't due till 9 PM. I'll check with you then.", say("i took my vitamin d").last());
    }

    @Test
    public void tookUnknownOffersToAdd() {
        withBpAndVitaminD();
        TestConversation c = say("i took my iron tablet");
        assertEquals("iron tablet isn't in your medicines. Shall I add it?", c.last());
        c.user("yes");
        assertEquals("What time do you take your iron tablet?", c.last());
    }

    @Test
    public void weeklyAdherence() {
        withBpAndVitaminD();
        Dose bp = repo.book.find("bp").get(0);
        Dose vd = repo.book.find("vitamin d").get(0);
        for (int day : new int[]{20261022, 20261023, 20261024, 20261025, 20261027, 20261028}) repo.book.mark(bp, day, MedsBook.Mark.TAKEN);
        for (int day : new int[]{20261022, 20261023, 20261024, 20261025, 20261026}) repo.book.mark(vd, day, MedsBook.Mark.TAKEN);
        String said = say("how regular have i been with my medicines this week").last();
        assertTrue(said, said.startsWith("This week you took 11 of 13 doses, that's 85 percent. "
                + "You missed your BP tablet on Monday and vitamin D yesterday."));
    }

    @Test
    public void perfectWeek() {
        withBpAndVitaminD();
        Dose bp = repo.book.find("bp").get(0);
        for (int day = 20261022; day <= 20261028; day++) repo.book.mark(bp, day, MedsBook.Mark.TAKEN);
        assertEquals("This week you took 7 of 7 doses, that's 100 percent. You didn't miss a single one. Brilliant!",
                say("how regular have i been with my bp tablet").last());
    }

    @Test
    public void matchesUsesSavedNames() {
        assertFalse(f.matches("did i take my thyronorm"));
        repo.book.add("thyronorm", 7, 0, 0);
        assertTrue(f.matches("did i take my thyronorm"));
    }
}
