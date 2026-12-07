package com.example.voiceassistant.features.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MemoryTest {
    private static MemoryParser.Parsed p(String s) {
        return MemoryParser.parse(s);
    }

    @Test
    public void storePhrasings() {
        assertEquals(MemoryParser.Kind.STORE, p("remember that my car is parked on level 2 slot 14").kind);
        assertEquals("my car is parked on level 2 slot 14", p("remember that my car is parked on level 2 slot 14").text);
        assertEquals("my locker number is 4521", p("remember my locker number is 4521").text);
        assertEquals("i parked at level 3", p("remember i parked at level 3").text);
        assertEquals(MemoryParser.Kind.STORE_ASK, p("remember where i parked").kind);
        assertEquals(MemoryParser.Kind.STORE, p("remember where i parked my car is on level 2").kind);
    }

    @Test
    public void recallPhrasings() {
        assertEquals(MemoryParser.Kind.RECALL_PARKING, p("where did i park").kind);
        assertEquals(MemoryParser.Kind.RECALL_PARKING, p("where did i park my car").kind);
        assertEquals(MemoryParser.Kind.RECALL_PARKING, p("where did i park the car").kind);
        assertEquals(MemoryParser.Kind.RECALL_IF_KNOWN, p("what is my locker number").kind);
        assertEquals("locker number", p("what is my locker number").text);
        assertEquals(MemoryParser.Kind.LIST, p("what do you remember").kind);
        assertEquals("car", p("what do you remember about my car").text);
        assertEquals(MemoryParser.Kind.FORGET, p("forget my locker number").kind);
        assertEquals(MemoryParser.Kind.FORGET_ALL, p("forget everything").kind);
        assertEquals(MemoryParser.Kind.RECALL, p("do you remember my locker number").kind);
    }

    @Test
    public void notesStayWithBuiltIn() {
        assertNull(p("note down buy milk"));
        assertNull(p("take a note"));
        assertNull(p("read my notes"));
        assertNull(p("remind me to call amma"));
        assertNull(p("what is the time"));
    }

    @Test
    public void retrievalAndSecondPerson() {
        MemoryBook b = new MemoryBook();
        b.add("my car is parked on level 2 slot 14", 1);
        b.add("my locker number is 4521", 2);
        int i = b.best("where i parked car", 0.5f);
        assertEquals("my car is parked on level 2 slot 14", b.all().get(i).text);
        assertEquals("Your car is parked on level 2 slot 14", MemoryBook.secondPerson(b.all().get(i).text));
        assertEquals("my locker number is 4521", b.all().get(b.best("locker number", 0.75f)).text);
        assertEquals(-1, b.best("battery level", 0.75f));
        assertEquals(-1, b.best("name", 0.75f));
        assertEquals(1, b.about("car").size());
    }

    @Test
    public void newFactReplacesSameSubject() {
        MemoryBook b = new MemoryBook();
        b.add("my car is parked on level 2", 1);
        assertEquals("my car is parked on level 2", b.add("my car is parked at the mall", 2));
        assertEquals(1, b.all().size());
        b.add("i parked at level 1", 3);
        assertEquals("i parked at level 4", b.add("i parked at level 4", 4) == null ? null : "i parked at level 4");
        assertEquals(2, b.all().size());
    }

    @Test
    public void pronounSwap() {
        assertEquals("You are allergic to peanuts", MemoryBook.secondPerson("i am allergic to peanuts"));
        assertEquals("You parked at level 3", MemoryBook.secondPerson("i parked at level 3"));
        assertEquals("You're vegetarian", MemoryBook.secondPerson("i'm vegetarian"));
    }

    @Test
    public void whereFollowUp() {
        assertEquals("Where did you park?", MemoryParser.whereQuestion("i parked"));
        assertEquals("Where did you park your car?", MemoryParser.whereQuestion("i parked my car"));
        assertEquals("Where are your keys?", MemoryParser.whereQuestion("my keys are"));
        assertEquals("i parked at level 2 slot 14", MemoryParser.combineWhere("i parked", "level 2 slot 14"));
        assertEquals("my keys are in the drawer", MemoryParser.combineWhere("my keys are", "it's in the drawer"));
        assertTrue(MemoryParser.isEmptyAnswer("never mind"));
        // "Where did you keep it?" answered with a new request: run it, don't save it as the place.
        assertTrue(MemoryParser.isNewCommand("what's the weather today"));
        assertTrue(MemoryParser.isNewCommand("call amma"));
        assertFalse(MemoryParser.isNewCommand("in the top drawer"));
        assertFalse(MemoryParser.isNewCommand("level 2 slot 14"));
        assertFalse(MemoryParser.isNewCommand("on the fridge"));
    }
}
