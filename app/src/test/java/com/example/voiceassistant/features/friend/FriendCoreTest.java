package com.example.voiceassistant.features.friend;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.friend.LifeEvent.Kind;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.regex.Pattern;

public class FriendCoreTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 13); // Friday
    private static final Pattern TAMIL = Pattern.compile("[\\u0B80-\\u0BFF]");

    private static void clean(String where, Line l) {
        assertNotNull(where, l);
        assertFalse(where + ": empty English", l.en.trim().isEmpty());
        assertTrue(where + ": no Tamil in " + l.ta, TAMIL.matcher(l.ta).find());
        for (String s : new String[] {l.en, l.ta}) {
            assertFalse(where + ": says sir: " + s, s.toLowerCase().matches("(?s).*\\bsir\\b.*"));
            assertFalse(where + ": double space: " + s, s.contains("  "));
            assertFalse(where + ": null in text: " + s, s.contains("null"));
        }
    }

    // ------------------------------------------------------------------ crisis

    @Test
    public void crisisReplyCarriesTheVerifiedHelplines() {
        for (boolean imminent : new boolean[] {false, true}) {
            Line l = Crisis.reply("Arun", "Amma", imminent, new Pick(new Random(1)));
            clean("crisis", l);
            assertTrue(l.en.contains("1 4 4 1 6"));
            assertTrue("Tamil speech reads the digits one by one too", l.ta.contains("1 4 4 1 6") && !l.ta.contains("14416"));
            assertTrue(l.en.contains("0 4 4, 2 4 6 4, 0 0 5 0"));
            assertEquals(imminent, l.en.contains("danger right now"));
            assertTrue(l.en.contains("1 1 2"));
            assertTrue(l.en.contains("Amma"));
            assertTrue(l.en.trim().endsWith("?"));
        }
        clean("stay", Crisis.stay(new Pick(new Random(2))));
        clean("dial", Crisis.dialing());
        clean("fail", Crisis.dialFailed());
        assertEquals("14416", Helplines.TELE_MANAS);
        assertEquals("112", Helplines.EMERGENCY);
    }

    @Test
    public void crisisDetectionKeepsQuestionsAndIdiomsOut() {
        String[] yes = {"i want to die", "i feel like ending my life", "i'm thinking of suicide", "i can't go on", "i wish i was dead", "nothing to live for",
                "i don't want to live anymore", "i am going to kill myself tonight", "i want to hurt myself"};
        for (String s : yes) assertTrue(s, Crisis.detect(s, null));
        String[] no = {"what is the suicide rate in india", "this heat is killing me", "i'm dying to see that movie", "my phone died", "i could die for a dosa",
                "how many people die in road accidents", "the movie was a killer", "i'm dead tired"};
        for (String s : no) assertFalse(s, Crisis.detect(s, null));
        assertTrue(Crisis.detect("", "எனக்கு வாழவே பிடிக்கல"));
        assertTrue(Crisis.imminent("i want to die tonight", null));
        assertFalse(Crisis.imminent("i want to die", null));
    }

    // ------------------------------------------------------------------ comfort

    @Test
    public void everyFeelingGetsAWarmCleanReply() {
        String[] said = {"i'm sad", "i'm so sad about my results", "i feel lonely", "i miss my mother", "my boss shouted at me", "i'm worried about the release tomorrow",
                "i'm exhausted", "i can't sleep", "my grandfather passed away", "i'm so proud of my son", "i'm excited", "i got into a fight with my wife",
                "i can't take it anymore", "i had a bad day", "i hate my job", "nobody cares about me", "i'm fed up with traffic", "i'm anxious about money"};
        for (int hour : new int[] {9, 23}) {
            for (String s : said) {
                Feelings.Feeling f = Feelings.find(s);
                assertNotNull(s, f);
                for (int seed = 0; seed < 6; seed++) {
                    Comfort.Support sp = Comfort.support(f, seed % 2 == 0 ? "Arun" : "", hour, new Pick(new Random(seed)));
                    clean(s + "/" + hour, sp.line);
                    assertTrue(s, sp.line.en.length() < 330);
                    if (f.heavy) assertTrue(s + " heavy words need the soft pointer: " + sp.line.en, sp.line.en.contains("1 4 4 1 6"));
                }
            }
        }
    }

    @Test
    public void nextStepMatchesTheFeeling() {
        Pick p = new Pick(new Random(3));
        assertEquals(Comfort.Next.BREATHE, Comfort.support(Feelings.find("i'm worried about my exam tomorrow"), "", 10, p).next);
        assertEquals(Comfort.Next.CALL, Comfort.support(Feelings.find("i miss my mother"), "", 10, p).next);
        assertEquals("mother", Comfort.support(Feelings.find("i miss my mother"), "", 10, p).callName);
        assertEquals(Comfort.Next.MUSIC, Comfort.support(Feelings.find("i'm exhausted"), "", 10, p).next);
        assertEquals(Comfort.Next.NONE, Comfort.support(Feelings.find("i'm exhausted"), "", 23, p).next);
        assertEquals(Comfort.Next.CELEBRATE, Comfort.support(Feelings.find("i'm so proud of my son"), "", 10, p).next);
        assertEquals(Comfort.Next.TALK, Comfort.support(Feelings.find("i'm sad"), "", 10, p).next);
    }

    @Test
    public void repliesVaryAndUseTheUsersOwnWords() {
        java.util.Set<String> seen = new java.util.HashSet<>();
        Pick p = new Pick(new Random(4));
        Feelings.Feeling f = Feelings.find("i'm sad");
        for (int i = 0; i < 12; i++) seen.add(Comfort.support(f, "", 10, p).line.en);
        assertTrue("same line every time", seen.size() >= 3);
        Pick same = new Pick(new Random(5));
        String last = null;
        for (int i = 0; i < 20; i++) {
            String now = Comfort.support(f, "", 10, same).line.en;
            assertFalse("repeated back to back", now.equals(last));
            last = now;
        }
        Line l = Comfort.support(Feelings.find("i'm worried about the release tomorrow"), "", 10, new Pick(new Random(6))).line;
        assertTrue(l.en, l.en.toLowerCase().contains("release"));
    }

    @Test
    public void legacyPhrasesAreLeftToTheirOwners() {
        assertTrue(Feelings.legacyOwned("I'm stressed"));
        assertTrue(Feelings.legacyOwned("i'm feeling bored"));
        assertFalse(Feelings.legacyOwned("i'm sad"));
    }

    // ------------------------------------------------------------------ life events

    @Test
    public void lifeEventsAreFoundWithTheirDay() {
        LifeEvents.Found f = LifeEvents.extract("i have an interview tomorrow", TODAY);
        assertEquals(Kind.INTERVIEW, f.kind);
        assertEquals(TODAY.plusDays(1), f.date);
        assertEquals("your interview", f.en);
        f = LifeEvents.extract("my father's surgery is on monday", TODAY);
        assertEquals(Kind.SURGERY, f.kind);
        assertEquals("your father's surgery", f.en);
        assertEquals(TODAY.plusDays(3), f.date);
        f = LifeEvents.extract("my mother is in hospital", TODAY);
        assertEquals(Kind.SICK, f.kind);
        assertEquals("mother", f.person);
        f = LifeEvents.extract("i'm starting gym from monday", TODAY);
        assertEquals(Kind.START, f.kind);
        assertEquals("the gym", f.en);
        f = LifeEvents.extract("i had an interview today", TODAY);
        assertTrue(f.past);
        assertNull(LifeEvents.extract("i have a meeting tomorrow", TODAY));
        assertNull(LifeEvents.extract("how do i prepare for an interview", TODAY));
        assertNull(LifeEvents.extract("my interview got cancelled", TODAY));
        assertNull(LifeEvents.extract("remember that i have an interview tomorrow", TODAY));
    }

    @Test
    public void datesAreUnderstood() {
        assertEquals(TODAY.plusDays(1), When.parse("tomorrow", TODAY));
        assertEquals(TODAY.plusDays(2), When.parse("the day after tomorrow", TODAY));
        assertEquals(TODAY.plusDays(7), When.parse("on friday", TODAY));
        assertEquals(TODAY.plusDays(1), When.parse("this weekend", TODAY));
        assertEquals(TODAY.plusDays(3), When.parse("in 3 days", TODAY));
        assertEquals(LocalDate.of(2026, 11, 15), When.parse("on the 15th", TODAY));
        assertEquals(LocalDate.of(2026, 12, 10), When.parse("by the 10th", TODAY));
        assertNull(When.parse("sometime", TODAY));
        assertEquals("tomorrow", When.say(TODAY.plusDays(1), TODAY, false));
        assertEquals("on Monday", When.say(TODAY.plusDays(3), TODAY, false));
    }

    @Test
    public void everyEventKindSpeaksCleanly() {
        String[] said = {"i have an interview tomorrow", "i have an exam on monday", "my results are coming on friday", "my father's surgery is tomorrow",
                "i have a doctor's appointment on monday", "my mother is in hospital", "we are going on a trip to ooty this weekend",
                "my sister's wedding is on sunday", "i have a presentation on monday", "i have a match tomorrow", "i'm starting yoga from monday",
                "tomorrow is my first day at the new job", "we're moving to chennai next month"};
        long now = TODAY.atTime(15, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        for (String s : said) {
            LifeEvents.Found f = LifeEvents.extract(s, TODAY);
            assertNotNull(s, f);
            clean("kept " + s, LifeEvents.kept(f, TODAY, new Pick(new Random(1))));
            LifeEvent e = LifeEvents.keep(f, TODAY, now);
            assertTrue(s + ": follow-up must be in the future", e.followAt > now);
            clean("follow " + s, LifeEvents.followUp(e, "Arun", new Pick(new Random(2))));
            clean("luck " + s, LifeEvents.luckMorning(e, "Arun", new Pick(new Random(3))));
            for (String answer : new String[] {"it went really well, i think i got it", "it was terrible", "okay i guess", "not yet, still waiting", "she is better now"}) {
                clean("after " + s + " / " + answer, LifeEvents.afterAnswer(e, answer, new Pick(new Random(4))));
            }
        }
    }

    @Test
    public void followUpsComeAtTheRightTime() {
        long now = TODAY.atTime(15, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        LifeBook b = new LifeBook();
        LifeEvent interview = b.add(LifeEvents.keep(LifeEvents.extract("i have an interview tomorrow", TODAY), TODAY, now));
        LifeEvent mother = b.add(LifeEvents.keep(LifeEvents.extract("my mother is in hospital", TODAY), TODAY, now));
        assertNull("nothing is due yet", b.due(now));
        long tomorrowEvening = LifeBook.eveningOf(TODAY.plusDays(1));
        assertEquals(interview.date, TODAY.plusDays(1).toString());
        // The sick mother is due the evening after she was mentioned, the interview the evening after the interview.
        LifeEvent first = b.due(tomorrowEvening);
        assertEquals(tomorrowEvening, first.followAt);
        b.asked(first, tomorrowEvening);
        LifeEvent second = b.due(tomorrowEvening + 1);
        assertNotNull("the other one is still due", second);
        assertTrue(second != first);
        b.asked(second, tomorrowEvening);
        assertNull(b.due(tomorrowEvening + 1));
        // the mother comes back in two days, at most three times
        assertEquals(Kind.SICK, b.due(tomorrowEvening + 2L * 86_400_000L).kind);
        b.asked(mother, 1);
        mother.asks = LifeBook.MAX_ASKS_SICK;
        assertNull(b.due(Long.MAX_VALUE / 2));
        // same thing twice is kept once
        int n = b.all().size();
        b.add(LifeEvents.keep(LifeEvents.extract("i have an interview tomorrow", TODAY), TODAY, now));
        assertEquals(n, b.all().size());
        // luck on the morning
        LifeBook c = new LifeBook();
        c.add(LifeEvents.keep(LifeEvents.extract("i have an interview tomorrow", TODAY), TODAY, now));
        assertEquals(1, c.luckToday(TODAY.plusDays(1)).size());
        assertEquals(0, c.luckToday(TODAY).size());
    }

    @Test
    public void toldLateAtNightTheFollowUpIsTheNextEvening() {
        long late = TODAY.atTime(21, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        LifeEvent e = LifeEvents.keep(LifeEvents.extract("i have an exam today", TODAY), TODAY, late);
        assertEquals(LifeBook.eveningOf(TODAY.plusDays(1)), e.followAt);
    }

    @Test
    public void bookSurvivesStorageAndForgetting() {
        long now = System.currentTimeMillis();
        LifeBook b = new LifeBook();
        b.add(LifeEvents.keep(LifeEvents.extract("i have an interview tomorrow", LocalDate.now()), LocalDate.now(), now));
        b.add(LifeEvents.keep(LifeEvents.extract("my mother is in hospital", LocalDate.now()), LocalDate.now(), now));
        LifeBook again = LifeBook.decode(b.encode());
        assertEquals(2, again.all().size());
        assertEquals(b.encode(), again.encode());
        assertEquals(1, again.forget("interview"));
        assertEquals(1, again.forget("mother"));
        assertTrue(again.all().isEmpty());
        assertEquals(0, LifeBook.decode("garbage\n\tnot an event").all().size());
        assertNotNull(again.sick(null) == null ? "" : null);
    }

    // ------------------------------------------------------------------ wins and occasions

    @Test
    public void winsAreCheered() {
        String[] wins = {"i got promoted", "i got a hike", "i got the job", "i passed my exam", "i cleared the interview", "we won the match", "i finished my project",
                "i bought a new car", "i'm getting married", "i did it", "i have good news", "i won"};
        for (String s : wins) {
            Cheers.Win w = Cheers.win(s);
            assertNotNull(s, w);
            for (int seed = 0; seed < 4; seed++) clean(s, Cheers.cheer(w, seed % 2 == 0 ? "Arun" : "", new Pick(new Random(seed))));
        }
        assertNull(Cheers.win("i got 5000 salary"));
        assertNull(Cheers.win("i got it"));
        assertNull(Cheers.win("i passed the salt"));
        clean("after", Cheers.afterStory("it was tcs", "Arun", new Pick(new Random(1))));
    }

    @Test
    public void occasionsAreMarked() {
        Cheers.Day d = new Cheers.Day();
        assertNull(Cheers.today(d, "Arun", new Pick(new Random(1))));
        d.birthday = true;
        d.turning = 30;
        d.workYears = 3;
        d.salaryDay = true;
        d.streak = 7;
        Line l = Cheers.today(d, "Arun", new Pick(new Random(1)));
        clean("today", l);
        assertTrue(l.en.contains("Happy birthday Arun") && l.en.contains("30") && l.en.contains("3 years") && l.en.toLowerCase().contains("salary day") && l.en.contains("7 days"));
        d.workYears = 0;
        clean("anniversary unknown year", Cheers.today(d, "", new Pick(new Random(1))));
        assertTrue(Cheers.streakWorthy(7) && Cheers.streakWorthy(30) && !Cheers.streakWorthy(8));
        assertEquals("06-15", Cheers.anniversary("my work anniversary is 15 june"));
        assertEquals("2021-06-15", Cheers.anniversary("my work anniversary is june 15 2021"));
        assertEquals("2019-06-05", Cheers.anniversary("i joined my company on 5 june 2019"));
        assertNull(Cheers.anniversary("my work anniversary is soon"));
        assertEquals(3, FriendNudges.workYears("2023-11-13", TODAY));
        assertEquals(0, FriendNudges.workYears("11-13", TODAY));
        assertEquals(-1, FriendNudges.workYears("11-14", TODAY));
    }

    // ------------------------------------------------------------------ the check-in answer

    @Test
    public void dayAnswersAreMetLikeAPerson() {
        String[] answers = {"it was a great day, we shipped the release", "terrible, my boss shouted at me and i missed lunch", "nothing much", "okay i guess",
                "tiring but fine", "i have an interview tomorrow and i'm a bit nervous", "my mother is in hospital, it was a hard day", "நல்ல நாள், சந்தோஷமா இருந்தது"};
        for (String a : answers) {
            for (int hour : new int[] {21, 23}) {
                DayReaction.Result r = DayReaction.react(a, "Arun", hour, TODAY, new Pick(new Random(a.length())));
                clean(a, r.line);
            }
        }
        DayReaction.Result r = DayReaction.react("long day, but i have an interview tomorrow", "Arun", 21, TODAY, new Pick(new Random(1)));
        assertEquals(1, r.events.size());
        assertTrue(r.line.en.contains("good luck with your interview tomorrow"));
        assertTrue(DayReaction.react("terrible day, my boss shouted at me, i am so tired", "", 21, TODAY, new Pick(new Random(1))).line.en.toLowerCase().matches(".*(sorry|rough|heavy|slog).*"));
        assertTrue(DayReaction.react("it was a wonderful day", "", 21, TODAY, new Pick(new Random(1))).line.en.toLowerCase().matches(".*(glad|good|nice).*"));
        assertTrue(DayReaction.react("fine", "", 23, TODAY, new Pick(new Random(1))).line.en.contains("sleep"));
    }

    // ------------------------------------------------------------------ chat

    @Test
    public void chatKnowsTheUser() {
        FriendChat.Know k = new FriendChat.Know();
        k.name = "Arun";
        k.facts = Arrays.asList("my favourite food is dosa", "i love cricket", "my car is parked on level 2");
        k.today = TODAY;
        k.hour = 20;
        for (int seed = 0; seed < 8; seed++) {
            clean("opener", FriendChat.opener(k, seed % 2 == 0, new Pick(new Random(seed))));
        }
        assertNotNull(FriendChat.interest(k.facts, new Pick(new Random(1))));
        assertNull(FriendChat.interest(Arrays.asList("my car is parked on level 2"), new Pick(new Random(1))));
        long now = TODAY.atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        k.upcoming = new ArrayList<>(Arrays.asList(LifeEvents.keep(LifeEvents.extract("i have an interview tomorrow", TODAY), TODAY, now)));
        boolean asked = false;
        for (int seed = 0; seed < 20; seed++) asked |= FriendChat.opener(k, false, new Pick(new Random(seed * 7919L + 13))).en.contains("interview");
        assertTrue("never mentioned the interview", asked);
    }

    @Test
    public void chatTurnsAreHuman() {
        String[] said = {"i went to the beach and it was lovely", "my boss is being difficult", "nothing", "i watched a movie", "i'm so tired of this", "i got promoted"};
        for (String s : said) {
            for (int turn = 1; turn <= 4; turn++) clean(s, FriendChat.respond(s, "Arun", turn, new Pick(new Random(turn))));
        }
        clean("wrap", FriendChat.wrapUp("Arun", new Pick(new Random(1))));
        clean("bye", FriendChat.goodbye("bye", "Arun", new Pick(new Random(1))));
        assertTrue(FriendChat.goodbye("good night", "Arun", new Pick(new Random(1))).en.contains("Good night"));
        assertTrue(FriendChat.endsChat("that's enough") && FriendChat.endsChat("ok bye") && FriendChat.endsChat("no"));
        assertFalse(FriendChat.endsChat("i went to the beach"));
        assertTrue(FriendChat.looksLikeCommand("call amma") && FriendChat.looksLikeCommand("what time is it") && !FriendChat.looksLikeCommand("my boss is difficult"));
    }

    @Test
    public void modelTextIsMadeSafeToSpeak() {
        assertNull(FriendChat.cleanAi(null));
        assertNull(FriendChat.cleanAi("  "));
        assertEquals("That sounds fun! What did you see?", FriendChat.cleanAi("**That sounds fun!** What did you see?"));
        assertFalse(FriendChat.cleanAi("Sure thing, sir, tell me more.").toLowerCase().contains("sir"));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 40; i++) sb.append("This is a long sentence. ");
        assertTrue(FriendChat.cleanAi(sb.toString()).length() <= 260);
        FriendChat.Know k = new FriendChat.Know();
        k.name = "Arun";
        k.facts = Arrays.asList("i love cricket");
        String sys = FriendChat.aiSystem(k, true);
        assertTrue(sys.contains("Tamil") && sys.contains("Arun") && sys.contains("never say 'sir'") && sys.contains("cricket"));
    }

    // ------------------------------------------------------------------ tone

    @Test
    public void toneRestylesEnglishOnly() {
        String normal = "I'm sorry you're tired. That's rough, but it's okay to rest. Hey, tell me more!";
        assertEquals(normal, Tone.apply(normal, Tone.Level.NORMAL));
        String formal = Tone.apply(normal, Tone.Level.FORMAL);
        assertTrue(formal, formal.startsWith("I am sorry you are tired. That is rough"));
        assertFalse(formal, formal.contains("!"));
        assertFalse(formal, formal.contains("Hey"));
        assertEquals("I'm happy. You're here.", Tone.apply("I am happy. You are here.", Tone.Level.CASUAL));
        assertEquals("Hello, how do you do?", Tone.apply("Hey, how do you do?", Tone.Level.FORMAL));
        assertEquals("I have saved it", Tone.apply("I've saved it", Tone.Level.FORMAL));
        assertEquals("I've saved it", Tone.apply("I have saved it", Tone.Level.CASUAL));
        assertEquals(Tone.Level.CASUAL, Tone.step(Tone.Level.NORMAL, 1));
        assertEquals(Tone.Level.NORMAL, Tone.step(Tone.Level.FORMAL, 1));
        assertEquals(Tone.Level.FORMAL, Tone.step(Tone.Level.FORMAL, -1));
        assertEquals("Kutty", Tone.nick("kutty"));
        assertEquals("AK", Tone.nick("AK"));
        assertNull(Tone.nick("sir"));
        assertNull(Tone.nick("later"));
        assertNull(Tone.nick("when you are free"));
        assertTrue(Tone.banned("Sir"));
    }

    // ------------------------------------------------------------------ rate limits and gates

    @Test
    public void budgetStopsNagging() {
        long h = 3_600_000L;
        long now = 100 * 24 * h;
        List<String> hist = new ArrayList<>();
        assertTrue(Budget.allowed(hist, Budget.Kind.FOLLOW_UP, now));
        hist = Budget.record(hist, Budget.Kind.FOLLOW_UP, now);
        assertFalse("not twice within three hours", Budget.allowed(hist, Budget.Kind.OCCASION, now + h));
        assertTrue(Budget.allowed(hist, Budget.Kind.OCCASION, now + 4 * h));
        assertFalse("a kind rests for its own period", Budget.allowed(hist, Budget.Kind.FOLLOW_UP, now + 10 * h));
        hist = Budget.record(hist, Budget.Kind.OCCASION, now + 4 * h);
        assertFalse("two a day at most", Budget.allowed(hist, Budget.Kind.STRETCH, now + 8 * h));
        assertTrue(Budget.allowed(hist, Budget.Kind.STRETCH, now + 25 * h));
        assertFalse("a clock gone backwards doesn't open the gate", Budget.allowed(Budget.record(new ArrayList<>(), Budget.Kind.STRETCH, now), Budget.Kind.STRETCH, now - 10 * h));
        assertEquals(1, Budget.record(Budget.record(new ArrayList<>(), Budget.Kind.STRETCH, 0), Budget.Kind.STRETCH, 30 * 24 * h).size());
    }

    @Test
    public void gateKeepsQuietWhenBusy() {
        GateRules.State s = new GateRules.State();
        assertNull(GateRules.blocker(s, false));
        for (String why : new String[] {"call", "driving", "busy", "focus", "auto-reply", "dnd", "not idle"}) {
            s = new GateRules.State();
            switch (why) {
                case "call": s.inCall = true; break;
                case "driving": s.driving = true; break;
                case "busy": s.busy = true; break;
                case "focus": s.focus = true; break;
                case "auto-reply": s.autoReply = true; break;
                case "dnd": s.dnd = true; break;
                default: s.notIdle = true;
            }
            assertEquals(why, GateRules.blocker(s, false));
            assertEquals(why + " blocks even the night nudge", why, GateRules.blocker(s, true));
        }
        s = new GateRules.State();
        s.hour = 2;
        assertEquals("night", GateRules.blocker(s, false));
        assertNull("the late-night nudge itself may use the night", GateRules.blocker(s, true));
        s.hour = 23;
        assertEquals("night", GateRules.blocker(s, false));
        s.hour = 7;
        assertNull(GateRules.blocker(s, false));
    }

    @Test
    public void stretchNeedsAnUnbrokenRun() {
        long m = 60_000L;
        long t = 1_000_000_000L;
        long since = Stretch.onSince(0, 0, t, true);
        assertEquals(t, since);
        for (int i = 1; i <= 5; i++) since = Stretch.onSince(since, t + (i - 1) * 30 * m, t + i * 30 * m, true);
        assertEquals(t, since);
        assertFalse(Stretch.due(since, t + 150 * m));
        assertTrue(Stretch.due(since, t + 181 * m));
        assertEquals(3, Stretch.hours(since, t + 190 * m));
        assertEquals("screen off breaks the run", 0, Stretch.onSince(since, t, t + 30 * m, false));
        assertEquals("a long gap between checks breaks it", t + 200 * m, Stretch.onSince(since, t + 100 * m, t + 200 * m, true));
        clean("night", NudgeText.lateNight("Arun", new Pick(new Random(1))));
        clean("stretch", NudgeText.stretch("Arun", 3, new Pick(new Random(1))));
        clean("stretch1", NudgeText.stretch("", 1, new Pick(new Random(2))));
    }
}
