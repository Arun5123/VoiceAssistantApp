package com.example.voiceassistant.features.billdue;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Looper;
import android.provider.Telephony;

import com.example.voiceassistant.assist.FakeConversation;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowAlarmManager;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Bill due questions and alerts on Robolectric: the real SMS inbox read (a fake provider), the
 * real store and the real reminder alarm. Nothing is paid; "paid" is only what the user says.
 */
@RunWith(RobolectricTestRunner.class)
public class BillDueConversationTest {
    private Application app;
    private FakeConversation c;
    private final BillDueFeature feature = new BillDueFeature();

    /** The inbox: an electricity bill due tomorrow, sent two days ago. */
    public static class FakeInbox extends ContentProvider {
        @Override public boolean onCreate() { return true; }

        @Override
        public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
            MatrixCursor m = new MatrixCursor(new String[]{Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE});
            String due = LocalDate.now().plusDays(1).format(DateTimeFormatter.ofPattern("dd-MM-yyyy"));
            m.addRow(new Object[]{"VM-TNEBLT", "Your electricity bill of Rs.1,240.00 is due on " + due + ". Pay online to avoid disconnection.",
                    System.currentTimeMillis() - 2 * 86_400_000L});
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
    }

    private void withBillSms() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_SMS);
        Robolectric.buildContentProvider(FakeInbox.class).create("sms");
    }

    private void ask(String command) {
        assertTrue(command, feature.matches(command));
        int before = c.said.size();
        feature.handle(c, command);
        waitFor(() -> c.said.size() >= before + 2 || c.waiting());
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

    /** Bill reminder alarms booked with the feature's receiver. */
    private int reminderAlarms() {
        int n = 0;
        for (ShadowAlarmManager.ScheduledAlarm a : shadowOf(app.getSystemService(AlarmManager.class)).getScheduledAlarms()) {
            Intent i = a.operation == null ? null : shadowOf(a.operation).getSavedIntent();
            if (i != null && i.getComponent() != null && i.getComponent().getClassName().equals(BillDue.Receiver.class.getName())
                    && i.hasExtra("billdue_remind")) n++;
        }
        return n;
    }

    @Test
    public void withoutSmsPermissionItNamesTheButton() {
        feature.handle(c, "any bills due this week");
        assertEquals("I need permission to read your messages first. In Settings, tap Allow feature permissions.", c.last());
        assertFalse(c.waiting());
    }

    @Test
    public void weekAnswerThenYesBooksTheMorningReminder() {
        withBillSms();
        ask("any bills due this week");
        String s = c.last();
        assertTrue(s, s.contains("1,240"));
        assertTrue(s, s.endsWith("Shall I remind you tomorrow morning?"));
        assertTrue(c.user("yes"));
        assertEquals("Okay, I'll remind you tomorrow at 9 in the morning.", c.last());
        assertEquals(1, reminderAlarms());
    }

    @Test
    public void noBooksNothingAndPaidIsRemembered() {
        withBillSms();
        ask("any bills due this week");
        assertTrue(c.user("no"));
        assertEquals("Okay, no reminder then.", c.last());
        assertEquals(0, reminderAlarms());

        ask("when is my electricity bill due");
        assertTrue(c.last(), c.waiting());
        assertTrue(c.user("i already paid it"));
        assertEquals("Great, then I won't remind you about it.", c.last());
        assertTrue(BillDue.scan(app).get(0).paid);
    }

    @Test
    public void unrelatedReplyRunsAsANewCommand() {
        withBillSms();
        ask("any bills due this week");
        assertFalse(c.user("what's the weather in chennai"));
        assertEquals(0, reminderAlarms());
    }

    @Test
    public void eveningAlertLaterThenPaid() {
        withBillSms();
        List<DueBill> bills = BillScan.toAlert(BillDue.scan(app), LocalDate.now(), java.util.Collections.emptySet());
        assertEquals(1, bills.size());
        BillAlert.evening(c, bills, LocalDate.now(), BillDue.actions(app));
        assertTrue(c.last(), c.last().startsWith("Heads up: your"));
        assertTrue(c.last(), c.last().endsWith("Shall I remind you again tomorrow morning?"));
        assertTrue(c.user("i paid it, don't remind me"));
        assertEquals("Great, then I won't remind you about it.", c.last());
        assertEquals(0, reminderAlarms());
        assertTrue(BillDue.scan(app).get(0).paid);
    }

    @Test
    public void eveningWithoutPermissionIsQuiet() {
        BillDue.evening(app); // no READ_SMS: nothing read, nothing said, no crash
        shadowOf(Looper.getMainLooper()).idle();
        assertTrue(c.said.isEmpty());
    }

    @Test
    public void turningAlertsOffAndOn() {
        feature.handle(c, "stop bill alerts");
        assertEquals("Okay, no more bill due alerts.", c.last());
        assertFalse(BillDue.isOn(app));
        feature.handle(c, "start bill alerts");
        assertTrue(BillDue.isOn(app));
    }
}
