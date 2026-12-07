package com.example.voiceassistant.features.survival.robolectric;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Intent;

import com.example.voiceassistant.features.survival.Survival;
import com.example.voiceassistant.features.survival.WatchdogReceiver;
import com.example.voiceassistant.receivers.BootReceiver;
import com.example.voiceassistant.utils.ConfigManager;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlarmManager;

import java.io.File;
import java.lang.reflect.Field;

/**
 * The Android glue of "survive" on a simulated Android 15 (Robolectric): BootReceiver.onReceive,
 * Survival.onBoot / scheduleWatchdog, Survival.watchdog and the once-per-stop dedupe in notifyStopped.
 * The pure rules are in SurvivalLogicTest / SurvivalFixTest; this checks the real alarm and notification calls.
 *
 * Lives in a sub-folder on purpose: the JVM kits glob features/survival/*.java without Robolectric on the classpath.
 * Permissions are granted to the simulated app only (never through adb).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class SurvivalGlueTest {
    private static final String CHANNEL = "jarvis_survival";
    private Application app;

    @Before
    public void setUp() throws Exception {
        resetSurvivalStore(); // Survival caches its store; each test has a fresh files dir
        app = RuntimeEnvironment.getApplication();
        // ApplicationClass.onCreate may have booked alarms or posted notifications already: start from nothing.
        ShadowAlarmManager sam = shadowOf(app.getSystemService(AlarmManager.class));
        for (ShadowAlarmManager.ScheduledAlarm a : sam.getScheduledAlarms()) {
            if (a.operation != null) app.getSystemService(AlarmManager.class).cancel(a.operation);
        }
        nm().cancelAll();
        ConfigManager.setAssistantEnabled(app, true);
        ConfigManager.setStartOnBoot(app, false);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO); // so the watchdog can only notify
    }

    @After
    public void tearDown() throws Exception {
        resetSurvivalStore();
    }

    // ------------------------------------------------------------------ BootReceiver

    @Test
    public void aRebootWithStartOnBootOffBooksNoWatchdogAndPostsNothing() {
        boot(Intent.ACTION_BOOT_COMPLETED);
        assertEquals("no 15-minute watchdog after a reboot with start-on-boot off", 0, watchdogAlarms());
        assertEquals("no 'stopped listening' alert", 0, survivalNotifications());
    }

    @Test
    public void aRebootWithStartOnBootOnBooksTheWatchdogAndPostsOneTapToStart() {
        ConfigManager.setStartOnBoot(app, true);
        boot(Intent.ACTION_BOOT_COMPLETED);
        assertEquals(1, watchdogAlarms());
        // Android 14+: a mic service can't start from BOOT_COMPLETED, so one notification says so.
        assertEquals(1, survivalNotifications());
        assertEquals("Jarvis stopped listening, tap to restart",
                String.valueOf(survivalNotification().extras.getCharSequence(Notification.EXTRA_TITLE)));
        assertEquals("The phone restarted.",
                String.valueOf(survivalNotification().extras.getCharSequence(Notification.EXTRA_TEXT)));
    }

    @Test
    public void anUpdateBringsJarvisBackEvenWithStartOnBootOff() {
        boot(Intent.ACTION_MY_PACKAGE_REPLACED);
        assertEquals(1, watchdogAlarms());
        assertEquals(1, survivalNotifications());
        assertEquals("Jarvis was updated.",
                String.valueOf(survivalNotification().extras.getCharSequence(Notification.EXTRA_TEXT)));
    }

    @Test
    public void jarvisSwitchedOffStaysOffAfterARebootOrAnUpdate() {
        ConfigManager.setAssistantEnabled(app, false);
        ConfigManager.setStartOnBoot(app, true);
        boot(Intent.ACTION_BOOT_COMPLETED);
        boot(Intent.ACTION_MY_PACKAGE_REPLACED);
        assertEquals(0, watchdogAlarms());
        assertEquals(0, survivalNotifications());
    }

    @Test
    public void otherBroadcastsAreIgnored() {
        ConfigManager.setStartOnBoot(app, true);
        new BootReceiver().onReceive(app, new Intent(Intent.ACTION_SCREEN_ON));
        assertEquals(0, watchdogAlarms());
        assertEquals(0, survivalNotifications());
    }

    // ------------------------------------------------------------------ the watchdog

    @Test
    public void theWatchdogPostsOneNotificationPerStop() {
        Survival.store(app).touchHeartbeat(System.currentTimeMillis() - 20 * 60_000L);
        fireWatchdog();
        assertEquals(1, survivalNotifications());
        assertEquals("the watchdog re-books itself", 1, watchdogAlarms());
        nm().cancelAll(); // the user swipes it away
        fireWatchdog();
        fireWatchdog();
        assertEquals("the same stop never notifies twice", 0, survivalNotifications());
        assertEquals(1, watchdogAlarms());
    }

    @Test
    public void aNewStopNotifiesAgain() {
        File beat = new File(new File(app.getFilesDir(), "survival"), "heartbeat");
        Survival.store(app).touchHeartbeat(System.currentTimeMillis());
        assertTrue(beat.setLastModified(System.currentTimeMillis() - 60 * 60_000L));
        fireWatchdog();
        nm().cancelAll();
        // Jarvis ran again later and stopped again: a newer heartbeat is a new stop.
        assertTrue(beat.setLastModified(System.currentTimeMillis() - 20 * 60_000L));
        fireWatchdog();
        assertEquals(1, survivalNotifications());
    }

    @Test
    public void theWatchdogDoesNothingWhenJarvisIsSwitchedOff() {
        ConfigManager.setAssistantEnabled(app, false);
        fireWatchdog();
        assertEquals("no alarm re-booked", 0, watchdogAlarms());
        assertEquals(0, survivalNotifications());
    }

    @Test
    public void theWatchdogIgnoresOtherActions() {
        new WatchdogReceiver().onReceive(app, new Intent("something.else"));
        new WatchdogReceiver().onReceive(app, null);
        assertEquals(0, watchdogAlarms());
        assertEquals(0, survivalNotifications());
    }

    @Test
    public void aStopNotPostedForLackOfPermissionIsPostedOnceAllowed() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Survival.notifyStopped(app, Survival.Why.WATCHDOG, 5_000L);
        assertEquals(0, survivalNotifications());
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        Survival.notifyStopped(app, Survival.Why.WATCHDOG, 5_000L);
        assertEquals("a refused post doesn't use up the stop", 1, survivalNotifications());
        nm().cancelAll();
        Survival.notifyStopped(app, Survival.Why.WATCHDOG, 5_000L);
        Survival.notifyStopped(app, Survival.Why.WATCHDOG, 4_000L); // an older stop
        assertEquals(0, survivalNotifications());
    }

    @Test
    public void theAlertChannelIsHighImportanceAndAlertsVisibleSeesItSwitchedOff() {
        Survival.notifyStopped(app, Survival.Why.WATCHDOG, 7_000L);
        android.app.NotificationChannel ch = nm().getNotificationChannel(CHANNEL);
        assertEquals(NotificationManager.IMPORTANCE_HIGH, ch.getImportance());
        assertTrue(Survival.alertsVisible(app));
        // The user switches the "Jarvis stopped listening" channel off in Settings (Robolectric hands out the stored channel).
        ch.setImportance(NotificationManager.IMPORTANCE_NONE);
        assertEquals(NotificationManager.IMPORTANCE_NONE, nm().getNotificationChannel(CHANNEL).getImportance());
        assertFalse("alert channel off", Survival.alertsVisible(app));
        ch.setImportance(NotificationManager.IMPORTANCE_HIGH);
        assertTrue(Survival.alertsVisible(app));
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        assertFalse("no POST_NOTIFICATIONS", Survival.alertsVisible(app));
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(nm()).setNotificationsEnabled(false);
        assertFalse("app notifications off", Survival.alertsVisible(app));
    }

    // ------------------------------------------------------------------ helpers

    private void boot(String action) {
        new BootReceiver().onReceive(app, new Intent(action));
    }

    private void fireWatchdog() {
        new WatchdogReceiver().onReceive(app, new Intent("com.example.voiceassistant.action.WATCHDOG"));
    }

    private NotificationManager nm() {
        return app.getSystemService(NotificationManager.class);
    }

    private int watchdogAlarms() {
        int n = 0;
        for (ShadowAlarmManager.ScheduledAlarm a : shadowOf(app.getSystemService(AlarmManager.class)).getScheduledAlarms()) {
            Intent i = a.operation == null ? null : shadowOf(a.operation).getSavedIntent();
            if (i != null && i.getComponent() != null
                    && WatchdogReceiver.class.getName().equals(i.getComponent().getClassName())) n++;
        }
        return n;
    }

    private int survivalNotifications() {
        int n = 0;
        for (Notification x : shadowOf(nm()).getAllNotifications()) if (CHANNEL.equals(x.getChannelId())) n++;
        return n;
    }

    private Notification survivalNotification() {
        for (Notification x : shadowOf(nm()).getAllNotifications()) if (CHANNEL.equals(x.getChannelId())) return x;
        throw new AssertionError("no survival notification");
    }

    private static void resetSurvivalStore() throws Exception {
        Field f = Survival.class.getDeclaredField("store");
        f.setAccessible(true);
        f.set(null, null);
    }
}
