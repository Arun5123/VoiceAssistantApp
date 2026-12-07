package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class NormaliserTest {
    private static void same(String in) {
        assertEquals(in, Normaliser.normalise(in));
    }

    @Test
    public void synonymsBecomeTheWordsTheParsersExpect() {
        assertEquals("call ravi", Normaliser.normalise("ring up ravi"));
        assertEquals("call ravi", Normaliser.normalise("phone ravi"));
        assertEquals("call ravi", Normaliser.normalise("give ravi a call"));
        assertEquals("message priya", Normaliser.normalise("ping priya"));
        assertEquals("send a message to priya", Normaliser.normalise("drop a message to priya"));
        assertEquals("tcs share price", Normaliser.normalise("what's tcs trading at"));
        assertEquals("tcs share price", Normaliser.normalise("tcs stock status"));
        assertEquals("how is infosys doing", Normaliser.normalise("how's infosys stock"));
        assertEquals("what's my balance", Normaliser.normalise("how much cash do i have"));
        assertEquals("remind me to call amma at 6", Normaliser.normalise("don't let me forget to call amma at 6"));
        assertEquals("set a timer for 10 minutes", Normaliser.normalise("countdown 10 minutes"));
        assertEquals("turn on the flashlight", Normaliser.normalise("torch on"));
        assertEquals("navigate to chennai airport", Normaliser.normalise("take me to chennai airport"));
    }

    @Test
    public void recogniserSlipsAreFixed() {
        assertEquals("set an alarm for 6 am", Normaliser.normalise("set an alaram for 6 am"));
        assertEquals("what is the weather", Normaliser.normalise("what is the wether"));
        assertEquals("open calendar", Normaliser.normalise("open calender"));
    }

    @Test
    public void dictatedTextIsNeverTouched() {
        same("send a message to ravi saying ring up the doctor");
        same("send a message to ravi saying torch on");
        same("message ravi that phone ravi back");
        // The head may change, the dictated tail stays word for word.
        assertEquals("send a message to ravi saying ping me at 6", Normaliser.normalise("drop a message to ravi saying ping me at 6"));
        same("note down: phone ravi, take my medicines");
        same("log work: fixed the calender bug");
    }

    @Test
    public void namesAndNumbersPassThrough() {
        assertEquals("call shiv kumar", Normaliser.normalise("ring up shiv kumar"));
        assertEquals("call 9840012345", Normaliser.normalise("phone 9840012345"));
        assertEquals("tata power share price", Normaliser.normalise("what is tata power trading at"));
    }

    @Test
    public void sentencesWithNothingToDoStayExactlyAsSpoken() {
        same("what is the capital of france");
        same("tell me a joke");
        same("phone number of the airport");
        same("text messages from ravi");
        same("pick one : tea or coffee");
        same("what is the time");
        same("");
    }

    @Test
    public void contractionsExpandOnlyOnRequest() {
        assertEquals("what is my balance", Normaliser.expandContractions("what's my balance"));
        assertEquals("i am sad", Normaliser.expandContractions("i'm sad"));
        assertEquals("brief me", Normaliser.expandContractions("brief me"));
    }

    @Test
    public void bareDollarRateIsTheRupeeRateNotGold() {
        for (String in : new String[]{"dollar rate", "what is the dollar rate", "what's the dollar rate today", "us dollar price", "dollar exchange rate"}) {
            assertEquals(in, "dollar to rupee", Normaliser.normalise(in));
        }
        assertEquals("gold rate today", Normaliser.normalise("gold rate today"));
    }
}
