package com.example.voiceassistant.features.games;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class LogicTest {

    @Test
    public void spokenNumbers() {
        assertEquals(Arrays.asList(42), SpokenNumbers.all("42"));
        assertEquals(Arrays.asList(45), SpokenNumbers.all("forty five"));
        assertEquals(Arrays.asList(65), SpokenNumbers.all("sixty-five"));
        assertEquals(Arrays.asList(100), SpokenNumbers.all("a hundred"));
        assertEquals(Arrays.asList(206), SpokenNumbers.all("two hundred and six"));
        assertEquals(Arrays.asList(1, 50), SpokenNumbers.all("between one and fifty"));
        assertEquals(Arrays.asList(5, 5), SpokenNumbers.all("five five"));
        assertEquals(Arrays.asList(1330), SpokenNumbers.all("one thousand three hundred thirty"));
        assertEquals(Arrays.asList(20, 30), SpokenNumbers.all("twenty and thirty"));
        assertNull(SpokenNumbers.first("no idea"));
        assertEquals(Integer.valueOf(7), SpokenNumbers.first("is it 7"));
    }

    @Test
    public void answerMatcher() {
        String[] planets = {"Venus", "Mars", "Jupiter", "Saturn"};
        assertEquals(1, AnswerMatcher.match("b", null, planets));
        assertEquals(1, AnswerMatcher.match("option b", null, planets));
        assertEquals(1, AnswerMatcher.match("bee", null, planets));
        assertEquals(2, AnswerMatcher.match("c", null, planets));
        assertEquals(2, AnswerMatcher.match("see", null, planets));
        assertEquals(0, AnswerMatcher.match("a", null, planets));
        assertEquals(3, AnswerMatcher.match("d", null, planets));
        assertEquals(1, AnswerMatcher.match("mars", null, planets));
        assertEquals(1, AnswerMatcher.match("i think it's mars", null, planets));
        assertEquals(1, AnswerMatcher.match("2", null, planets));
        assertEquals(1, AnswerMatcher.match("the second one", null, planets));
        assertEquals(3, AnswerMatcher.match("option four", null, planets));
        assertEquals(-1, AnswerMatcher.match("what's the weather today", null, planets));
        // Tamil original
        String[] cities = {"மதுரை", "சென்னை", "கோயம்புத்தூர்", "திருச்சி"};
        assertEquals(1, AnswerMatcher.match("chennai", "சென்னை", cities));
        assertEquals(1, AnswerMatcher.match("chennai only", "சென்னைதான்", cities));
        assertEquals(2, AnswerMatcher.match("c", "சி", cities));
        assertEquals(3, AnswerMatcher.match("four", "நான்கு", cities));
        // numeric options: the number is the answer, letters still work
        String[] bones = {"106", "206", "306", "186"};
        assertEquals(1, AnswerMatcher.match("206", null, bones));
        assertEquals(1, AnswerMatcher.match("two hundred and six", null, bones));
        assertEquals(3, AnswerMatcher.match("d", null, bones));
        String[] spokes = {"12", "16", "24", "32"};
        assertEquals(2, AnswerMatcher.match("24", null, spokes));
        assertEquals(1, AnswerMatcher.match("option 2", null, spokes));
        // spelled-number options
        String[] legs = {"Six", "Eight", "Ten", "Twelve"};
        assertEquals(1, AnswerMatcher.match("8", null, legs));
        assertEquals(1, AnswerMatcher.match("eight", null, legs));
        // last name, near miss
        String[] pms = {"Mahatma Gandhi", "Jawaharlal Nehru", "Sardar Vallabhbhai Patel", "Rajendra Prasad"};
        assertEquals(1, AnswerMatcher.match("nehru", null, pms));
        String[] sats = {"Rohini", "Aryabhata", "Bhaskara", "INSAT"};
        assertEquals(1, AnswerMatcher.match("aryabhatta", null, sats));
        String[] cholas = {"Rajendra Chola", "Raja Raja Chola the first", "Karikala Chola", "Kulothunga Chola"};
        assertEquals(0, AnswerMatcher.match("first", null, cholas));

        assertTrue(AnswerMatcher.isStop("stop the quiz"));
        assertTrue(AnswerMatcher.isSkip("i don't know"));
        assertTrue(AnswerMatcher.isRepeat("can you repeat"));
        assertFalse(AnswerMatcher.isStop("mars"));
    }

    /** P27: only an answer-shaped reply stays with an open quiz; a real command goes back to the router. */
    @Test
    public void onlyAnswerShapedRepliesStayWithAnOpenQuiz() {
        String[] metals = {"Gold", "Silver", "Copper", "Diamond"};
        assertTrue(AnswerMatcher.isAnswerShaped("b", metals));
        assertTrue(AnswerMatcher.isAnswerShaped("the second one", metals));
        assertTrue(AnswerMatcher.isAnswerShaped("the third one", metals));
        assertTrue(AnswerMatcher.isAnswerShaped("i think it's gold", metals));
        assertTrue(AnswerMatcher.isAnswerShaped("diamond", metals));
        assertFalse(AnswerMatcher.isAnswerShaped("what's the gold rate today", metals));
        assertFalse(AnswerMatcher.isAnswerShaped("call amma", metals));
        assertFalse(AnswerMatcher.isAnswerShaped("set an alarm for 6 am", metals));
        assertFalse(AnswerMatcher.isAnswerShaped("what's the news today", metals));

        String[] numbers = {"5", "6", "7", "8"};
        assertTrue(AnswerMatcher.isAnswerShaped("5", numbers));
        assertTrue(AnswerMatcher.isAnswerShaped("option three", numbers));
        assertFalse(AnswerMatcher.isAnswerShaped("meet at 5 pm", numbers));
        assertFalse(AnswerMatcher.isAnswerShaped("remind me to pay the electricity bill at 5 pm", numbers));

        String[] bones = {"106", "206", "306", "186"};
        assertTrue(AnswerMatcher.isAnswerShaped("two hundred and six", bones));
    }

    @Test
    public void quizBankIsSound() {
        assertTrue(QuizBank.ENGLISH.size() >= 60);
        assertTrue(QuizBank.TAMIL.size() >= 30);
        Set<String> seen = new HashSet<>();
        for (List<QuizQuestion> bank : Arrays.asList(QuizBank.ENGLISH, QuizBank.TAMIL)) {
            for (QuizQuestion q : bank) {
                assertTrue("duplicate " + q.question, seen.add(q.question));
                assertEquals(q.question, 4, new HashSet<>(Arrays.asList(q.options)).size());
                // every option must be reachable by its own text
                for (int i = 0; i < 4; i++) {
                    boolean tamil = !AnswerMatcher.TextIs.ascii(q.options[i]);
                    int got = tamil ? AnswerMatcher.match("", q.options[i], q.options)
                            : AnswerMatcher.match(q.options[i].toLowerCase(), null, q.options);
                    assertEquals(q.question + " / " + q.options[i], i, got);
                }
            }
        }
        for (QuizQuestion q : QuizBank.TAMIL) assertFalse(q.question, AnswerMatcher.TextIs.ascii(q.question));
        for (String t : new String[]{"science", "india", "tamilnadu", "world", "general"}) {
            int n = 0;
            for (QuizQuestion q : QuizBank.ENGLISH) if (q.topic.equals(t)) n++;
            assertTrue(t, n >= 10);
        }
    }

    @Test
    public void quizSession() {
        Random r = new Random(1);
        QuizSession s = QuizSession.create(QuizBank.ENGLISH, "science", false, Collections.emptyList(), r);
        assertEquals(5, s.size());
        for (String q : s.questionTexts()) {
            boolean found = false;
            for (QuizQuestion b : QuizBank.ENGLISH) if (b.question.equals(q) && b.topic.equals("science")) found = true;
            assertTrue(found);
        }
        assertTrue(s.questionText().startsWith("Question 1. "));
        assertTrue(s.questionText().contains(" A: "));
        QuizQuestion q1 = s.current();
        assertTrue(s.answer(q1.answer));
        assertEquals(1, s.score());
        assertFalse(s.answer((s.current().answer + 1) % 4));
        s.answer(-1);
        s.answer(s.current().answer);
        s.answer(s.current().answer);
        assertTrue(s.finished());
        assertEquals(4 - 0, s.score() + 1);
        assertTrue(s.finalText().contains("3 out of 5"));

        // Tamil bank fills an unknown topic from the rest
        QuizSession t = QuizSession.create(QuizBank.TAMIL, "world", true, null, r);
        assertEquals(5, t.size());
        assertTrue(t.questionText().startsWith("கேள்வி 1. "));

        // recent questions are avoided while fresh ones remain
        QuizSession first = QuizSession.create(QuizBank.ENGLISH, "world", false, null, new Random(3));
        QuizSession second = QuizSession.create(QuizBank.ENGLISH, "world", false, first.questionTexts(), new Random(3));
        for (String q : second.questionTexts()) assertFalse(first.questionTexts().contains(q));

        // shuffling keeps the right answer
        QuizQuestion q = QuizBank.ENGLISH.get(1);
        for (int i = 0; i < 20; i++) {
            QuizQuestion sh = q.shuffled(new Random(i));
            assertEquals(q.correctOption(), sh.correctOption());
        }
    }

    @Test
    public void chanceAndRps() {
        Random r = new Random(7);
        for (int i = 0; i < 200; i++) {
            long n = Chance.between(1, 50, r);
            assertTrue(n >= 1 && n <= 50);
            for (int d : Chance.dice(2, 6, r)) assertTrue(d >= 1 && d <= 6);
        }
        assertEquals(5, Chance.between(5, 5, r));
        assertEquals(1, Chance.judge(Chance.ROCK, Chance.SCISSORS));
        assertEquals(1, Chance.judge(Chance.PAPER, Chance.ROCK));
        assertEquals(1, Chance.judge(Chance.SCISSORS, Chance.PAPER));
        assertEquals(-1, Chance.judge(Chance.ROCK, Chance.PAPER));
        assertEquals(0, Chance.judge(Chance.PAPER, Chance.PAPER));
        assertEquals(Chance.ROCK, Chance.parseMove("stone"));
        assertEquals(Chance.SCISSORS, Chance.parseMove("i choose scissors"));
        assertEquals(Chance.PAPER, Chance.parseMove("காகிதம்"));
        assertEquals(-1, Chance.parseMove("rock or paper"));
    }

    @Test
    public void picker() {
        Random r = new Random(2);
        String recent = "";
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 5; i++) {
            int idx = Picker.fresh(5, recent, r);
            assertTrue(seen.add(idx));
            recent = Picker.remember(recent, idx, 4);
        }
        assertEquals("2,3,4", Picker.remember("1,2,3", 4, 3));
        assertEquals(Picker.daily(30, 20000), Picker.daily(30, 20000));
        assertNotEquals(Picker.daily(30, 20000), Picker.daily(30, 20001));
        assertEquals(0, Picker.fresh(1, "0", r));
        assertEquals(1, Picker.fresh(2, "0,x", r));
    }

    @Test
    public void numberGame() {
        NumberGame g = new NumberGame(1, 100, 37);
        assertEquals(NumberGame.Result.HIGHER, g.guess(20));
        assertEquals(NumberGame.Result.LOWER, g.guess(50));
        assertEquals(NumberGame.Result.OUT_OF_RANGE, g.guess(500));
        assertEquals(NumberGame.Result.CORRECT, g.guess(37));
        assertEquals(3, g.tries());
        assertTrue(g.say(NumberGame.Result.CORRECT, 37, false).contains("3 tries"));
        assertTrue(g.say(NumberGame.Result.HIGHER, 20, false).startsWith("Higher than 20"));
    }

    @Test
    public void riddles() {
        assertTrue(Riddles.ALL.size() >= 20);
        Riddles.Riddle egg = Riddles.ALL.get(1);
        assertTrue(egg.isCorrect("an egg", null));
        assertTrue(egg.isCorrect("egg", "முட்டை"));
        assertTrue(egg.isCorrect("", "முட்டைதான்"));
        assertFalse(egg.isCorrect("a stone", "கல்"));
        for (Riddles.Riddle r : Riddles.ALL) {
            assertFalse(r.questionTa, AnswerMatcher.TextIs.ascii(r.questionTa));
            assertTrue(r.questionEn, r.isCorrect(r.answerEn.toLowerCase().replaceAll("[.!:,]", " "), r.answerTa));
        }
        assertTrue(Riddles.isGiveUp("i give up"));
        assertTrue(Riddles.isGiveUp("tell me the answer"));
        assertFalse(Riddles.isGiveUp("a candle"));
        assertTrue(Riddles.isHint("give me a hint"));
        assertEquals("C", Riddles.firstLetter("A candle.", false));
        assertEquals("மெ", Riddles.firstLetter("மெழுகுவர்த்தி.", true));
    }

    @Test
    public void content() {
        assertTrue(Stories.ALL.size() >= 12);
        int bedtime = 0;
        for (Stories.Story s : Stories.ALL) {
            int words = s.en.split("\\s+").length;
            assertTrue(s.titleEn + " " + words, words >= 120 && words <= 180);
            assertTrue(s.titleEn, s.ta.length() > 400);
            assertTrue(s.titleEn, s.en.contains("moral"));
            assertTrue(s.titleEn, s.ta.contains("நீதி"));
            if (s.bedtime) bedtime++;
        }
        assertTrue(bedtime >= 3);
        assertTrue(Stories.byTopic("friendship") >= 0);
        assertTrue(Stories.byTopic("an elephant") >= 0);
        assertEquals(-1, Stories.byTopic("the ramayana"));
        assertTrue(Stories.isGenericTopic("kids"));
        assertFalse(Stories.isGenericTopic("ramayana"));

        assertTrue(Facts.ALL.size() >= 40);
        for (Line f : Facts.ALL) assertFalse(f.english, AnswerMatcher.TextIs.ascii(f.tamil));
        assertTrue(Quotes.ALL.size() >= 30);
        for (Quotes.Quote q : Quotes.ALL) {
            assertFalse(q.whoEn.isEmpty());
            assertTrue(q.spoken(false).endsWith(q.whoEn + "."));
        }
        assertTrue(Pep.MOTIVATION.length >= 10);
        for (String m : new String[]{"sad", "bored", "tired", "stressed", "lonely", "angry", "happy"}) {
            Pep.MoodReply r = Pep.forMood(m);
            assertTrue(r.lines.length >= 2);
        }
        assertEquals(Pep.Offer.QUIZ, Pep.forMood("bored").action);
    }
}
