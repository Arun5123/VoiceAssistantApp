package com.example.voiceassistant.features.money;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MoneyParserTest {
    private static double amount(String text) {
        MoneyParser.Amount a = MoneyParser.find(text);
        return a == null ? Double.NaN : a.value;
    }

    @Test
    public void digits() {
        assertEquals(250, amount("i spent 250 rupees on lunch"), 0.001);
        assertEquals(99.5, amount("paid 99.50 for tea"), 0.001);
        assertEquals(1200, amount("add expense 1,200 for petrol"), 0.001);
        assertEquals(125000, amount("paid 1,25,000 for the car"), 0.001);
    }

    @Test
    public void commasTurnedIntoSpacesByNormalize() {
        assertEquals(1200, amount("add expense 1 200 for petrol"), 0.001);
        assertEquals(125000, amount("paid 1 25 000 rupees"), 0.001);
        assertEquals(1500000, amount("paid 1 500 000"), 0.001);
    }

    @Test
    public void currencySymbolsAndShorthand() {
        assertEquals(500, amount("spent ₹500 on snacks"), 0.001);
        assertEquals(300, amount("paid rs.300 for auto"), 0.001);
        assertEquals(300, amount("paid rs300 for auto"), 0.001);
        assertEquals(450, amount("paid 450rs for auto"), 0.001);
        assertEquals(2000, amount("spent 2k on shopping"), 0.001);
        assertEquals(2500, amount("spent 2.5k on shopping"), 0.001);
        assertEquals(150000, amount("paid 1.5 lakh for the bike"), 0.001);
        assertEquals(5000, amount("got 5 thousand salary"), 0.001);
    }

    @Test
    public void words() {
        assertEquals(2000, amount("spent two thousand on shopping"), 0.001);
        assertEquals(2500, amount("spent two and a half thousand on clothes"), 0.001);
        assertEquals(250, amount("spent two hundred and fifty on lunch"), 0.001);
        assertEquals(125000, amount("paid one lakh twenty five thousand"), 0.001);
        assertEquals(12000000, amount("one crore twenty lakh"), 0.001);
        assertEquals(1200, amount("twelve hundred rupees"), 0.001);
        assertEquals(100, amount("paid a hundred bucks"), 0.001);
        assertEquals(50000, amount("half a lakh"), 0.001);
        assertEquals(99, amount("ninety nine rupees"), 0.001);
        assertEquals(1000, amount("a thousand"), 0.001);
        assertEquals(150000, amount("one and a half lakh"), 0.001);
    }

    @Test
    public void currencyAdjacentNumberWins() {
        MoneyParser.Amount a = MoneyParser.find("paid for 2 coffees 120 rupees");
        assertEquals(120, a.value, 0.001);
        assertTrue(a.hasCurrency);
        assertEquals("paid for 2 coffees", a.remainder());
    }

    @Test
    public void remainderAndNextWord() {
        MoneyParser.Amount a = MoneyParser.find("i spent 250 rupees on lunch");
        assertEquals("i spent on lunch", a.remainder());
        assertEquals("on", a.nextWord());
        assertFalse(MoneyParser.find("spent 2 hours on homework").hasCurrency);
        assertEquals("hours", MoneyParser.find("spent 2 hours on homework").nextWord());
    }

    @Test
    public void noNumber() {
        assertNull(MoneyParser.find("show my expenses"));
        assertNull(MoneyParser.find("a lot of money"));
        assertTrue(Double.isNaN(MoneyParser.parseNumber("lunch")));
        assertEquals(7, MoneyParser.parseNumber("seven"), 0.001);
    }

    @Test
    public void rupeeFormatting() {
        assertEquals("1,25,000", Rupees.format(125000));
        assertEquals("250", Rupees.format(250));
        assertEquals("1,200", Rupees.format(1200));
        assertEquals("12,34,56,789", Rupees.format(123456789));
        assertEquals("99.50", Rupees.format(99.5));
        assertEquals("1 rupee", Rupees.speak(1, false));
        assertEquals("2,500 rupees", Rupees.speak(2500, false));
        assertEquals("2,500 ரூபாய்", Rupees.speak(2500, true));
    }
}
