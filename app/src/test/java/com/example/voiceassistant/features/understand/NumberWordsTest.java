package com.example.voiceassistant.features.understand;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Batch 12, decision 14(2): number words in English, Tamil script and Tanglish become digits; ordinary words and digit strings are left alone. */
public class NumberWordsTest {
    private static void is(String want, String said) {
        assertEquals(said, want, NumberWords.normalise(said));
    }

    @Test
    public void englishMoneyAndCounts() {
        is("send 25000 rupees", "send twenty five thousand rupees");
        is("200000", "2 lakh");
        is("transfer 250000 to ravi", "transfer 2.5 lakh to ravi");
        is("balance above 100000", "balance above one lakh");
        is("spent 125000", "spent one lakh twenty five thousand");
        is("pay 5000", "pay five thousand");
        is("emi of 12500", "emi of twelve thousand five hundred");
        is("loan of 10000000", "loan of 1 crore");
        is("150000", "one and a half lakh");
        is("a bill of 100 rupees", "a bill of a hundred rupees");
        is("25000", "25k");
        is("set an alarm for 25", "set an alarm for twenty five");
        is("45 rupees", "forty five rupees");
        is("1000", "one thousand");
    }

    @Test
    public void lonelySmallEnglishWordsStayWords() {
        is("one more time", "one more time");
        is("number one song", "number one song");
        is("i need ten minutes", "i need ten minutes");
        is("call amma", "call amma");
    }

    @Test
    public void digitByDigitSpeechIsNeverJoined() {
        is("four nine nine two", "four nine nine two");
        is("9 8 7 6", "9 8 7 6");
    }

    @Test
    public void tamilScriptNumbers() {
        is("25", "இருபத்தைந்து");
        is("39", "முப்பத்தொன்பது");
        is("98", "தொண்ணூற்றெட்டு");
        is("22", "இருபத்திரண்டு");
        is("23", "இருபத்துமூன்று");
        is("5 மணிக்கு", "ஐந்து மணிக்கு");
        is("200000", "இரண்டு லட்சம்");
        is("5000", "ஐயாயிரம்");
        is("100000", "ஒரு லட்சம்");
        is("150000", "ஒன்றரை லட்சம்");
        is("1000", "ஆயிரம்");
        is("25000", "இருபத்தைந்து ஆயிரம்");
        is("500", "ஐநூறு");
        is("150", "நூறு ஐம்பது");
        is("12", "பன்னிரண்டு");
        is("2025", "௨௦௨௫");
        is("10", "பத்து");
    }

    @Test
    public void tamilOruAloneIsAWord() {
        is("ஒரு பாட்டு போடு", "ஒரு பாட்டு போடு");
    }

    @Test
    public void tanglishNumbers() {
        is("25", "irupathi anju");
        is("5 mani", "anju mani");
        is("200000", "rendu latcham");
        is("500", "ainooru");
        is("1000", "aayiram");
        is("6 manikku alarm vei", "aaru manikku alarm vei");
        is("10", "pathu");
        is("8 pm", "ettu pm");
    }

    @Test
    public void nullAndEmpty() {
        assertEquals("", NumberWords.normalise(null));
        assertEquals("", NumberWords.normalise(""));
    }
}
