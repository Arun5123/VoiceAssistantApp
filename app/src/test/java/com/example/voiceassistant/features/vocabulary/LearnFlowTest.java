package com.example.voiceassistant.features.vocabulary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import com.example.voiceassistant.utils.Conversation;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Conversation tests for learning, listing and forgetting words. Nothing leaves the in-memory book. */
public class LearnFlowTest {
    /** A scripted user (like assist.FakeConversation, which the feature kit doesn't compile). */
    static final class Fake implements Conversation {
        final List<String> said = new ArrayList<>();
        private Reply pending;
        private String original;

        boolean user(String text) {
            original = text;
            Reply p = pending;
            pending = null;
            return p != null && p.handle(text.toLowerCase());
        }

        String last() { return said.isEmpty() ? "" : said.get(said.size() - 1); }
        boolean waiting() { return pending != null; }

        @Override public Context context() { return null; }
        @Override public boolean tamil() { return false; }
        @Override public String t(String tamil, String english) { return english; }
        @Override public void reply(String text) { said.add(text); }
        @Override public void say(String text, boolean keep, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void progress(String text, Runnable after) { said.add(text); if (after != null) after.run(); }
        @Override public void ask(String q, Reply handler) { said.add(q); pending = handler; }
        @Override public void launchAndEnd(boolean launched, String message) { said.add(message); }
        @Override public String original() { return original; }
        @Override public boolean isYes(String r) { return r.matches("(?i).*\\b(yes|yeah|ok|okay|sure|right|correct|do it|go ahead)\\b.*") && !isNo(r); }
        @Override public boolean isNo(String r) { return r.matches("(?i).*\\b(no|nope|cancel|don't|stop|not now)\\b.*"); }
    }

    /** The store without Android. */
    static final class Book implements WordBook {
        final CustomWords words = new CustomWords(null);
        List<String> auto = Collections.emptyList();

        @Override public List<String> words() { return words.all(); }
        @Override public CustomWords.Added add(String word) { return words.add(word); }
        @Override public CustomWords.Added replace(String old, String word) { return words.replace(old, word); }
        @Override public String find(String word) { return words.find(word); }
        @Override public String remove(String word) { return words.remove(word); }
        @Override public List<String> automatic() { return auto; }
    }

    @Test
    public void learnsAndConfirmsSpelling() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "Thiruvalluvar");
        assertEquals("Got it: Thiruvalluvar, spelled T, H, I, R, U, V, A, L, L, U, V, A, R. Is that right?", c.last());
        assertEquals(Arrays.asList("Thiruvalluvar"), book.words());
        assertTrue(c.user("yes"));
        assertEquals("Great, I'll listen out for Thiruvalluvar from now on.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void noThenSpelledLettersFixTheWord() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "Kaushik");
        assertTrue(c.user("no"));
        assertEquals("Please spell it for me, letter by letter.", c.last());
        assertTrue(c.user("k o u s h i k"));
        assertEquals("Thanks. I've saved it as Koushik: K, O, U, S, H, I, K.", c.last());
        assertEquals(Arrays.asList("Koushik"), book.words());
    }

    @Test
    public void spellingInTheAnswerFixesAtOnce() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "Kaushik");
        assertTrue(c.user("no it's k o u s h i k"));
        assertEquals(Arrays.asList("Koushik"), book.words());
    }

    @Test
    public void giveUpOnSpellingKeepsTheWord() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "Kaushik");
        c.user("no");
        assertTrue(c.user("never mind"));
        assertEquals("Okay, I'll keep it as Kaushik.", c.last());
        assertEquals(Arrays.asList("Kaushik"), book.words());
    }

    @Test
    public void unrelatedReplyRunsAsNewCommand() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "Kaushik");
        assertFalse(c.user("what's the weather like in chennai today"));
        assertEquals(Arrays.asList("Kaushik"), book.words());
    }

    @Test
    public void knownWordIsNotLearnedTwice() {
        Fake c = new Fake();
        Book book = new Book();
        book.add("Kaushik");
        LearnFlow.learn(c, book, "kaushik");
        assertEquals("I already know Kaushik: K, A, U, S, H, I, K.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void spelledCommandLearnsTheJoinedWord() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.learn(c, book, "k a u s h i k");
        assertEquals(Arrays.asList("Kaushik"), book.words());
    }

    @Test
    public void askWhichWordThenLearn() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.ask(c, book);
        assertTrue(c.waiting());
        assertTrue(c.user("Ezhilarasi"));
        assertEquals("Got it: Ezhilarasi, spelled E, Z, H, I, L, A, R, A, S, I. Is that right?", c.last());
        assertEquals(Arrays.asList("Ezhilarasi"), book.words());
    }

    @Test
    public void askWhichWordThenNo() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.ask(c, book);
        assertTrue(c.user("no"));
        assertEquals("Okay, maybe later.", c.last());
        assertTrue(book.words().isEmpty());
    }

    @Test
    public void askWhichWordThenNewRequest() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.ask(c, book);
        assertFalse(c.user("set an alarm for six in the morning"));
        assertTrue(book.words().isEmpty());
    }

    @Test
    public void listsTaughtAndAutomaticWords() {
        Fake c = new Fake();
        Book book = new Book();
        book.add("Thiruvalluvar");
        book.add("Kaushik");
        book.auto = Arrays.asList("Jarvis", "Amma", "Ravi Kumar", "WhatsApp");
        LearnFlow.list(c, book);
        assertEquals("You've taught me 2 words: Kaushik and Thiruvalluvar. I also listen out for 3 names from your"
                + " contacts, apps and lists, like Amma, Ravi Kumar and WhatsApp.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void listsAtMostTen() {
        Fake c = new Fake();
        Book book = new Book();
        for (int i = 0; i < 12; i++) book.add("Name" + (char) ('a' + i));
        LearnFlow.list(c, book);
        assertTrue(c.last(), c.last().startsWith("You've taught me 12 words: Namel, Namek,"));
        assertTrue(c.last(), c.last().contains(", and 2 more."));
    }

    @Test
    public void emptyListOffersToTeach() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.list(c, book);
        assertEquals("You haven't taught me any words yet. Want to teach me one now?", c.last());
        assertTrue(c.user("yes"));
        assertEquals("Sure. Which name or word should I learn? You can also spell it letter by letter.", c.last());
        assertTrue(c.user("Kaushik"));
        assertEquals(Arrays.asList("Kaushik"), book.words());
    }

    @Test
    public void forgetAsksFirst() {
        Fake c = new Fake();
        Book book = new Book();
        book.add("Kaushik");
        LearnFlow.forget(c, book, "kaushik");
        assertEquals("Shall I forget Kaushik?", c.last());
        assertEquals(1, book.words().size());
        assertTrue(c.user("no"));
        assertEquals(1, book.words().size());

        LearnFlow.forget(c, book, "kaushik");
        assertTrue(c.user("yes"));
        assertEquals("Okay, I've forgotten Kaushik.", c.last());
        assertTrue(book.words().isEmpty());
    }

    @Test
    public void forgetUnknownWord() {
        Fake c = new Fake();
        Book book = new Book();
        LearnFlow.forget(c, book, "ravi");
        assertTrue(c.last(), c.last().startsWith("I haven't learned Ravi."));
        assertFalse(c.waiting());
    }

    @Test
    public void forgetIgnoresUnrelatedReply() {
        Fake c = new Fake();
        Book book = new Book();
        book.add("Kaushik");
        LearnFlow.forget(c, book, "kaushik");
        assertFalse(c.user("call amma"));
        assertEquals(1, book.words().size());
    }
}
