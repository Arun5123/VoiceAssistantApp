package com.example.voiceassistant.features.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class ListBookTest {
    @Test
    public void defaultsExist() {
        ListBook b = new ListBook();
        assertTrue(b.exists("shopping"));
        assertTrue(b.exists("to-do"));
    }

    @Test
    public void addSkipsDuplicates() {
        ListBook b = new ListBook();
        assertEquals(Arrays.asList("milk", "eggs"), b.add("shopping", Arrays.asList("milk", "eggs")));
        assertEquals(Collections.singletonList("bread"), b.add("shopping", Arrays.asList("MILK", "bread")));
        assertEquals(3, b.items("shopping").size());
    }

    @Test
    public void removeFuzzy() {
        ListBook b = new ListBook();
        b.add("shopping", Arrays.asList("milk", "eggs", "bread"));
        assertEquals("eggs", b.remove("shopping", "egg"));
        assertNull(b.remove("shopping", "cheese"));
        b.add("to-do", Collections.singletonList("buy milk"));
        assertEquals("shopping", b.listContaining(null, "milk"));
        assertEquals("to-do", b.listContaining("to-do", "milk"));
        assertEquals("buy milk", b.remove("to-do", "milk"));
    }

    @Test
    public void clearEmptiesDefaultDeletesCustom() {
        ListBook b = new ListBook();
        b.add("shopping", Arrays.asList("milk"));
        b.add("packing", Arrays.asList("charger", "towel"));
        assertEquals(1, b.clear("shopping"));
        assertTrue(b.exists("shopping"));
        assertEquals(2, b.clear("packing"));
        assertFalse(b.exists("packing"));
    }
}
