package com.example.voiceassistant.features.missed;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.provider.CallLog;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * "What did I miss?" end to end on Robolectric: the real sources (call log provider, reminder
 * prefs, permissions) feed the spoken catch-up. Nothing is called or run: the actions only record.
 */
@RunWith(RobolectricTestRunner.class)
public class MissedConversationTest {
    private Application app;
    private FakeConversation c;
    private final List<String> calls = new ArrayList<>();
    private final List<String> commands = new ArrayList<>();
    private MissedFeature feature;

    /** Today's call log: one missed call from Ravi a few minutes ago. */
    public static class FakeCallLog extends ContentProvider {
        static long missedAt;

        @Override public boolean onCreate() { return true; }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            MatrixCursor m = new MatrixCursor(new String[]{CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER,
                    CallLog.Calls.TYPE, CallLog.Calls.DATE});
            m.addRow(new Object[]{"Ravi", "9876543210", CallLog.Calls.MISSED_TYPE, missedAt});
            return m;
        }

        @Override public String getType(Uri uri) { return null; }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String s, String[] a) { return 0; }
        @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
    }

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        c = new FakeConversation(app);
        ConfigManager.setOwnerName(app, "Arun");
        feature = new MissedFeature(new MissedFlow.Actions() {
            @Override public void run(Conversation conv, String command) { commands.add(command); }
            @Override public void call(Conversation conv, String name, String number) { calls.add(number); }
        });
    }

    private void ask(String command) {
        assertTrue(feature.matches(command));
        int before = c.said.size();
        feature.handle(c, command);
        // "Let me check..." then the summary once the background read is posted back.
        waitFor(() -> c.said.size() >= before + 2);
    }

    private static void waitFor(BooleanSupplier done) {
        long end = System.currentTimeMillis() + 5000;
        while (!done.getAsBoolean() && System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idle();
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue("timed out", done.getAsBoolean());
    }

    private void withMissedCallFromRavi() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALL_LOG);
        FakeCallLog.missedAt = System.currentTimeMillis() - 60_000;
        Robolectric.buildContentProvider(FakeCallLog.class).create(CallLog.AUTHORITY);
    }

    @Test
    public void noPermissionsSaysCaughtUpAndNamesTheButtons() {
        ask("what did i miss");
        String s = c.last();
        assertTrue(s, s.startsWith("You're all caught up, Arun"));
        assertTrue(s, s.contains("Allow notification reading"));
        assertTrue(s, s.contains("Allow feature permissions"));
        assertFalse(c.waiting());
        assertTrue(calls.isEmpty() && commands.isEmpty());
    }

    @Test
    public void missedCallIsOfferedAndCalledOnlyAfterYes() {
        withMissedCallFromRavi();
        ask("catch me up");
        assertTrue(c.last(), c.last().contains("You missed a call from Ravi"));
        assertTrue(c.last(), c.last().endsWith("Shall I call Ravi back?"));
        assertTrue(calls.isEmpty());
        assertTrue(c.user("yes"));
        assertEquals(List.of("9876543210"), calls);
    }

    @Test
    public void noLeavesItWithoutCalling() {
        withMissedCallFromRavi();
        ask("what did i miss");
        assertTrue(c.user("no"));
        assertEquals("Okay, I'll leave it for now.", c.last());
        assertFalse(c.waiting());
        assertTrue(calls.isEmpty() && commands.isEmpty());
    }

    @Test
    public void unrelatedReplyRunsAsANewCommand() {
        withMissedCallFromRavi();
        ask("what did i miss");
        assertFalse(c.user("what's the weather right now"));
        assertTrue(calls.isEmpty() && commands.isEmpty());
    }

    @Test
    public void reminderLaterTodayIsInTheSummary() throws Exception {
        long at = System.currentTimeMillis() + 60_000;
        // Only meaningful when "later today" is still today.
        java.time.LocalDate today = java.time.LocalDate.now();
        org.junit.Assume.assumeTrue(java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
                .toLocalDate().equals(today));
        app.getSharedPreferences("Reminders", 0).edit()
                .putString("1", new org.json.JSONObject().put("text", "pay the bill").put("at", at).toString()).commit();
        ask("what did i miss");
        assertTrue(c.last(), c.last().contains("pay the bill"));
    }
}
