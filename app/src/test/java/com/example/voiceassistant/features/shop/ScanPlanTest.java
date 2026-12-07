package com.example.voiceassistant.features.shop;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.Test;

/** Decision 23: say which apps are checked and which cannot be read; one app at a time; skip after repeated failures; versions. */
public class ScanPlanTest {
    private static final long NOW = 1_794_637_800_000L;
    /** The phone on 2026-11-16: everything but Amazon. */
    private static final EnumSet<Platform> PHONE = EnumSet.complementOf(EnumSet.of(Platform.AMAZON));

    @Test public void allShoppingAppsAreCheckedAndAmazonIsSaidToBeMissing() {
        ScanPlan p = ScanPlan.make(Platform.ofKind(Platform.Kind.SHOPPING), PHONE, new AppHealth(), NOW);
        assertEquals(Arrays.asList(Platform.FLIPKART, Platform.SHOPSY, Platform.MEESHO), p.scan);
        assertEquals(ScanPlan.Why.NOT_INSTALLED, p.left.get(Platform.AMAZON));
        String intro = p.intro("poco m8", false);
        assertEquals("Amazon isn't installed. Checking Flipkart, Shopsy and Meesho for poco m8, one at a time, starting with Flipkart.", intro);
    }

    @Test public void installedAmazonIsOpenOnlyUntilItsScreensAreVerified() {
        ScanPlan p = ScanPlan.make(Platform.ofKind(Platform.Kind.SHOPPING), EnumSet.allOf(Platform.class), new AppHealth(), NOW);
        assertEquals(ScanPlan.Why.OPEN_ONLY, p.left.get(Platform.AMAZON));
        assertFalse(p.scan.contains(Platform.AMAZON));
        assertTrue(p.intro("poco m8", false).startsWith("I can only open Amazon, not read it."));
    }

    @Test public void namedAmazonNotInstalledSaysSo() {
        ScanPlan p = ScanPlan.make(Collections.singletonList(Platform.AMAZON), new ArrayList<>(), new AppHealth(), NOW);
        assertTrue(p.scan.isEmpty());
        assertEquals("Amazon isn't installed.", p.notes(false));
        assertNull(p.firstOpenable());
    }

    @Test public void dominosIsOpenOnlyForPizza() {
        ScanPlan p = ScanPlan.make(Platform.foodFor("pizza"), PHONE, new AppHealth(), NOW);
        assertEquals(Arrays.asList(Platform.ZOMATO, Platform.SWIGGY), p.scan);
        assertEquals("I can only open Domino's, not read it.", p.notes(false));
    }

    @Test public void anAppThatFailedTwiceIsSkippedThenRetriedAfterTheCoolOff() {
        AppHealth h = new AppHealth();
        h.recordRead(Platform.MEESHO, false, NOW - 1000);
        ScanPlan once = ScanPlan.make(Platform.ofKind(Platform.Kind.SHOPPING), PHONE, h, NOW);
        assertTrue("one failure is not enough", once.scan.contains(Platform.MEESHO));
        h.recordRead(Platform.MEESHO, false, NOW);
        ScanPlan p = ScanPlan.make(Platform.ofKind(Platform.Kind.SHOPPING), PHONE, h, NOW + 60_000);
        assertEquals(ScanPlan.Why.SKIPPED, p.left.get(Platform.MEESHO));
        assertTrue(p.intro("poco m8", false).contains("I'm skipping Meesho for now: I couldn't read it the last few times."));
        assertEquals(Arrays.asList(Platform.FLIPKART, Platform.SHOPSY), p.scan);
        ScanPlan later = ScanPlan.make(Platform.ofKind(Platform.Kind.SHOPPING), PHONE, h, NOW + AppHealth.COOL_OFF_MS + 1);
        assertTrue(later.scan.contains(Platform.MEESHO));
        // A named app is always tried, even after failures.
        ScanPlan named = ScanPlan.make(Collections.singletonList(Platform.MEESHO), PHONE, h, NOW + 60_000);
        assertEquals(Collections.singletonList(Platform.MEESHO), named.scan);
        // A good read clears it.
        h.recordRead(Platform.MEESHO, true, NOW + 70_000);
        assertFalse(h.skip(Platform.MEESHO, NOW + 80_000));
    }

