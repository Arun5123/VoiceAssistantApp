package com.example.voiceassistant.features.billcards;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/** Last-used ordering and the top-three split. Pure JVM. */
public class PayChoiceTest {
    private static PayChoice.App app(String pkg, String label, long used) {
        return new PayChoice.App(pkg, label, used);
    }

    @Test
    public void lastUsedFirstThenPopularThenName() {
        List<PayChoice.App> ordered = PayChoice.order(Arrays.asList(
                app("com.phonepe.app", "PhonePe", 0),
                app("com.bank.zeta", "Zeta Bank", 0),
                app("net.one97.paytm", "Paytm", 5000),
                app("com.bank.alpha", "Alpha Bank", 0),
                app("com.google.android.apps.nbu.paisa.user", "Google Pay", 9000)));
        assertEquals("Google Pay", ordered.get(0).label);
        assertEquals("Paytm", ordered.get(1).label);
        assertEquals("PhonePe", ordered.get(2).label);
        assertEquals("Alpha Bank", ordered.get(3).label);
        assertEquals("Zeta Bank", ordered.get(4).label);
    }

    @Test
    public void topThreeAndViewMore() {
        List<PayChoice.App> ordered = PayChoice.order(Arrays.asList(app("a.a", "A", 4), app("b.b", "B", 3), app("c.c", "C", 2), app("d.d", "D", 1)));
        assertEquals(3, PayChoice.top(ordered).size());
        assertTrue(PayChoice.hasMore(ordered));
        assertEquals("D", ordered.get(3).label);
        List<PayChoice.App> three = PayChoice.order(Arrays.asList(app("a.a", "A", 1), app("b.b", "B", 2), app("c.c", "C", 3)));
        assertFalse(PayChoice.hasMore(three));
        assertEquals("C", three.get(0).label);
    }

    @Test
    public void emptyAndNullAreSafe() {
        assertTrue(PayChoice.order(null).isEmpty());
        assertTrue(PayChoice.top(PayChoice.order(null)).isEmpty());
        assertEquals("Pay with Paytm", PayChoice.buttonLabel("Paytm", false));
    }
}
