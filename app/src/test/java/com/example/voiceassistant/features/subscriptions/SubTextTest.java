package com.example.voiceassistant.features.subscriptions;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** Spoken answers and the renewal heads-up. */
public class SubTextTest {
    static final LocalDate TODAY = LocalDate.of(2026, 11, 10); // Tuesday

    static Subscription sub(String name, Services.Kind kind, double amount, Subscription.Cadence c, int planDays, LocalDate next) {
        return new Subscription(name, kind, amount, c, planDays, next.minusMonths(1), next, 3, false);
    }

    final Subscription netflix = sub("Netflix", Services.Kind.SUBSCRIPTION, 649, Subscription.Cadence.MONTHLY, 0, LocalDate.of(2026, 11, 13));
    final Subscription spotify = sub("Spotify", Services.Kind.SUBSCRIPTION, 119, Subscription.Cadence.MONTHLY, 0, LocalDate.of(2026, 12, 2));
    final Subscription google = sub("Google One", Services.Kind.SUBSCRIPTION, 1300, Subscription.Cadence.YEARLY, 0, LocalDate.of(2026, 12, 1));
    final Subscription jio = sub("Jio", Services.Kind.RECHARGE, 299, Subscription.Cadence.MONTHLY, 28, LocalDate.of(2026, 11, 12));
    final Subscription emi = sub("Loan EMI", Services.Kind.EMI, 12500, Subscription.Cadence.MONTHLY, 0, LocalDate.of(2026, 12, 5));

    @Test
    public void listNamesPricesTotalAndNext() {
        String s = SubText.list(Arrays.asList(netflix, jio, spotify, google, emi), TODAY, false);
        assertEquals("I can see 4 subscriptions: Netflix 649 rupees a month, Jio 299 rupees every 28 days, Spotify 119 rupees a month "
                + "and Google One 1,300 rupees a year. That's about 1,201 rupees a month. Next up is Jio, on Thursday. "
                + "Kept separately: Loan EMI 12,500 rupees a month.", s);
    }

    @Test
    public void totalLeavesOutSipAndEmi() {
        String s = SubText.total(Arrays.asList(netflix, spotify, emi), false);
        assertEquals("Your subscriptions come to about 768 rupees a month, around 9,216 rupees a year. The biggest is Netflix at "
                + "649 rupees a month. That's not counting SIPs, EMIs or insurance.", s);
    }

    @Test
    public void nothingFound() {
        assertEquals("I couldn't find any recurring charges in your bank messages.", SubText.list(Collections.emptyList(), TODAY, false));
    }

    @Test
    public void nextAndUpcoming() {
        assertEquals("Netflix 649 rupees renews on Friday.", SubText.next(netflix, TODAY, false));
        assertEquals("Coming up: Jio 299 rupees on Thursday and Netflix 649 rupees on Friday.",
                SubText.upcoming(Arrays.asList(jio, netflix), 7, TODAY, false));
        assertTrue(SubText.next(netflix, TODAY, true).contains("வெள்ளி"));
    }

    @Test
    public void alertTwoDaysBeforeOnce() {
        Subscription friday = sub("Netflix", Services.Kind.SUBSCRIPTION, 649, Subscription.Cadence.MONTHLY, 0, TODAY.plusDays(2));
        Subscription emiSoon = sub("Loan EMI", Services.Kind.EMI, 12500, Subscription.Cadence.MONTHLY, 0, TODAY.plusDays(2));
        Subscription later = sub("Spotify", Services.Kind.SUBSCRIPTION, 119, Subscription.Cadence.MONTHLY, 0, TODAY.plusDays(5));
        List<Subscription> all = Arrays.asList(friday, emiSoon, later);
        List<Subscription> due = SubscriptionAlerts.toAlert(all, TODAY, new HashSet<>());
        assertEquals(1, due.size());
        assertEquals("Heads up: Netflix ₹649 renews on Thursday. If you don't want it, now's the time to cancel.",
                SubText.alert(due, TODAY, false));
        HashSet<String> done = new HashSet<>(Collections.singletonList(SubscriptionAlerts.alertKey(friday)));
        assertTrue(SubscriptionAlerts.toAlert(all, TODAY, done).isEmpty());
        // Missed yesterday's check: still warned the day before.
        assertEquals(1, SubscriptionAlerts.toAlert(all, TODAY.plusDays(1), new HashSet<>()).size());
    }

    @Test
    public void pruneDropsOldKeys() {
        List<String> kept = SubscriptionAlerts.prune(Arrays.asList("netflix|2026-11-12", "spotify|2026-08-01", "bad"), TODAY);
        assertEquals(Collections.singletonList("netflix|2026-11-12"), kept);
    }
}
