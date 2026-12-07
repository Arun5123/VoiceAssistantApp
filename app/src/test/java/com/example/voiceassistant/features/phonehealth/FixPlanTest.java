package com.example.voiceassistant.features.phonehealth;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class FixPlanTest {
    private static final MediaFile DUP = new MediaFile("u", "IMG-1 (1).jpg",
            "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/", 3 * Sizes.MB, 0);

    @Test
    public void fullReportOffersEverythingThatApplies() {
        Snapshot s = FixturesTest.snapshot();
        s.duplicates.add(DUP);
        List<FixPlan.Step> steps = FixPlan.steps(s, PhoneHealthCommand.Kind.REPORT);
        assertEquals(Arrays.asList(FixPlan.Step.OWN_CACHE, FixPlan.Step.APP_CACHES, FixPlan.Step.OLD_DOWNLOADS,
                FixPlan.Step.DUPLICATES, FixPlan.Step.UNUSED_APPS, FixPlan.Step.BATTERY_SETTINGS), steps);
    }

    @Test
    public void cleanLeavesBatteryOut() {
        List<FixPlan.Step> steps = FixPlan.steps(FixturesTest.snapshot(), PhoneHealthCommand.Kind.CLEAN);
        assertTrue(!steps.contains(FixPlan.Step.BATTERY_SETTINGS));
        assertTrue(steps.contains(FixPlan.Step.APP_CACHES));
    }

    @Test
    public void withoutUsageAccessAskForIt() {
        Snapshot s = FixturesTest.snapshot();
        s.usageAccess = false;
        assertEquals(Arrays.asList(FixPlan.Step.OWN_CACHE, FixPlan.Step.USAGE_ACCESS), FixPlan.steps(s, PhoneHealthCommand.Kind.CACHES));
        assertEquals(Arrays.asList(FixPlan.Step.USAGE_ACCESS), FixPlan.steps(s, PhoneHealthCommand.Kind.UNUSED));
        assertEquals(Arrays.asList(FixPlan.Step.OLD_DOWNLOADS), FixPlan.steps(s, PhoneHealthCommand.Kind.FILES));
    }

    @Test
    public void healthyPhoneHasNothingToFix() {
        Snapshot s = FixturesTest.snapshot();
        s.apps.clear();
        s.files.clear();
        s.ownCacheBytes = 100;
        assertTrue(FixPlan.steps(s, PhoneHealthCommand.Kind.REPORT).isEmpty());
        assertEquals(Arrays.asList(FixPlan.Step.BATTERY_SETTINGS), FixPlan.steps(s, PhoneHealthCommand.Kind.BATTERY));
    }
}