    @Test public void progressBetweenAppsAndPartialAnswers() {
        assertEquals("Flipkart: 8 results. Now Meesho, 2 of 3.", ScanPlan.progress(Platform.FLIPKART, 8, Platform.MEESHO, 2, 3, false));
        assertEquals("Couldn't read Shopsy. Now Meesho, 3 of 3.", ScanPlan.progress(Platform.SHOPSY, 0, Platform.MEESHO, 3, 3, false));
        assertEquals("That was taking too long, so this is a partial answer. I didn't get to Meesho.",
                ScanPlan.stopped(ScanBudget.Stop.TIME, Collections.singletonList(Platform.MEESHO), false));
        assertTrue(ScanPlan.stopped(ScanBudget.Stop.MEMORY, Arrays.asList(Platform.SHOPSY, Platform.MEESHO), false)
                .endsWith("low on memory, so I stopped early and this is a partial answer. I didn't get to Shopsy and Meesho."));
        assertEquals("", ScanPlan.stopped(ScanBudget.Stop.NONE, new ArrayList<>(), false));
        assertFalse(ScanPlan.progress(Platform.FLIPKART, 1, Platform.MEESHO, 2, 2, true).isEmpty());
    }

    @Test public void budgetStopsForTimeAndMemoryAndUser() {
        long start = NOW;
        assertEquals(ScanBudget.Stop.NONE, ScanBudget.beforeNextApp(false, start, start + 10_000, false, 100L << 20));
        assertEquals(ScanBudget.Stop.TIME, ScanBudget.beforeNextApp(false, start, start + ScanBudget.TOTAL_MS, false, 100L << 20));
        assertEquals(ScanBudget.Stop.MEMORY, ScanBudget.beforeNextApp(false, start, start + 1000, true, 100L << 20));
        assertEquals(ScanBudget.Stop.MEMORY, ScanBudget.beforeNextApp(false, start, start + 1000, false, 10L << 20));
        assertEquals(ScanBudget.Stop.USER, ScanBudget.beforeNextApp(true, start, start + 1000, true, 0));
        assertEquals(start + 5_000 + ScanBudget.PER_APP_MS, ScanBudget.appDeadline(start, start + 5_000));
        assertEquals(start + ScanBudget.TOTAL_MS, ScanBudget.appDeadline(start, start + ScanBudget.TOTAL_MS - 5_000));
        // Three apps fit inside the total at their full cap.
        assertTrue(3 * ScanBudget.PER_APP_MS <= ScanBudget.TOTAL_MS);
    }

    @Test public void versionChangeIsWarnedOncePerVersion() {
        AppHealth h = new AppHealth();
        assertFalse(h.versionWarning(Platform.FLIPKART, Platform.FLIPKART.verifiedVersion));
        assertFalse(h.versionWarning(Platform.FLIPKART, 0));
        assertTrue(h.versionWarning(Platform.FLIPKART, Platform.FLIPKART.verifiedVersion + 100));
        assertFalse("said once", h.versionWarning(Platform.FLIPKART, Platform.FLIPKART.verifiedVersion + 100));
        AppHealth back = AppHealth.decode(h.encode());
        assertFalse("remembered across restarts", back.versionWarning(Platform.FLIPKART, Platform.FLIPKART.verifiedVersion + 100));
        assertTrue("a newer update warns again", back.versionWarning(Platform.FLIPKART, Platform.FLIPKART.verifiedVersion + 200));
        assertFalse("Amazon was never verified: no version line", h.versionWarning(Platform.AMAZON, 5));
        assertEquals("Flipkart has updated since I last checked it, so reading it may be less reliable.", ScanPlan.updated(Platform.FLIPKART, false));
    }

    @Test public void healthSurvivesEncodingAndIgnoresJunk() {
        AppHealth h = new AppHealth();
        h.recordRead(Platform.SWIGGY, false, NOW);
        h.recordRead(Platform.SWIGGY, false, NOW);
        AppHealth back = AppHealth.decode(h.encode() + "NOPE|1|2|3\ngarbage\n");
        assertEquals(2, back.failures(Platform.SWIGGY));
        assertTrue(back.skip(Platform.SWIGGY, NOW + 1));
        assertEquals(0, AppHealth.decode(null).failures(Platform.SWIGGY));
    }

    @Test public void everyReadablePlatformHasAVerifiedVersion() {
        for (Platform p : Platform.values()) {
            if (p.canRead()) assertTrue(p.label, p.verifiedVersion > 0);
            assertEquals("only Flipkart has a real offer page captured: the others' advice stays estimated", p == Platform.FLIPKART, p.offerPageVerified());
        }
    }
}
