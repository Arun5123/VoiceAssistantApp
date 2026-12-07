package com.example.voiceassistant.features.lists;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

import java.util.Arrays;

public class ListsParserTest {
    private static ListCommand p(String s) {
        return ListsParser.parse(s);
    }

    @Test
    public void addSplitsItemsAndCanonicalisesList() {
        ListCommand c = p("add milk and eggs to my shopping list");
        assertEquals(ListCommand.Action.ADD, c.action);
        assertEquals("shopping", c.list);
        assertEquals(Arrays.asList("milk", "eggs"), c.items);
        c = p("put bread on the grocery list");
        assertEquals("shopping", c.list);
        assertEquals(Arrays.asList("bread"), c.items);
        c = p("add some milk eggs and bread plus butter to the groceries list please");
        assertEquals(Arrays.asList("milk eggs", "bread", "butter"), c.items);
        assertEquals("shopping", c.list);
    }

    @Test
    public void ownerWordIsOptional() {
        ListCommand c = p("add milk to shopping list");
        assertEquals(ListCommand.Action.ADD, c.action);
        assertEquals("shopping", c.list);
        assertEquals(Arrays.asList("milk"), c.items);
        c = p("delete milk from shopping list");
        assertEquals(ListCommand.Action.REMOVE, c.action);
        assertEquals("shopping", c.list);
        assertEquals(ListCommand.Action.CLEAR, p("clear grocery list").action);
        assertEquals(ListCommand.Action.READ, p("what's on shopping list").action);
        assertEquals("shopping", p("read shopping list").list);
        assertNull(p("add milk to list"));
        assertNull(p("add a meeting to calendar"));
    }

    @Test
    public void addDedupesCaseInsensitively() {
        assertEquals(Arrays.asList("milk"), p("add milk and Milk to my shopping list").items);
    }

    @Test
    public void todoAliases() {
        assertEquals("to-do", p("add call the bank to my to do list").list);
        assertEquals("to-do", p("add pay rent to my todo list").list);
        assertEquals("to-do", p("add pay rent to my tasks list").list);
        assertEquals(Arrays.asList("call the bank"), p("add call the bank to my to do list").items);
    }

    @Test
    public void addToUnnamedList() {
        ListCommand c = p("add alarm clock to my list");
        assertEquals(ListCommand.Action.ADD, c.action);
        assertNull(c.list);
        assertEquals("shopping", ListsParser.guessList(c.items));
        assertEquals("to-do", ListsParser.guessList(p("add call the plumber to my list").items));
    }

    @Test
    public void read() {
        ListCommand c = p("what's on my shopping list");
        assertEquals(ListCommand.Action.READ, c.action);
        assertEquals("shopping", c.list);
        assertEquals("to-do", p("read my to do list").list);
        assertEquals(ListCommand.Action.READ, p("whats on my list").action);
        assertNull(p("whats on my list").list);
        assertEquals("packing", p("show me my packing list").list);
    }

    @Test
    public void removeAndDone() {
        ListCommand c = p("remove eggs from the shopping list");
        assertEquals(ListCommand.Action.REMOVE, c.action);
        assertEquals("shopping", c.list);
        assertEquals(Arrays.asList("eggs"), c.items);
        c = p("mark buy milk as done");
        assertEquals(ListCommand.Action.DONE, c.action);
        assertEquals(Arrays.asList("buy milk"), c.items);
        assertNull(c.list);
        c = p("i bought milk");
        assertEquals(ListCommand.Action.DONE, c.action);
        assertEquals(Arrays.asList("milk"), c.items);
        c = p("i bought milk and bread");
        assertEquals(Arrays.asList("milk", "bread"), c.items);
        c = p("cross off pay rent on my to do list");
        assertEquals(ListCommand.Action.DONE, c.action);
        assertEquals("to-do", c.list);
    }

    @Test
    public void clearCreateShow() {
        ListCommand c = p("clear my shopping list");
        assertEquals(ListCommand.Action.CLEAR, c.action);
        assertEquals("shopping", c.list);
        assertEquals(ListCommand.Action.CLEAR, p("delete the packing list").action);
        c = p("create a list called packing");
        assertEquals(ListCommand.Action.CREATE, c.action);
        assertEquals("packing", c.list);
        assertEquals("packing", p("make a new packing list").list);
        assertEquals(ListCommand.Action.SHOW_LISTS, p("what lists do i have").action);
        assertEquals(ListCommand.Action.SHOW_LISTS, p("show me my lists").action);
    }

    @Test
    public void doesNotStealOtherCommands() {
        assertNull(p("set an alarm for 6"));
        assertNull(p("call amma"));
        assertNull(p("take a note buy milk"));
        assertNull(p("read my notes"));
        assertNull(p("what is the list of presidents of india"));
        assertNull(p("remind me to buy milk"));
        assertNull(p("add a meeting to my calendar"));
        assertNull(p("clear notes"));
        assertNull(p("i got a new phone"));
        assertNull(p("open playlist"));
        assertNotNull(p("add torch light to my shopping list"));
    }

    @Test
    public void joinSpoken() {
        assertEquals("a", ListsParser.joinSpoken(Arrays.asList("a"), "and"));
        assertEquals("a and b", ListsParser.joinSpoken(Arrays.asList("a", "b"), "and"));
        assertEquals("a, b or c", ListsParser.joinSpoken(Arrays.asList("a", "b", "c"), "or"));
    }
}
