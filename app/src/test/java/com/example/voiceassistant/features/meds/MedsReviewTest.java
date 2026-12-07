package com.example.voiceassistant.features.meds;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.answers.QueryRewriter;
import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.features.FeatureRegistry;
import com.example.voiceassistant.features.meds.MedsFakesTest.Clock;
import com.example.voiceassistant.features.meds.MedsFakesTest.MemoryRepo;
import com.example.voiceassistant.features.meds.MedsFakesTest.TestConversation;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.TextMatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The reviewer's checks: phrases of other features, saved-name matching, midnight, nearest dose, yesterday, Tamil. */
public class MedsReviewTest {
    private static final List<String> SAVED = Arrays.asList("bp tablet", "sugar tablet", "iron", "thyronorm");

    private static MedsParser.Cmd p(String c) {
        return MedsParser.parse(c, SAVED);
    }

    // ------------------------------------------------------------------ parser

    @Test
    public void habitsListsAndDevicesAreNotOurs() {
        assertNull(p("track a new habit vitamins"));
        assertNull(p("add a habit called taking vitamins"));
        assertNull(p("stop tracking the vitamin habit"));
        assertNull(p("what's my vitamin streak"));
        assertNull(p("add paracetamol to my medicine list"));
        assertNull(p("clear my medicine list"));
        assertNull(p("what's on my medicine list"));
        assertNull(p("mark my vitamins as done"));
        assertNull(p("add expense 500 for tablets"));
        assertNull(p("add medicine expense of 400"));
        assertNull(p("add 200 rupees for medicines"));
        assertNull(p("add a note take tablets"));
        assertNull(p("is my tablet done charging"));
        assertNull(p("i took a photo of my tablet"));
    }

    @Test
    public void savedNamesWithoutAMedicineWordMustBeExact() {
        assertNull(p("add sugar"));
        assertNull(p("remove sugar"));
        assertNull(p("i had bp 140 over 90"));
        assertNull(p("add my bp reading 130 over 80"));
        assertNull(p("how good is my bp"));
        assertNull(p("i took my iron box"));
        assertEquals(MedsParser.Kind.STATUS, p("did i take my bp").kind);
        assertEquals("bp tablet", p("did i take my bp").name);
        assertEquals(MedsParser.Kind.TAKEN, p("i took my bp").kind);
        assertEquals("iron", p("remove the iron").name);
        assertEquals(MedsParser.Kind.ADD, p("add thyronorm at 7 am").kind);
        assertEquals(MedsParser.Kind.ADHERENCE, p("how regular have i been with my thyronorm").kind);
    }

    @Test
    public void stoppedTakingPhrasings() {
        MedsParser.Cmd c = MedsParser.parse("i'm not taking vitamin d anymore", null);
        assertNotNull(c);
        assertEquals(MedsParser.Kind.REMOVE, c.kind);
        assertEquals("vitamin d", c.name);
        assertEquals("vitamin d", MedsParser.parse("i dont take vitamin d anymore", null).name);
        assertEquals("vitamin d", MedsParser.key(MedsParser.parse("im not taking vitamin d tablets", null).name));
    }

    @Test
    public void whenDoITakeIt() {
        MedsParser.Cmd c = MedsParser.parse("what time do i take my bp tablet", null);
        assertEquals(MedsParser.Kind.LIST, c.kind);
        assertEquals("bp tablet", c.name);
        assertNull(MedsParser.parse("when should i take vitamin d", null));
        assertNull(MedsParser.parse("how well does my bp tablet work", null));
    }

    @Test
    public void yesterdayIsRead() {
        assertTrue(MedsParser.parse("did i take my bp tablet yesterday", null).yesterday);
        assertTrue(MedsParser.parse("i took my bp tablet yesterday", null).yesterday);
        assertFalse(MedsParser.parse("did i take my bp tablet", null).yesterday);
    }

    // ------------------------------------------------------------------ time

    @Test
    public void twelveAtNightIsMidnight() {
        assertEquals(0, MedsTime.parseTimes("at 12 at night").get(0)[0]);
        assertEquals(12, MedsTime.parseTimes("at 12 in the afternoon").get(0)[0]);
        assertEquals(12, MedsTime.parseTimes("at 12").get(0)[0]);
    }

    @Test
    public void lateNightAlarmAfterMidnightBelongsToYesterday() {
        long fiveAfterMidnightThu = Clock.at(2026, 10, 29, 0, 5);
        assertEquals(20261028, MedsTime.doseDay(fiveAfterMidnightThu, 23, 55));
        assertEquals(20261029, MedsTime.doseDay(fiveAfterMidnightThu, 0, 0));
        assertEquals(20261028, MedsTime.doseDay(Clock.wed(8, 40), 8, 0));
        assertEquals(20261028, MedsTime.doseDay(Clock.wed(8, 0), 8, 0));
    }

    // ------------------------------------------------------------------ book

    @Test
    public void exactNameWinsOverLooseMatch() {
        MedsBook b = new MedsBook();
        b.add("vitamin d", 9, 0, 0);
        b.add("vitamin d drops", 21, 0, 0);
        assertEquals(1, b.find("vitamin d").size());
        assertEquals(2, b.find("vitamin").size());
        assertEquals(2, MedsBook.distinctNames(b.find("vitamin")).size());
    }

