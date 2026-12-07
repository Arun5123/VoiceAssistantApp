package com.example.voiceassistant.features.games;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class GameIntentTest {

    private static GameIntent.Kind kind(String s) {
        GameIntent g = GameIntent.parse(s, false);
        return g == null ? null : g.kind;
    }

    @Test
    public void quizPhrases() {
        assertEquals(GameIntent.Kind.QUIZ, kind("let's play a quiz"));
        assertEquals(GameIntent.Kind.QUIZ, kind("quiz me"));
        assertEquals(GameIntent.Kind.QUIZ, kind("start a quiz please"));
        assertEquals(GameIntent.Kind.QUIZ, kind("how about a quiz"));
        GameIntent sci = GameIntent.parse("quiz me on science", false);
        assertEquals("science", sci.topic);
        assertFalse(sci.tamilContent);
        assertEquals("india", GameIntent.parse("quiz me on india", false).topic);
        assertEquals("tamilnadu", GameIntent.parse("quiz me on tamil nadu", false).topic);
        assertEquals("tamilnadu", GameIntent.parse("tamil nadu quiz", false).topic);
        assertTrue(GameIntent.parse("tamil quiz", false).tamilContent);
        assertTrue(GameIntent.parse("let's do a quiz in tamil", false).tamilContent);
        GameIntent cricket = GameIntent.parse("quiz me on cricket", false);
        assertTrue(cricket.unknownTopic);
        assertEquals("cricket", cricket.topic);
    }

    @Test
    public void notAQuiz() {
        assertNull(kind("what is a quiz"));
        assertNull(kind("open the quiz app"));
        assertNull(kind("stop the quiz"));
        assertNull(kind("search for quiz questions on google"));
    }

    @Test
    public void riddlesAndGiveUp() {
        assertEquals(GameIntent.Kind.RIDDLE, kind("tell me a riddle"));
        assertEquals(GameIntent.Kind.RIDDLE, kind("another riddle"));
        assertEquals(GameIntent.Kind.RIDDLE, kind("ask me a puzzle"));
        assertNull(kind("crossword puzzle"));
        assertNull(kind("give up"));        // nothing open
        assertEquals(GameIntent.Kind.GIVE_UP, GameIntent.parse("i give up", true).kind);
        assertEquals(GameIntent.Kind.GIVE_UP, GameIntent.parse("tell me the answer", true).kind);
        assertEquals(GameIntent.Kind.GIVE_UP, GameIntent.parse("give up", true).kind);
    }

    @Test
    public void chance() {
        assertEquals(GameIntent.Kind.COIN, kind("flip a coin"));
        assertEquals(GameIntent.Kind.COIN, kind("toss a coin"));
        assertEquals(GameIntent.Kind.COIN, kind("heads or tails"));
        GameIntent d = GameIntent.parse("roll a dice", false);
        assertEquals(GameIntent.Kind.DICE, d.kind);
        assertEquals(1, d.count);
        assertEquals(6, d.sides);
        assertEquals(2, GameIntent.parse("roll two dice", false).count);
        assertEquals(3, GameIntent.parse("roll 3 dice", false).count);
        assertEquals(20, GameIntent.parse("roll a d20", false).sides);
        assertEquals(1, GameIntent.parse("roll the dice", false).count);

        GameIntent r = GameIntent.parse("random number between 1 and 50", false);
        assertEquals(GameIntent.Kind.RANDOM, r.kind);
        assertEquals(1, r.lo);
        assertEquals(50, r.hi);
        GameIntent r2 = GameIntent.parse("pick a number between ten and twenty", false);
        assertEquals(GameIntent.Kind.RANDOM, r2.kind);
        assertEquals(10, r2.lo);
        assertEquals(20, r2.hi);
        GameIntent r3 = GameIntent.parse("give me a random number", false);
        assertEquals(1, r3.lo);
        assertEquals(100, r3.hi);
        assertEquals(9, GameIntent.parse("random number under 10", false).hi);
    }

    @Test
    public void pickOne() {
        GameIntent p = GameIntent.parse("pick one: tea or coffee", false);
        assertEquals(GameIntent.Kind.PICK, p.kind);
        assertEquals(Arrays.asList("tea", "coffee"), p.choices);
        assertEquals(Arrays.asList("dosa", "idli", "pongal"),
                GameIntent.parse("choose between dosa, idli and pongal", false).choices);
        assertEquals(Arrays.asList("red", "blue"), GameIntent.parse("pick one red or blue", false).choices);
        assertEquals(Arrays.asList("masala dosa", "pongal"),
                GameIntent.parse("choose between masala dosa and pongal", false).choices);
        assertNull(kind("pick up the phone"));
    }

    @Test
    public void rockPaperScissors() {
        GameIntent g = GameIntent.parse("let's play rock paper scissors", false);
        assertEquals(GameIntent.Kind.RPS, g.kind);
        assertEquals(-1, g.move);
        assertEquals(Chance.PAPER, GameIntent.parse("rock paper scissors i choose paper", false).move);
        assertEquals(GameIntent.Kind.RPS, kind("stone paper scissors"));
    }

    @Test
    public void menuAndGuess() {
        assertEquals(GameIntent.Kind.MENU, kind("let's play a game"));
        assertEquals(GameIntent.Kind.MENU, kind("can we play a game"));
        assertEquals(GameIntent.Kind.MENU, kind("what games can you play"));
        assertEquals(GameIntent.Kind.GUESS, kind("guess the number"));
        assertEquals(GameIntent.Kind.GUESS, kind("let's play a number guessing game"));
        assertNull(kind("play free fire game"));
        assertEquals(GameIntent.Kind.QUIZ, GameIntent.menuChoice("the quiz"));
        assertEquals(GameIntent.Kind.RIDDLE, GameIntent.menuChoice("riddles"));
        assertEquals(GameIntent.Kind.RPS, GameIntent.menuChoice("rock paper scissors"));
        assertEquals(GameIntent.Kind.MENU, GameIntent.menuChoice("you choose"));
        assertNull(GameIntent.menuChoice("what's the weather"));
    }

    @Test
    public void stories() {
        GameIntent s = GameIntent.parse("tell me a story", false);
        assertEquals(GameIntent.Kind.STORY, s.kind);
        assertFalse(s.tamilContent);
        assertTrue(GameIntent.parse("tell me a tamil story", false).tamilContent);
        assertTrue(GameIntent.parse("a bedtime story", false).bedtime);
        assertEquals("friendship", GameIntent.parse("tell me a story about friendship", false).topic);
        assertNull(kind("what's the story"));
        assertNull(kind("show my whatsapp story"));
        assertNull(kind("latest news stories"));
        assertNull(kind("toy story"));
    }

    @Test
    public void factsQuotesMotivation() {
        assertEquals(GameIntent.Kind.FACT, kind("tell me a fun fact"));
        assertEquals(GameIntent.Kind.FACT, kind("what's a fun fact"));
        assertEquals(GameIntent.Kind.FACT, kind("another fact"));
        assertEquals(GameIntent.Kind.FACT, kind("tell me something interesting"));
        assertNull(kind("is it a fact that the earth is round"));
        GameIntent q = GameIntent.parse("quote of the day", false);
        assertEquals(GameIntent.Kind.QUOTE, q.kind);
        assertTrue(q.daily);
        assertEquals(GameIntent.Kind.QUOTE, kind("tell me an inspirational quote"));
        assertEquals(GameIntent.Kind.QUOTE, kind("give me a quote"));
        assertNull(kind("stock quote for infosys"));
        assertNull(kind("give me a quote by einstein"));
        assertEquals(GameIntent.Kind.MOTIVATE, kind("motivate me"));
        assertEquals(GameIntent.Kind.MOTIVATE, kind("cheer me up"));
        assertEquals(GameIntent.Kind.MOTIVATE, kind("i need some motivation"));
        assertNull(kind("what is motivation"));
    }

    @Test
    public void moods() {
        assertEquals("sad", GameIntent.parse("i'm feeling sad", false).mood);
        assertEquals("bored", GameIntent.parse("i am bored", false).mood);
        assertEquals("bored", GameIntent.parse("so bored", false).mood);
        assertEquals("tired", GameIntent.parse("i'm so tired", false).mood);
        assertEquals("tired", GameIntent.parse("i feel exhausted", false).mood);
        assertEquals("stressed", GameIntent.parse("i'm really stressed", false).mood);
        assertEquals("lonely", GameIntent.parse("i feel lonely", false).mood);
        assertNull(kind("i'm not sad"));
        assertNull(kind("i'm low on battery"));
        assertNull(kind("i feel sad and want to die"));
        assertNull(kind("i want to kill myself"));
    }

    @Test
    public void leavesOtherCommandsAlone() {
        for (String s : new String[]{"what time is it", "call amma", "set a timer for 5 minutes", "what's the weather",
                "play some music", "remind me to drink water", "who is the prime minister of india",
                "open youtube", "send a message to ravi", "turn on the torch", "tell me a joke", "good night"}) {
            assertNull(s, GameIntent.parse(s, false));
        }
        assertNotNull(GameIntent.parse("jarvis flip a coin please", false));
    }

    @Test
    public void reviewNarrowing() {
        assertNull(kind("did you know my name"));
        assertEquals(GameIntent.Kind.FACT, kind("did you know"));
        assertNull(kind("write a motivation letter"));
        assertEquals(GameIntent.Kind.MOTIVATE, kind("motivate me"));
        assertFalse(Riddles.isGiveUp("tell me the weather"));
        assertTrue(Riddles.isGiveUp("just tell me"));
        assertTrue(AnswerMatcher.looksLikeCommand("what time is it"));
        assertTrue(AnswerMatcher.looksLikeCommand("call amma"));
        assertFalse(AnswerMatcher.looksLikeCommand("a candle"));
        assertFalse(AnswerMatcher.looksLikeCommand("b"));
    }
}
