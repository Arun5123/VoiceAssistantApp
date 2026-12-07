package com.example.voiceassistant.features.neverread;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.payguard.PayApps;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class NeverReadTest {
    private static final String OWN = "com.example.voiceassistant";

    @After
    public void reset() {
        NeverRead.setUpiHandlers(null);
        NeverRead.setUserPackages(null);
    }

    @Test
    public void banksAndUpiAppsAreNeverRead() {
        for (String p : new String[]{"com.sbi.lotusintouch", "com.snapwork.hdfc", "com.csam.icici.bank.imobile", "com.axis.mobile",
                "com.msf.kbank.mobile", "com.bankofbaroda.mconnect", "com.canarabank.mobility", "com.idfcfirstbank.optimus",
                "net.one97.paytm", "com.phonepe.app", "com.google.android.apps.nbu.paisa.user", "in.org.npci.upiapp",
                "com.dreamplug.androidapp", "com.mobikwik_new", "com.freecharge.android", "com.sbi.upi"}) {
            assertTrue(p, NeverRead.isBlocked(p));
            assertTrue(p, NeverRead.isPaymentLike(p));
        }
    }

    @Test
    public void passwordManagersAndAuthenticatorsAreNeverRead() {
        for (String p : new String[]{"com.google.android.apps.authenticator2", "com.azure.authenticator", "com.authy.authy",
                "com.x8bit.bitwarden", "com.agilebits.onepassword", "com.lastpass.lpandroid", "com.dashlane",
                "keepass2android.keepass2android", "keepass2android.keepass2android_nonet", "com.kunzisoft.keepass.free",
                "com.samsung.android.samsungpass", "proton.android.pass"}) {
            assertTrue(p, NeverRead.isBlocked(p));
            assertTrue(p, NeverRead.isSecretKeeper(p));
            assertFalse(p + " is not a payment app: no step-aside", NeverRead.isPaymentLike(p));
        }
    }

    @Test
    public void unknownPasswordAppsCaughtByWordAndPrefix() {
        assertTrue(NeverRead.isBlocked("com.foo.authenticator.pro"));
        assertTrue(NeverRead.isBlocked("org.someone.passwordsafe"));
        assertTrue(NeverRead.isBlocked("com.kunzisoft.keepass.nextgen"));
        assertTrue(NeverRead.isBlocked("com.sbi.anynewapp"));
        assertTrue(NeverRead.isBlocked("net.one97.paytmmoney"));
    }

    @Test
    public void payguardHeuristicCountsToo() {
        assertTrue(NeverRead.isBlocked("com.example.somebank.mobile"));
        assertTrue(NeverRead.isBlocked("com.foo.upi.lite"));
    }

    @Test
    public void appsJarvisDrivesStayReadable() {
        for (String p : NeverRead.EXEMPT_UPI_HANDLERS) assertFalse(p, NeverRead.isBlocked(p));
        for (String p : new String[]{"com.android.chrome", "com.android.settings", OWN, "com.sbiology.quiz"}) {
            assertFalse(p, NeverRead.isBlocked(p));
        }
        assertFalse(NeverRead.isBlocked((String) null));
        assertFalse(NeverRead.isBlocked((CharSequence) null));
        assertFalse(NeverRead.isBlocked("  "));
    }

    @Test
    public void upiHandlerMergeDropsExemptOwnAndBlank() {
        Set<String> merged = NeverRead.mergeUpiHandlers(Arrays.asList("com.whatsapp", "com.foo.wallet", OWN, "", null,
                "in.amazon.mShop.android.shopping", " com.bar.money ", "com.flipkart.android"), OWN);
        assertEquals(new HashSet<>(Arrays.asList("com.foo.wallet", "com.bar.money")), merged);
        assertTrue(NeverRead.mergeUpiHandlers(null, OWN).isEmpty());
    }

    @Test
    public void installedUpiHandlersAreBlockedAndStepAsideCoversThem() {
        assertFalse(NeverRead.isBlocked("com.foo.wallet"));
        assertFalse(PayApps.isPaymentApp("com.foo.wallet", Collections.emptySet()));
        NeverRead.setUpiHandlers(NeverRead.mergeUpiHandlers(Arrays.asList("com.foo.wallet", "com.whatsapp"), OWN));
        assertTrue(NeverRead.isBlocked("com.foo.wallet"));
        assertTrue(NeverRead.isPaymentLike("com.foo.wallet"));
        assertTrue("payguard steps aside for it", PayApps.isPaymentApp("com.foo.wallet", Collections.emptySet()));
        assertFalse("WhatsApp handles upi://pay but stays readable", NeverRead.isBlocked("com.whatsapp"));
        assertFalse(PayApps.isPaymentApp("com.whatsapp", Collections.emptySet()));
        NeverRead.setUpiHandlers(Collections.emptySet()); // the app was removed
        assertFalse(NeverRead.isBlocked("com.foo.wallet"));
    }

    @Test
    public void ownerAddedPaymentAppsAreBlocked() {
        assertFalse(NeverRead.isBlocked("com.chit.fund"));
        NeverRead.setUserPackages(Collections.singleton("com.chit.fund"));
        assertTrue(NeverRead.isBlocked("com.chit.fund"));
    }

    @Test
    public void passwordNodesAreAlwaysSkipped() {
        assertTrue(NeverRead.skipNode(null, true));
        assertTrue(NeverRead.skipNode("com.whatsapp", true));
        assertFalse(NeverRead.skipNode("com.whatsapp", false));
        assertFalse(NeverRead.skipNode(null, false));
        assertTrue(NeverRead.skipNode("com.phonepe.app", false));
    }

    @Test
    public void labelsAndKinds() {
        assertEquals("PhonePe", NeverRead.labelOf("com.phonepe.app"));
        assertEquals(NeverRead.Kind.AUTHENTICATOR, NeverRead.kindOf("com.authy.authy"));
        assertEquals(NeverRead.Kind.BANK, NeverRead.kindOf("com.snapwork.hdfc"));
        assertNull(NeverRead.labelOf("com.whatsapp"));
        assertEquals("MobiKwik", PayApps.labelOf("com.mobikwik_new"));
        assertEquals("the payment app", PayApps.labelOf("com.unknown.thing"));
    }

    @Test
    public void knownListIsWellFormed() {
        Set<String> seen = new HashSet<>();
        for (String[] row : NeverRead.KNOWN) {
            assertEquals(3, row.length);
            assertTrue("duplicate " + row[0], seen.add(row[0]));
            NeverRead.Kind.valueOf(row[1]);
            assertFalse(row[2].isEmpty());
            assertFalse(row[0] + " is both known and exempt", NeverRead.EXEMPT_UPI_HANDLERS.contains(row[0]));
        }
    }

    @Test
    public void everyPayguardKnownAppIsNeverRead() {
        for (String p : new String[]{"com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm",
                "in.org.npci.upiapp", "com.dreamplug.androidapp", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus",
                "com.snapwork.hdfc", "com.csam.icici.bank.imobile", "com.axis.mobile", "com.msf.kbank.mobile",
                "com.samsung.android.spay", "com.google.android.apps.walletnfcrel"}) {
            assertTrue(p, NeverRead.isBlocked(p));
        }
    }
}