    @Test
    public void tookItMarksOnlyTheNearestDose() {
        MedsBook b = new MedsBook();
        long added = Clock.at(2026, 10, 20, 7, 0);
        Dose morning = b.add("metformin", 8, 0, added);
        Dose evening = b.add("metformin", 20, 0, added);
        List<Dose> marked = b.markTakenNow("metformin", Clock.wed(19, 0));
        assertEquals(Arrays.asList(evening), marked);
        assertNull(b.mark(morning, 20261028)); // the forgotten morning dose stays missed
        // late in the morning it is the morning dose
        MedsBook b2 = new MedsBook();
        Dose m2 = b2.add("metformin", 8, 0, added);
        b2.add("metformin", 20, 0, added);
        assertEquals(Arrays.asList(m2), b2.markTakenNow(null, Clock.wed(13, 0)));
        // asked again once marked: nothing more
        assertTrue(b2.markTakenNow("metformin", Clock.wed(13, 5)).isEmpty());
    }

    @Test
    public void yesterdaysDoses() {
        MedsBook b = new MedsBook();
        Dose bp = b.add("bp tablet", 8, 0, Clock.at(2026, 10, 20, 7, 0));
        MedsBook.Today y = b.day(null, 20261027, Clock.wed(10, 0));
        assertEquals(Arrays.asList(bp), y.pending);
    }

    // ------------------------------------------------------------------ conversations

    private final MemoryRepo repo = new MemoryRepo();
    private final long now = Clock.wed(10, 0);
    private final MedsFeature f = new MedsFeature(repo, () -> now);

    private TestConversation say(String command) {
        assertTrue(command, f.matches(command));
        TestConversation c = new TestConversation();
        f.handle(c, command);
        return c;
    }

    private void saved(String name, int hour) {
        repo.book.add(name, hour, 0, Clock.at(2026, 10, 20, 7, 0));
    }

    @Test
    public void removeAskWhichWhenTheNameFitsTwoMedicines() {
        saved("vitamin d", 21);
        saved("vitamin b12", 9);
        TestConversation c = say("remove the vitamin medicine");
        assertEquals("Which one: vitamin B12 or vitamin D?", c.last());
        assertTrue(c.user("vitamin b12"));
        assertTrue(c.last().startsWith("Remove your vitamin B12 (9 AM)"));
        assertTrue(c.user("yes"));
        assertEquals(Arrays.asList("vitamin d"), repo.book.names());
    }

    @Test
    public void addingALooseNameIsANewMedicine() {
        saved("vitamin d", 21);
        saved("vitamin b12", 9);
        TestConversation c = say("add my vitamin tablet at 8 am");
        assertFalse(c.waiting());
        assertEquals(3, repo.book.doses.size());
    }

    @Test
    public void extraOrMoveRespectsDont() {
        saved("bp tablet", 8);
        TestConversation c = say("add my bp tablet at 9 pm");
        assertTrue(c.user("no don't add it"));
        assertEquals("Okay, I've left it as it is.", c.last());
        assertEquals(1, repo.book.doses.size());
    }

    @Test
    public void whichMedicineQuestionLetsCommandsThrough() {
        TestConversation c = say("add a medicine");
        assertFalse(c.user("what's the weather"));
        assertTrue(repo.book.doses.isEmpty());
    }

    @Test
    public void statusNoITookItMarksTaken() {
        saved("bp tablet", 8);
        TestConversation c = say("did i take my bp tablet");
        assertTrue(c.user("no i took it already"));
        assertEquals("Great, I've marked it as taken.", c.last());
        assertEquals(MedsBook.Mark.TAKEN, repo.book.mark(repo.book.doses.get(0), 20261028));
    }

    @Test
    public void statusUnclearAnswerAskedOnceMore() {
        saved("bp tablet", 8);
        TestConversation c = say("did i take my bp tablet");
        assertTrue(c.user("hmm"));
        assertEquals("Sorry, I didn't get that. Did you take it, yes or no?", c.last());
        assertFalse(c.user("hmm what"));
    }

    @Test
    public void yesterdayStatusAsksAndMarksYesterday() {
        saved("bp tablet", 8);
        TestConversation c = say("did i take my bp tablet yesterday");
        assertEquals("I don't have your BP tablet (8 AM) marked as taken yesterday. Did you take it?", c.last());
        c.user("yes");
        assertEquals(MedsBook.Mark.TAKEN, repo.book.mark(repo.book.doses.get(0), 20261027));
        assertNull(repo.book.mark(repo.book.doses.get(0), 20261028));
        assertTrue("today's re-ask is kept", repo.settled.isEmpty());
        assertEquals("Yes, yesterday you took your BP tablet.", say("did i take my bp tablet yesterday").last());
    }

