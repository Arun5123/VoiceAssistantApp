package com.example.voiceassistant.answers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class OfflineAnswersTest {
    @Test
    public void spokenArithmetic() {
        assertEquals("100", Calculator.evaluate("what is 25 times 4"));
        assertEquals("450", Calculator.evaluate("18 percent of 2500"));
        assertEquals("12", Calculator.evaluate("square root of 144"));
        assertEquals("1024", Calculator.evaluate("2 to the power of 10"));
        assertEquals("2.5", Calculator.evaluate("10 divided by 4"));
        assertEquals("14", Calculator.evaluate("2 + 3 * 4"));
        assertEquals("25", Calculator.evaluate("100 வகுத்தல் 4"));
        assertEquals("1500", Calculator.evaluate("1,000 plus 500"));
    }

    @Test
    public void nonMathIsNotACalculation() {
        assertNull(Calculator.evaluate("who is the prime minister of india"));
        assertNull(Calculator.evaluate("call 9876543210"));
        assertNull(Calculator.evaluate("covid-19 cases"));
        assertNull(Calculator.evaluate("5 divided by 0"));
    }

    @Test
    public void unitConversions() {
        assertEquals("5 kilometres is 3.11 miles.", UnitConverter.convert("convert 5 km to miles"));
        assertEquals("100 degrees Fahrenheit is 37.78 degrees Celsius.", UnitConverter.convert("100 fahrenheit to celsius"));
        assertEquals("2 kilograms is 4.41 pounds.", UnitConverter.convert("2 kg in pounds"));
        assertNull(UnitConverter.convert("5 km to kg"));
        assertNull(UnitConverter.convert("what is the capital of india"));
    }
}
