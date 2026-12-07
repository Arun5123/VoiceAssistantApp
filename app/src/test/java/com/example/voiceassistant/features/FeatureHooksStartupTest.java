package com.example.voiceassistant.features;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.voiceassistant.features.StartupPlan.Epoch;
import com.example.voiceassistant.features.StartupPlan.Kind;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Batch 15: the schedule-epoch decision and the app-start hook inventory (pure JVM, no Android calls). */
public class FeatureHooksStartupTest {

    private static final long HOUR = 60L * 60 * 1000;
    private static final long T = 1_800_000_000_000L;
    private static final String KEY = StartupPlan.key(2, 111, 40, "Asia/Kolkata", 19_800_000);

    private static Epoch stored() {
        return new Epoch(KEY, T - 5 * HOUR, T);
    }

    private static Epoch now(String key, long bootWall, long at) {
        return new Epoch(key, bootWall, at);
    }

    // ------------------------------------------------------------------ the decision

    @Test
    public void unchangedKeySkipsTheAlarmHooks() {
        assertNull(StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR + 3_000, T + HOUR), true, false));
    }

    @Test
    public void firstStartRuns() {
        assertEquals("first", StartupPlan.needReason(null, now(KEY, T, T), true, false));
        assertEquals("first", StartupPlan.needReason(new Epoch("", 0, 0), now(KEY, T, T), true, false));
    }

    @Test
    public void bootRuns() {
        String rebooted = StartupPlan.key(2, 111, 41, "Asia/Kolkata", 19_800_000);
        assertEquals("key", StartupPlan.needReason(stored(), now(rebooted, T + HOUR - 60_000, T + HOUR), true, false));
        // Boot count unreadable (-1 both times): the boot's wall-clock time still moves.
        String noCount = StartupPlan.key(2, 111, -1, "Asia/Kolkata", 19_800_000);
        Epoch before = new Epoch(noCount, T - 5 * HOUR, T);
        assertEquals("clock", StartupPlan.needReason(before, now(noCount, T + HOUR - 60_000, T + HOUR), true, false));
    }

    @Test
    public void updateRuns() {
        // The daily build keeps versionCode 2, so lastUpdateTime carries the update.
        String updated = StartupPlan.key(2, 222, 40, "Asia/Kolkata", 19_800_000);
        assertEquals("key", StartupPlan.needReason(stored(), now(updated, T - 5 * HOUR, T + HOUR), true, false));
        String bumped = StartupPlan.key(3, 111, 40, "Asia/Kolkata", 19_800_000);
        assertEquals("key", StartupPlan.needReason(stored(), now(bumped, T - 5 * HOUR, T + HOUR), true, false));
    }

    @Test
    public void timeAndZoneChangesRun() {
        String zone = StartupPlan.key(2, 111, 40, "Asia/Dubai", 14_400_000);
        assertEquals("key", StartupPlan.needReason(stored(), now(zone, T - 5 * HOUR, T + HOUR), true, false));
        String dst = StartupPlan.key(2, 111, 40, "Asia/Kolkata", 23_400_000);
        assertEquals("key", StartupPlan.needReason(stored(), now(dst, T - 5 * HOUR, T + HOUR), true, false));
        // Clock set forward 10 minutes: the boot's wall-clock time moves by 10 minutes.
        assertEquals("clock", StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR + 10 * 60_000, T + HOUR), true, false));
        // A small NTP correction does not count.
        assertNull(StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR - 30_000, T + HOUR), true, false));
    }

    @Test
    public void forceStopAndStaleRun() {
        assertEquals("sentinel", StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR, T + HOUR), false, false));
        assertEquals("stopped", StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR, T + HOUR), true, true));
        assertEquals("stale", StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR, T + StartupPlan.STALE_MS), true, false));
        assertEquals("stale", StartupPlan.needReason(stored(), now(KEY, T - 5 * HOUR, T - 1), true, false));
        assertEquals("no-epoch", StartupPlan.needReason(stored(), null, true, false));
    }

    @Test
    public void exitReasonsThatClearAlarms() {
        assertTrue(StartupPlan.exitClearsAlarms(10)); // USER_REQUESTED (force stop)
        assertTrue(StartupPlan.exitClearsAlarms(11)); // USER_STOPPED
        assertTrue(StartupPlan.exitClearsAlarms(15)); // PACKAGE_STATE_CHANGE
        assertTrue(StartupPlan.exitClearsAlarms(16)); // PACKAGE_UPDATED
        assertFalse(StartupPlan.exitClearsAlarms(3)); // LOW_MEMORY
        assertFalse(StartupPlan.exitClearsAlarms(4)); // CRASH
    }

    @Test
    public void timingLine() {
        assertEquals("startup ms main=12 bg=40 hooks=24 skipped=21 schedule=skip", StartupPlan.timingLine(12, 40, 24, 21, null));
        assertEquals("startup ms main=90 bg=40 hooks=45 skipped=0 schedule=key", StartupPlan.timingLine(90, 40, 45, 0, "key"));
    }

    // ------------------------------------------------------------------ the inventory

    /** Every app-start hook and its class. Adding a hook to FeatureHooks without adding it here fails the build's tests. */
    private static Map<String, Kind> inventory() {
        Map<String, Kind> m = new LinkedHashMap<>();
        m.put("greeting.daily", Kind.SCHEDULE);
        m.put("guard.outbound", Kind.MAIN);
        m.put("guard.privateValues", Kind.MAIN);
        m.put("lists.warmUp", Kind.BACKGROUND);
        m.put("playlists.warm", Kind.MAIN);
        m.put("karaoke.resolver", Kind.MAIN);
        m.put("habits.init", Kind.MAIN);
        m.put("routines.reschedule", Kind.SCHEDULE);
        m.put("briefing.rainAlerts", Kind.SCHEDULE);
        m.put("timetools.focus", Kind.SCHEDULE);
        m.put("comms.init", Kind.MAIN);
        m.put("autoreply.init", Kind.MAIN);
        m.put("digest.learning.meetingprep", Kind.MAIN);
        m.put("health.reschedule", Kind.SCHEDULE);
        m.put("places.leaveAlerts", Kind.SCHEDULE);
        m.put("diary.eveningCheckIn", Kind.SCHEDULE);
        m.put("geo.fences", Kind.SCHEDULE);
        m.put("meds.reschedule", Kind.SCHEDULE);
        m.put("billdue.schedule", Kind.SCHEDULE);
        m.put("wordquiz.evening", Kind.SCHEDULE);
        m.put("widget.refresh", Kind.BACKGROUND);
        m.put("friend.alarms", Kind.SCHEDULE);
        m.put("expenses.schedule", Kind.SCHEDULE);
        m.put("wishes.morning", Kind.SCHEDULE);
        m.put("callnotes.listen", Kind.MAIN);
        m.put("callfollow.init", Kind.MAIN);
        m.put("family.evening", Kind.SCHEDULE);
        m.put("followups.init", Kind.MAIN);
        m.put("subscriptions.alerts", Kind.SCHEDULE);
        m.put("invest.dividends", Kind.SCHEDULE);
        m.put("easy.init", Kind.MAIN);
        m.put("trader.clock", Kind.BACKGROUND);
        m.put("devkit.clock", Kind.SCHEDULE);
        m.put("groupmsg.init", Kind.MAIN);
        m.put("callguard.init", Kind.MAIN);
        m.put("triggers.warmUp", Kind.BACKGROUND);
        m.put("readaloud.init", Kind.MAIN);
        m.put("focusfilter.init", Kind.MAIN);
        m.put("vault.reminders", Kind.BACKGROUND);
        m.put("ledger.catchUp", Kind.BACKGROUND);
        m.put("sheets.refresh", Kind.SCHEDULE);
        m.put("shortcuts.init", Kind.MAIN);
        m.put("companion.init", Kind.MAIN);
        m.put("world.schedule", Kind.SCHEDULE);
        m.put("world.markets", Kind.MAIN);
        m.put("markets.clock", Kind.SCHEDULE);
        m.put("delivery.schedule", Kind.SCHEDULE);
        m.put("datareview.warm", Kind.BACKGROUND);
        return m;
    }

    @Test
    public void everyAppStartHookIsClassified() {
        // Building the list only creates the lambdas; no hook runs, so no Context is needed.
        List<FeatureHooks.StartHook> hooks = FeatureHooks.appStartHooks(null);
        Map<String, Kind> actual = new LinkedHashMap<>();
        for (FeatureHooks.StartHook h : hooks) {
            assertNotNull("hook without a class: " + h.name, h.kind);
            assertNull("hook listed twice: " + h.name, actual.put(h.name, h.kind));
        }
        assertEquals("FeatureHooks.appStartHooks changed: classify the new hook (FOR-AGENTS.md, App-start hooks) and add it here",
                inventory(), actual);
    }

    @Test
    public void onAppStartRunsNothingOutsideTheList() {
        String src = source();
        int start = src.indexOf("public static void onAppStart(Context context)");
        assertTrue(start > 0);
        int end = src.indexOf("\n    }\n", start);
        String body = src.substring(start, end);
        assertFalse("add app-start hooks to appStartHooks with a Kind, not as safely(...) in onAppStart", body.contains("safely(\""));
    }

    @Test
    public void vaultStaysOutOfTheSkippableSet() {
        // VaultStore.load registers the vault's numbers as private values (OutboundGuard): it must run on every start.
        assertTrue(inventory().get("vault.reminders") != Kind.SCHEDULE);
    }

    private static String source() {
        String rel = "src/main/java/com/example/voiceassistant/features/FeatureHooks.java";
        for (String base : new String[]{"", "app/"}) {
            File f = new File(base + rel);
            if (f.isFile()) {
                try {
                    return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                } catch (java.io.IOException e) {
                    throw new AssertionError(e);
                }
            }
        }
        throw new AssertionError("FeatureHooks.java not found from " + new File("").getAbsolutePath());
    }
}
