package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import org.junit.Test;

public class ShopPickTest {
    @Test public void addCommands() {
        assertEquals(2, ShopPick.addCommand("add number 2 to the cart"));
        assertEquals(2, ShopPick.addCommand("Add number two to the cart"));
        assertEquals(3, ShopPick.addCommand("add the third one to my cart"));
        assertEquals(1, ShopPick.addCommand("please add item 1 to cart"));
        assertEquals(4, ShopPick.addCommand("put number 4 in the cart"));
        assertEquals(5, ShopPick.addCommand("add to cart number 5"));
        assertEquals(10, ShopPick.addCommand("add number 10 to the cart"));
        assertEquals(2, ShopPick.addCommand("Jarvis, add option 2nd to the basket"));
    }

    @Test public void notAddCommands() {
        assertEquals(-1, ShopPick.addCommand("add milk to my shopping list"));
        assertEquals(-1, ShopPick.addCommand("add it to the cart"));
        assertEquals(-1, ShopPick.addCommand("add this to cart"));
        assertEquals(-1, ShopPick.addCommand("add two numbers"));
        assertEquals(-1, ShopPick.addCommand("what is number 2"));
        assertEquals(-1, ShopPick.addCommand("open the cart"));
        assertEquals(-1, ShopPick.addCommand(null));
    }

    @Test public void answersToSayTheNumber() {
        assertEquals(2, ShopPick.answer("2"));
        assertEquals(2, ShopPick.answer("number two"));
        assertEquals(1, ShopPick.answer("the first one"));
        assertEquals(3, ShopPick.answer("No. 3"));
        assertEquals(7, ShopPick.answer("option seven please"));
        assertEquals(2, ShopPick.answer("add number 2 to the cart"));
        assertEquals(-1, ShopPick.answer("yes"));
        assertEquals(-1, ShopPick.answer("no"));
        assertEquals(-1, ShopPick.answer("sort by price"));
        assertEquals(-1, ShopPick.answer("search another"));
        assertEquals(-1, ShopPick.answer("open the flipkart one"));
    }

    @Test public void intentIsAFollowUpOnly() {
        ShopIntent i = ShopIntent.parse("add number 2 to the cart");
        assertNotNull(i);
        assertEquals(ShopIntent.Type.ADD_NUMBER, i.type);
        assertEquals(2, i.number);
        assertTrue(ShopIntent.isFollowUp(i));
        assertEquals(ShopIntent.Type.ADD_TO_CART, ShopIntent.parse("add it to the cart").type);
        assertNull(ShopIntent.parse("add 2 eggs to my shopping list"));
        assertNull(ShopIntent.parse("number 2"));
    }
}
