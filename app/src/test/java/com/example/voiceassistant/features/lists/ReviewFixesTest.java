package com.example.voiceassistant.features.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Cases added in review: general questions and statements must not be stolen by the early pass. */
public class ReviewFixesTest {
    @Test
    public void generalKnowledgeQuestionsAreNotMemory() {
        assertNull(MemoryParser.parse("what do you know about black holes"));
        assertEquals(MemoryParser.Kind.LIST, MemoryParser.parse("what do you know about my car").kind);
        assertEquals(MemoryParser.Kind.RECALL_IF_KNOWN, MemoryParser.parse("do you know my name").kind);
        assertEquals(MemoryParser.Kind.RECALL, MemoryParser.parse("do you remember my locker number").kind);
    }

    @Test
    public void whatIsMyNameNotAnsweredFromAnotherSubject() {
        MemoryBook b = new MemoryBook();
        b.add("my wife's name is priya", 1);
        b.add("my locker number is 4521", 2);
        b.add("i kept my keys in the drawer", 3);
        assertEquals(-1, b.best("name", 0.75f, 0.6f));
        assertEquals("my locker number is 4521", b.all().get(b.best("locker number", 0.75f, 0.6f)).text);
        assertEquals("i kept my keys in the drawer", b.all().get(b.best("where keys", 0.75f, 0.6f)).text);
    }

    @Test
    public void boughtIsOnlyListCommandWhenFlagged() {
        ListCommand c = ListsParser.parse("i bought a new phone");
        assertNotNull(c);
        assertTrue(c.onlyIfListed);
        assertFalse(ListsParser.parse("i bought milk from my shopping list").onlyIfListed);
        assertFalse(ListsParser.parse("mark buy milk as done").onlyIfListed);
    }

    @Test
    public void checkWhetherSomethingFinishedIsNotAListCommand() {
        assertNull(ListsParser.parse("check whether the download finished"));
        assertNotNull(ListsParser.parse("check off milk"));
        assertNotNull(ListsParser.parse("tick off milk as done"));
    }

    @Test
    public void callAsPhrasesThatAreNotNicknames() {
        assertNull(NicknameParser.parse("call raj as i said"));
        assertNull(NicknameParser.parse("call ravi as we agreed"));
        assertEquals(NicknameParser.Kind.SET, NicknameParser.parse("call lakshmi kumar as amma").kind);
    }
}
