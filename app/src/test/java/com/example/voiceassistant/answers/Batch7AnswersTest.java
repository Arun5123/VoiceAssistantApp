package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;

/** Batch 7 bug hunt: maths, units, follow-up memory and weather wording. */
public class Batch7AnswersTest {
    @Test
    public void followUpAfterAnImpossibleDateDoesNotCrash() {
        ConversationMemory m = new ConversationMemory();
        LocalDate today = LocalDate.of(2026, 11, 6);
        m.remember("what's the weather on 31 november", today, 1000);
        // Used to throw NullPointerException (the remembered day was null).
        String r = m.resolve("and the next day", today, 2000);
        assertEquals("what's the weather tomorrow", r);
    }

    @Test
    public void unitsUseSingularForOne() {
        assertEquals("1 kilogram is 1000 grams.", UnitConverter.convert("1 kg to grams"));
        assertEquals("1 mile is 1.61 kilometres.", UnitConverter.convert("1 mile in km"));
        assertEquals("1 foot is 30.48 centimetres.", UnitConverter.convert("1 foot to cm"));
        assertEquals("100 degrees Celsius is 212 degrees Fahrenheit.", UnitConverter.convert("100 c to f"));
        assertEquals("1 degree Celsius is 33.8 degrees Fahrenheit.", UnitConverter.convert("1 degree celsius to fahrenheit"));
    }

    @Test
    public void heightInFeetAndInches() {
        assertEquals("5 feet 10 inches is 177.8 centimetres.", UnitConverter.convert("5 feet 10 inches in cm"));
        assertEquals("6 feet is 1.83 metres.", UnitConverter.convert("6 feet to metres"));
    }

    @Test
    public void minusBindsLooserThanPower() {
        assertEquals("-4", Calculator.evaluate("minus 2 squared"));
        assertEquals("0.5", Calculator.evaluate("2 to the power of -1"));
        assertEquals("1", Calculator.evaluate("3 minus 2"));
    }

    @Test
    public void spokenArithmeticPhrases() {
        assertEquals("12", Calculator.evaluate("what is the sum of 5 and 7"));
        assertEquals("35", Calculator.evaluate("product of 5 and 7"));
        assertEquals("3", Calculator.evaluate("difference between 10 and 7"));
        assertEquals("150", Calculator.evaluate("half of 300"));
        assertNull(Calculator.evaluate("half of the team"));
        assertNull(Calculator.evaluate("tell me about the sum of all fears"));
    }

    @Test
    public void weatherCityIgnoresTimeAndAdviceWords() {
        assertNull(QueryParsers.weatherCity("will it rain this evening"));
        assertNull(QueryParsers.weatherCity("weather tonight"));
        assertNull(QueryParsers.weatherCity("should i carry an umbrella"));
        assertNull(QueryParsers.weatherCity("is it going to rain later"));
        assertEquals("chennai", QueryParsers.weatherCity("will it rain in chennai this evening"));
    }

    @Test
    public void knowsWhenADayIsBeyondTheForecast() {
        LocalDate friday = LocalDate.of(2026, 11, 6);
        assertTrue(QueryParsers.beyondForecast("weather on 20 november", friday));
        assertTrue(QueryParsers.beyondForecast("weather next friday", friday));
        assertFalse(QueryParsers.beyondForecast("weather on friday", friday));
        assertFalse(QueryParsers.beyondForecast("weather tomorrow", friday));
        assertEquals(0, QueryParsers.dayOffset("weather on friday", friday));
    }
}