    @Test
    public void tookItYesterday() {
        saved("bp tablet", 8);
        assertEquals("Okay, I've marked yesterday's BP tablet as taken.", say("i took my bp tablet yesterday").last());
        assertTrue("today's re-ask is kept", repo.settled.isEmpty());
        assertEquals(MedsBook.Mark.TAKEN, repo.book.mark(repo.book.doses.get(0), 20261027));
        assertNull(repo.book.mark(repo.book.doses.get(0), 20261028));
    }

    @Test
    public void whenDoITakeMyTablet() {
        saved("bp tablet", 8);
        saved("bp tablet", 20);
        assertEquals("You take your BP tablet every day at 8 AM and 8 PM.", say("what time do i take my bp tablet").last());
    }

    // ------------------------------------------------------------------ medicine-time answers

    private static final class Rec implements MedsPrompt.Actions {
        String what = "";
        @Override public void taken() { what = "taken"; }
        @Override public void later(int minutes) { what = "later " + minutes; }
        @Override public void skip() { what = "skip"; }
        @Override public void giveUp() { what = "giveUp"; }
    }

    private static String answer(String reply) {
        TestConversation c = new TestConversation();
        Rec r = new Rec();
        MedsPrompt.ask(c, "BP tablet", false, r);
        c.user(reply);
        return r.what;
    }

    @Test
    public void breakfastIsNotTheTablet() {
        assertEquals("", answer("i had breakfast"));
        assertEquals("taken", answer("i had my tablet"));
        assertEquals("taken", answer("finished it"));
        assertEquals("later 15", answer("not done"));
    }

    // ------------------------------------------------------------------ Tamil

    /** Answers in Tamil: every line must be the Tamil one (non-empty, Tamil letters). */
    private static final class TamilConversation implements Conversation {
        final List<String> said = new ArrayList<>();
        Reply pending;

        void user(String text) {
            Reply p = pending;
            pending = null;
            if (p != null) p.handle(text);
        }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return true; }
        @Override public String t(String tamil, String english) { return tamil; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); }
        @Override public void progress(String text, Runnable after) { said.add(text); }
        @Override public void ask(String q, Reply h) { said.add(q); pending = h; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return ""; }
        @Override public boolean isYes(String reply) { return reply.startsWith("yes"); }
        @Override public boolean isNo(String reply) { return reply.startsWith("no"); }
    }

    @Test
    public void everyReplyHasTamil() {
        saved("bp tablet", 8);
        saved("vitamin d", 21);
        Dose bp = repo.book.doses.get(0);
        repo.book.mark(bp, 20261025, MedsBook.Mark.TAKEN);
        String[][] flows = {
                {"list my medicines"},
                {"how regular have i been with my medicines this week"},
                {"did i take my medicines today", "yes"},
                {"did i take my bp tablet yesterday", "no"},
                {"what time do i take my bp tablet"},
                {"remove the vitamin d medicine", "no"},
                {"add my iron tablet", "8 am"},
        };
        for (String[] flow : flows) {
            TamilConversation c = new TamilConversation();
            assertTrue(flow[0], f.matches(flow[0]));
            f.handle(c, flow[0]);
            for (int i = 1; i < flow.length; i++) c.user(flow[i]);
            for (String line : c.said) {
                assertTrue(flow[0] + ": " + line, line.trim().length() > 0 && line.matches("(?s).*[\\u0B80-\\u0BFF].*"));
            }
        }
        TamilConversation c = new TamilConversation();
        MedsPrompt.ask(c, "BP tablet", false, new Rec());
        c.user("later");
        for (String line : c.said) assertTrue(line, line.matches("(?s).*[\\u0B80-\\u0BFF].*"));
    }

    // ------------------------------------------------------------------ routing with the app's features

    private static String owner(String spoken) {
        String c = QueryRewriter.clean(TextMatcher.normalize(spoken));
        List<Feature> early = new ArrayList<>();
        List<Feature> normal = new ArrayList<>();
        for (Feature x : FeatureRegistry.all()) {
            if (x instanceof MedsFeature) continue;
            (x.overridesBuiltIns() ? early : normal).add(x);
            if (x.getClass().getSimpleName().equals("RecurringReminderFeature")) early.add(new MedsFeature());
        }
        early.addAll(normal);
        for (Feature x : early) if (x.matches(c)) return x.getClass().getSimpleName();
        return "<none>";
    }

    @Test
    public void routingKeepsHabitsAndListsWithTheirOwners() {
        assertEquals("HabitFeature", owner("track a new habit vitamins"));
        assertEquals("HabitFeature", owner("stop tracking the vitamin habit"));
        assertEquals("ListsFeature", owner("add paracetamol to my medicine list"));
        assertEquals("ListsFeature", owner("mark my vitamins as done"));
        assertEquals("MoneyFeature", owner("add expense 500 for tablets"));
        assertEquals("MoneyFeature", owner("add medicine expense of 400"));
        assertEquals("MedsFeature", owner("What time do I take my BP tablet?"));
        assertEquals("MedsFeature", owner("I'm not taking vitamin D anymore"));
        assertEquals("MedsFeature", owner("Did I take my BP tablet yesterday?"));
        assertEquals("MedsFeature", owner("mark my vitamin D as taken"));
    }
}
