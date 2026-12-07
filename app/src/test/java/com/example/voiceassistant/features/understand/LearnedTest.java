package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LearnedTest {
    private static final class Mem implements Learned.Backing {
        String json = "";

        @Override
        public String read() {
            return json;
        }

        @Override
        public void write(String j) {
            json = j;
        }
    }

    @Test
    public void aPhraseThatEndsLikeItsCommandTeachesTheBeginning() {
        Learned l = new Learned(new Mem());
        assertTrue(l.learn("buzz ravi", "call ravi"));
        assertEquals("call ravi", l.apply("buzz ravi"));
        assertEquals("call priya", l.apply("buzz priya"));
        assertEquals("call shiv kumar", l.apply("Buzz Shiv Kumar"));
        assertNull(l.apply("buzzing ravi"));
        assertNull(l.apply("call ravi"));
    }

    @Test
    public void otherPhrasesAreLearnedWhole() {
        Learned l = new Learned(new Mem());
        assertTrue(l.learn("what is up with my day", "brief me"));
        assertEquals("brief me", l.apply("what is up with my day"));
        assertNull(l.apply("what is up with my money"));
    }

    @Test
    public void phrasingsWithOpenPartsWorkForOtherValues() {
        Learned l = new Learned(new Mem());
        assertTrue(l.learnPattern("get {name} on the phone", "call {name}"));
        assertEquals("call priya", l.apply("get priya on the phone"));
        assertEquals("call shiv kumar", l.apply("get shiv kumar on the phone"));
        assertNull(l.apply("get the phone"));
        assertFalse(l.learnPattern("{name}", "call {name}"));
        assertFalse(l.learnPattern("get {name} on the phone", "call {who}"));
    }

    @Test
    public void survivesARestartAndCanBeForgotten() {
        Mem mem = new Mem();
        Learned a = new Learned(mem);
        a.learn("buzz ravi", "call ravi");
        a.learn("my usual morning thing", "brief me");
        Learned b = new Learned(mem);
        assertEquals(2, b.size());
        assertEquals("call amma", b.apply("buzz amma"));
        b.clear();
        assertEquals(0, new Learned(mem).size());
        assertNull(b.apply("buzz amma"));
    }

    @Test
    public void nothingToLearnFromSamePhraseOrJunk() {
        Learned l = new Learned(new Mem());
        assertFalse(l.learn("call ravi", "call ravi"));
        assertFalse(l.learn("", "call ravi"));
        assertFalse(l.learn("buzz", ""));
        assertEquals(0, l.size());
    }

    @Test
    public void brokenStoreIsIgnored() {
        Mem mem = new Mem();
        mem.json = "garbage without tabs\nE\tonlytwo";
        assertEquals(0, new Learned(mem).size());
    }
}
