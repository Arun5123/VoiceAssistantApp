package com.example.voiceassistant.features.payguard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class PayAppsTest {
    private static final Set<String> NONE = Collections.emptySet();

    @Test
    public void knownPaymentAppsMatch() {
        assertTrue(PayApps.isPaymentApp("com.google.android.apps.nbu.paisa.user", NONE));
        assertTrue(PayApps.isPaymentApp("com.phonepe.app", NONE));
        assertTrue(PayApps.isPaymentApp("net.one97.paytm", NONE));
        assertTrue(PayApps.isPaymentApp("in.org.npci.upiapp", NONE));
        assertTrue(PayApps.isPaymentApp("com.samsung.android.spay", NONE));
    }

    @Test
    public void bankHeuristicMatchesUnknownBankApps() {
        assertTrue(PayApps.isPaymentApp("com.example.somebank.mobile", NONE));
        assertTrue(PayApps.isPaymentApp("com.ing.mybank", NONE));
        assertTrue(PayApps.isPaymentApp("com.sbi.newapp", NONE));
        assertTrue(PayApps.isPaymentApp("com.hdfc.something", NONE));
        assertTrue(PayApps.isPaymentApp("com.bank.of.something", NONE));
        assertTrue(PayApps.isPaymentApp("com.foo.upi.lite", NONE));
        assertTrue(PayApps.isPaymentApp("com.foo.payments", NONE));
    }

    @Test
    public void wordInsideAnotherWordDoesNotMatch() {
        // "sbi" and "pay" count only as whole segments.
        assertFalse(PayApps.isPaymentApp("com.sbiology.quiz", NONE));
        assertFalse(PayApps.isPaymentApp("com.payuapp.tool", NONE));
        assertFalse(PayApps.isPaymentApp("com.axisstudio.draw", NONE));
    }

    @Test
    public void ordinaryAppsAndOwnAppAreNotPaymentApps() {
        assertFalse(PayApps.isPaymentApp("com.whatsapp", NONE));
        assertFalse(PayApps.isPaymentApp("com.google.android.gm", NONE));
        assertFalse(PayApps.isPaymentApp("com.android.chrome", NONE));
        assertFalse(PayApps.isPaymentApp("com.example.voiceassistant", NONE));
        assertFalse(PayApps.isPaymentApp("com.amazon.mShop.android.shopping", NONE));
    }

    @Test
    public void nullAndBlankAreNotPaymentApps() {
        assertFalse(PayApps.isPaymentApp(null, NONE));
        assertFalse(PayApps.isPaymentApp("   ", NONE));
        assertFalse(PayApps.isPaymentApp("com.whatsapp", null));
    }

    @Test
    public void userAddedPackageCounts() {
        Set<String> mine = new HashSet<>();
        mine.add("com.example.shop.wallet");
        assertTrue(PayApps.isPaymentApp("com.example.shop.wallet", mine));
        assertFalse(PayApps.isPaymentApp("com.example.shop.wallet", NONE));
    }

    @Test
    public void labelsAreSpokenNames() {
        assertEquals("Google Pay", PayApps.labelOf("com.google.android.apps.nbu.paisa.user"));
        assertEquals("PhonePe", PayApps.labelOf("com.phonepe.app"));
        assertEquals("the payment app", PayApps.labelOf("com.example.somebank.mobile"));
        assertEquals("the payment app", PayApps.labelOf(null));
    }
}
