package com.example.voiceassistant.features.perms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class PermsLogicTest {
    private static Set<String> ids(List<PermItem> l) {
        Set<String> s = new HashSet<>();
        for (PermItem i : l) s.add(i.id);
        return s;
    }

    @Test
    public void listDependsOnAndroidVersion() {
        Set<String> old = ids(PermCatalog.items(30));
        Set<String> mid = ids(PermCatalog.items(33));
        Set<String> top = ids(PermCatalog.items(35));
        assertFalse(old.contains(PermCatalog.NOTIFICATIONS));
        assertFalse(old.contains(PermCatalog.ALARMS) && !mid.contains(PermCatalog.ALARMS));
        assertTrue(mid.contains(PermCatalog.NOTIFICATIONS) && mid.contains(PermCatalog.AUDIO));
        assertFalse(mid.contains(PermCatalog.FULLSCREEN));
        assertTrue(top.contains(PermCatalog.FULLSCREEN));
        for (String must : new String[]{PermCatalog.MIC, PermCatalog.ACCESSIBILITY, PermCatalog.LISTENER, PermCatalog.USAGE,
                PermCatalog.OVERLAY, PermCatalog.BATTERY, PermCatalog.DIALER, PermCatalog.SCREENING}) {
            assertTrue(must, top.contains(must));
        }
    }

    @Test
    public void everyItemHasWordsInBothLanguages() {
        for (PermItem i : PermCatalog.items(35)) {
            assertFalse(i.id, i.titleEn.isEmpty() || i.titleTa.isEmpty() || i.whyEn.isEmpty() || i.whyTa.isEmpty());
            assertEquals(i.id, i.kind == PermItem.Kind.RUNTIME, !i.perms.isEmpty());
        }
    }

    @Test
    public void grantedItemsAreNotTickedByDefault() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> i.id.equals(PermCatalog.MIC) || i.id.equals(PermCatalog.OVERLAY));
        Set<String> ticks = PermCatalog.defaultTicks(rows);
        assertFalse(ticks.contains(PermCatalog.MIC));
        assertFalse(ticks.contains(PermCatalog.OVERLAY));
        assertTrue(ticks.contains(PermCatalog.CONTACTS));
        assertFalse("owner's-choice roles are not pre-ticked", ticks.contains(PermCatalog.DIALER));
        assertFalse(ticks.contains(PermCatalog.DND));
        assertEquals(PermCatalog.items(35).size() - 2, PermCatalog.offCount(rows));
    }

    @Test
    public void probeFailureCountsAsOff() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> {
            throw new IllegalStateException("boom");
        });
        assertEquals(PermCatalog.items(35).size(), PermCatalog.offCount(rows));
    }

    @Test
    public void planBatchesRuntimeOnceAndSkipsGranted() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> i.id.equals(PermCatalog.MIC));
        Set<String> sel = new HashSet<>(Arrays.asList(PermCatalog.MIC, PermCatalog.CONTACTS, PermCatalog.SMS, PermCatalog.PHONE));
        Set<String> already = new HashSet<>(Arrays.asList("android.permission.READ_CONTACTS", "android.permission.CALL_PHONE"));
        PermPlan plan = PermPlan.build(rows, sel, already);
        assertFalse(plan.runtimePerms.contains("android.permission.RECORD_AUDIO"));
        assertFalse(plan.runtimePerms.contains("android.permission.READ_CONTACTS"));
        assertTrue(plan.runtimePerms.contains("android.permission.WRITE_CONTACTS"));
        assertTrue(plan.runtimePerms.contains("android.permission.READ_SMS"));
        assertEquals(new HashSet<>(plan.runtimePerms).size(), plan.runtimePerms.size());
        assertTrue(plan.secure.isEmpty() && plan.specials.isEmpty());
    }

    @Test
    public void specialsFollowTheFixedOrderWhateverWasTicked() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> i.id.equals(PermCatalog.OVERLAY));
        Set<String> sel = new HashSet<>(Arrays.asList(PermCatalog.SCREENING, PermCatalog.DIALER, PermCatalog.BATTERY, PermCatalog.USAGE,
                PermCatalog.OVERLAY, PermCatalog.ALARMS, PermCatalog.FULLSCREEN, PermCatalog.ACCESSIBILITY, PermCatalog.LISTENER));
        PermPlan plan = PermPlan.build(rows, sel, null);
        List<String> order = new ArrayList<>();
        for (PermItem i : plan.specials) order.add(i.id);
        assertEquals(Arrays.asList(PermCatalog.USAGE, PermCatalog.BATTERY, PermCatalog.ALARMS, PermCatalog.FULLSCREEN,
                PermCatalog.DIALER, PermCatalog.SCREENING), order);
        assertEquals(2, plan.secure.size());
    }

    @Test
    public void guidedPutsUnreachedSecureItemsFirst() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> false);
        PermPlan plan = PermPlan.build(rows, new HashSet<>(Arrays.asList(PermCatalog.ACCESSIBILITY, PermCatalog.USAGE)), null);
        List<PermItem> g = plan.guided(plan.secure);
        assertEquals(PermCatalog.ACCESSIBILITY, g.get(0).id);
        assertEquals(PermCatalog.USAGE, g.get(1).id);
        assertEquals(1, plan.guided(new ArrayList<PermItem>()).size());
    }

    @Test
    public void nothingSelectedIsAnEmptyPlan() {
        assertTrue(PermPlan.build(PermCatalog.rows(35, i -> false), new HashSet<String>(), null).isEmpty());
    }

    @Test
    public void promptRules() {
        long day = PermsPrompt.DAY_MS;
        assertTrue("first run with something off", PermsPrompt.shouldShow(false, 0, true, 0, 5 * day));
        assertFalse("first run, all on", PermsPrompt.shouldShow(false, 0, false, 0, 5 * day));
        assertFalse("nothing chosen is off", PermsPrompt.shouldShow(true, 0, true, 0, 5 * day));
        assertFalse("shown an hour ago", PermsPrompt.shouldShow(true, 2, true, 5 * day - 3_600_000L, 5 * day));
        assertTrue("shown yesterday", PermsPrompt.shouldShow(true, 2, true, 4 * day - 1, 5 * day));
    }

    @Test
    public void offChosenIgnoresDontAskAndGranted() {
        List<PermCatalog.Row> rows = PermCatalog.rows(35, i -> i.id.equals(PermCatalog.MIC));
        Set<String> chosen = new HashSet<>(Arrays.asList(PermCatalog.MIC, PermCatalog.SMS, PermCatalog.CAMERA));
        Set<String> dont = new HashSet<>(Arrays.asList(PermCatalog.CAMERA));
        assertEquals(1, PermsPrompt.offChosen(rows, chosen, dont));
        assertEquals(0, PermsPrompt.offChosen(rows, null, null));
    }
}
