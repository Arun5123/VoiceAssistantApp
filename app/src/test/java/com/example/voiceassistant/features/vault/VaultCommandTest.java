package com.example.voiceassistant.features.vault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.vault.VaultCommand.Action;
import com.example.voiceassistant.features.vault.VaultCommand.Detail;

import org.junit.Test;

import java.time.LocalDate;

public class VaultCommandTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    private static VaultCommand p(String s) {
        return VaultCommand.parse(s, TODAY);
    }

    private static void is(Action a, DocType t, String s) {
        VaultCommand c = p(s);
        assertNotNull(s, c);
        assertEquals(s, a, c.action);
        assertEquals(s, t, c.type);
    }

    @Test
    public void saving() {
        is(Action.SAVE, DocType.AADHAAR, "save my aadhaar");
        is(Action.SAVE, DocType.AADHAAR, "save my aadhar card");
        is(Action.SAVE, DocType.PAN, "scan my pan card");
        is(Action.SAVE, DocType.DRIVING_LICENCE, "save my driving licence");
        is(Action.SAVE, DocType.DRIVING_LICENCE, "store my driving license");
        is(Action.SAVE, DocType.PASSPORT, "please save my passport");
        is(Action.SAVE, DocType.VEHICLE_RC, "save my rc book");
        is(Action.SAVE, DocType.INSURANCE, "save my car insurance policy");
        is(Action.SAVE, DocType.WARRANTY, "save the warranty card for my fridge");
        is(Action.SAVE, DocType.WARRANTY, "take a photo of my tv warranty card");
        assertEquals("car", p("save my car insurance policy").qualifier);
        assertEquals("fridge", p("save the warranty card for my fridge").qualifier);
        assertEquals("bike", p("scan my two wheeler insurance").qualifier);
        assertNull(p("save my aadhaar").number);
    }

    @Test
    public void savingByVoice() {
        VaultCommand c = p("save my pan number abcpk1234f");
        assertEquals(Action.SAVE, c.action);
        assertEquals("ABCPK1234F", c.number);
        assertEquals("ABCPK1234F", p("my pan number is a b c p k 1 2 3 4 f").number);
        assertEquals("M1234567", p("remember my passport number is m1234567").number);
        assertEquals("234567890123", p("my aadhaar number is 2345 6789 0123").number);
        assertEquals("TN 09 AB 1234", p("save my rc number tn 09 ab 1234").number);
    }

    @Test
    public void rememberWithoutNumberIsLeftToMemory() {
        assertNull(p("remember my passport is in the bedroom cupboard"));
        assertNull(p("remember that my pan card is in my wallet"));
    }

    @Test
    public void numbers() {
        is(Action.NUMBER, DocType.PAN, "what's my pan number");
        is(Action.NUMBER, DocType.PAN, "whats my pan card number");
        is(Action.NUMBER, DocType.AADHAAR, "what is my aadhaar number");
        is(Action.NUMBER, DocType.AADHAAR, "tell me my aadhar number");
        is(Action.NUMBER, DocType.PASSPORT, "what's my passport number");
        is(Action.NUMBER, DocType.DRIVING_LICENCE, "what's my driving licence number");
        is(Action.NUMBER, DocType.INSURANCE, "what's my car insurance policy number");
        is(Action.NUMBER, DocType.VEHICLE_RC, "what's my vehicle number");
        assertFalse(p("what's my aadhaar number").full);
        assertTrue(p("read the full number on my aadhaar").full);
        assertTrue(p("read my full aadhaar number").full);
    }

    @Test
    public void expiry() {
        is(Action.EXPIRY, DocType.INSURANCE, "when does my car insurance expire");
        is(Action.EXPIRY, DocType.INSURANCE, "when is my health insurance renewal");
        is(Action.EXPIRY, DocType.PASSPORT, "when does my passport expire");
        is(Action.EXPIRY, DocType.DRIVING_LICENCE, "is my driving licence still valid");
        is(Action.EXPIRY, DocType.WARRANTY, "is my laptop still under warranty");
        is(Action.EXPIRY, DocType.WARRANTY, "when does the warranty on my fridge end");
        is(Action.EXPIRY, DocType.WARRANTY, "does my tv have warranty");
        assertEquals("car", p("when does my car insurance expire").qualifier);
        assertEquals("laptop", p("is my laptop still under warranty").qualifier);
    }

    @Test
    public void details() {
        VaultCommand c = p("what's my health insurance premium");
        assertEquals(Action.DETAILS, c.action);
        assertEquals(Detail.PREMIUM, c.detail);
        assertEquals("health", c.qualifier);
        assertEquals(Detail.INSURER, p("who is my car insurer").detail);
        assertEquals(Detail.ALL, p("tell me my passport details").detail);
        assertEquals(Detail.PURCHASE, p("when did i buy my fridge under the warranty i saved").detail);
        assertEquals(Detail.SUM, p("what's the sum insured on my health insurance").detail);
        assertEquals(Detail.SERIAL, p("what's the serial number on my tv warranty").detail);
    }

    @Test
    public void setExpiry() {
        VaultCommand c = p("my car insurance expires on 14 march 2027");
        assertEquals(Action.SET_EXPIRY, c.action);
        assertEquals(LocalDate.of(2027, 3, 14), c.date);
        assertEquals("car", c.qualifier);
        assertEquals(LocalDate.of(2027, 2, 2), p("my passport expires on 2nd february").date);
        assertEquals(LocalDate.of(2026, 12, 1), p("my health insurance renewal date is december 1st").date);
    }

    @Test
    public void listAndDelete() {
        is(Action.LIST, null, "what documents have i saved");
        is(Action.LIST, null, "which documents do you have");
        is(Action.LIST, null, "what's in my vault");
        is(Action.LIST, null, "list my documents");
        is(Action.DELETE, DocType.PASSPORT, "delete my passport details");
        is(Action.DELETE, DocType.AADHAAR, "remove my aadhaar from the vault");
        is(Action.DELETE, DocType.INSURANCE, "delete my car insurance");
    }

    @Test
    public void leavesOtherThingsAlone() {
        String[] others = {
                "how to apply for a passport", "how do i link my aadhaar with pan", "what is a pan card",
                "what is aadhaar", "check my passport application status", "download my e aadhaar",
                "is pan card mandatory for gold", "renew my car insurance", "what's my insurance agent's number",
                "call my insurance agent", "when is my insurance premium due", "save my aadhaar to pdf",
                "scan this to pdf", "remember my car is parked on level 2", "what's my blood group",
                "what's my phone number", "add milk to my shopping list", "where is my passport",
                "how much does car insurance cost", "best health insurance in india", "what's the weather",
                "set a reminder for my passport renewal tomorrow", "my car needs servicing", "send my pan card to ravi",
                "show me photos of my passport", "what time is it", "how long is the warranty on iphone",
        };
        for (String s : others) {
            VaultCommand c = p(s);
            if (c != null && !s.startsWith("send") && !s.startsWith("show me photos")) {
                throw new AssertionError(s + " -> " + c.action);
            }
        }
    }

    @Test
    public void neverSends() {
        // "send my PAN card to Ravi" is never a vault action that shares the number.
        VaultCommand c = p("send my pan card to ravi");
        assertTrue(c == null || c.action != Action.SAVE);
    }
}
