package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Bill types from messages and questions. */
public class BillersTest {
    @Test
    public void namesTheBillType() {
        assertEquals("electricity", Billers.canonical("Your TNEB bill for SC 0123"));
        assertEquals("electricity", Billers.canonical("TANGEDCO: pay by credit card or UPI"));
        assertEquals("credit card", Billers.canonical("HDFC Bank Credit Card statement"));
        assertEquals("broadband", Billers.canonical("Your Airtel broadband bill"));
        assertEquals("mobile", Billers.canonical("Your Airtel postpaid bill"));
        assertEquals("loan", Billers.canonical("EMI for loan a/c 1234"));
        assertEquals("", Billers.canonical("Hello there"));
    }

    @Test
    public void readsTheQuestion() {
        assertEquals("credit card", Billers.fromQuestion("when is my credit card bill due"));
        assertEquals("mobile", Billers.fromQuestion("when is my jio bill due"));
        assertEquals("electricity", Billers.fromQuestion("when is my current bill due"));
        assertEquals("hdfc", Billers.fromQuestion("when is my hdfc bill due"));
        assertEquals("", Billers.fromQuestion("when is my bill due"));
        assertEquals("", Billers.fromQuestion("any bills due this week"));
        assertEquals("", Billers.fromQuestion("what is the due date for my bills"));
    }

    @Test
    public void senderCoreDropsPrefixAndSuffix() {
        assertEquals("TNEBLT", Billers.senderCore("VM-TNEBLT-S"));
        assertEquals("TNEBLT", Billers.senderCore("AD-TNEBLT"));
        assertEquals("HDFCBK", Billers.senderCore("hdfcbk"));
    }
}
