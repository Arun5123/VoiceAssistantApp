package com.example.voiceassistant.features;

import android.app.ActivityManager;
import android.app.AlarmManager;
import android.app.ApplicationExitInfo;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import com.example.voiceassistant.features.briefing.RainAlerts;
import com.example.voiceassistant.features.comms.CommsModes;
import com.example.voiceassistant.features.device.BatteryAlerts;
import com.example.voiceassistant.features.health.HealthAlarms;
import com.example.voiceassistant.features.lists.MemoryFeature;
import com.example.voiceassistant.features.media.RadioPlayer;
import com.example.voiceassistant.features.recorder.SilenceDetector;
import com.example.voiceassistant.features.recorder.VoiceNotePlayer;
import com.example.voiceassistant.features.recorder.VoiceRecorder;
import com.example.voiceassistant.features.routines.RoutineScheduler;
import com.example.voiceassistant.features.timetools.FocusScheduler;
import com.example.voiceassistant.features.StartupPlan.Kind;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Lifecycle hooks of the feature packages. Each hook runs on its own inside a try/catch, so one
 * failing feature can never stop the app, the boot receiver or the assistant service from starting.
 */
public final class FeatureHooks {
    private static final String TAG = "FeatureHooks";

    private FeatureHooks() {}

    private interface Hook {
        void run();
    }

    private static boolean safely(String name, Hook hook) {
        try {
            hook.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            Log.e(TAG, name + " failed", e);
            return false;
        }
    }

    /** BOOT_COMPLETED and MY_PACKAGE_REPLACED: book the features' alarms again. */
    public static void onBoot(Context context) {
        safely("routines.reschedule", () -> RoutineScheduler.rescheduleAll(context));
        safely("briefing.rainAlerts", () -> RainAlerts.rescheduleAll(context));
        safely("timetools.focus", () -> FocusScheduler.rescheduleAll(context));
        safely("comms.onBoot", () -> CommsModes.onBoot(context));
        safely("schedmsg.onBoot", () -> com.example.voiceassistant.features.schedmsg.SchedMsgs.onBoot(context));
        safely("health.reschedule", () -> HealthAlarms.rescheduleAll(context));
        safely("places.leaveAlerts", () -> com.example.voiceassistant.features.places.LeaveAlerts.schedule(context));
        safely("diary.eveningCheckIn", () -> com.example.voiceassistant.features.diary.EveningCheckIn.schedule(context));
        safely("geo.fences", () -> com.example.voiceassistant.features.geo.GeoFeature.onBoot(context));
        safely("meds.reschedule", () -> com.example.voiceassistant.features.meds.MedsAlarms.rescheduleAll(context));
        safely("billdue.schedule", () -> com.example.voiceassistant.features.billdue.BillDue.schedule(context));
        safely("wordquiz.evening", () -> com.example.voiceassistant.features.wordquiz.WordQuiz.schedule(context));
        safely("widget.refresh", () -> com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context));
        safely("world.schedule", () -> com.example.voiceassistant.features.world.WorldSchedule.start(context));
        safely("markets.clock", () -> com.example.voiceassistant.features.markets.MarketsClock.schedule(context));
        safely("callanswer.presence", () -> com.example.voiceassistant.features.callanswer.OwnerPresence.init(context)); // when the owner last used the phone, and whether they silenced a ring (call answering's "owner is near")
        safely("delivery.schedule", () -> com.example.voiceassistant.features.delivery.DeliverySchedule.schedule(context));
    }

    /** One app-start hook and where it runs (see {@link StartupPlan.Kind}; FOR-AGENTS.md "App-start hooks"). */
    static final class StartHook {
        final String name;
        final Kind kind;
        final Hook body;

        StartHook(String name, Kind kind, Hook body) {
            this.name = name;
            this.kind = kind;
            this.body = body;
        }
    }

    /**
     * Every Application.onCreate hook, in the order they run. A new hook goes here with its Kind (and into
     * FeatureHooksStartupTest's inventory): MAIN for listeners and caches matches() reads, SCHEDULE only for a hook
     * that does nothing but book alarms the system forgets on reboot/update/force-stop/clock change, BACKGROUND for
     * other work that is safe on any thread. When unsure, MAIN.
     */
    static List<StartHook> appStartHooks(Context context) {
        List<StartHook> h = new ArrayList<>();
        h.add(new StartHook("greeting.daily", Kind.SCHEDULE, () -> com.example.voiceassistant.receivers.DailyGreetingReceiver.schedule(context))); // 7 AM / 6:30 PM / 11 PM greetings (repeating alarm; settings re-books it itself)
        h.add(new StartHook("guard.outbound", Kind.MAIN, () -> com.example.voiceassistant.utils.OutboundGuard.attach(context))); // batch 12: the "what left my phone" counter counts from app start
        h.add(new StartHook("guard.privateValues", Kind.MAIN, () -> com.example.voiceassistant.features.profile.OwnerProfile.registerPrivateAsync(context))); // batch 12: own number and email never leave the phone (vault numbers: VaultStore.load via vault.reminders below)
        h.add(new StartHook("lists.warmUp", Kind.BACKGROUND, () -> MemoryFeature.warmUp(context)));
        h.add(new StartHook("playlists.warm", Kind.MAIN, () -> com.example.voiceassistant.features.playlists.Playlists.warm(context))); // batch 18: group names in memory for matches()
        h.add(new StartHook("karaoke.resolver", Kind.MAIN, () -> com.example.voiceassistant.features.karaoke.KaraokeHooks.onAppStart())); // batch 18: installs the music SourceResolver (one static field, no IO)
        h.add(new StartHook("habits.init", Kind.MAIN, () -> com.example.voiceassistant.features.habits.HabitFeature.init(context)));
        h.add(new StartHook("routines.reschedule", Kind.SCHEDULE, () -> RoutineScheduler.rescheduleAll(context)));
        h.add(new StartHook("briefing.rainAlerts", Kind.SCHEDULE, () -> RainAlerts.rescheduleAll(context)));
        h.add(new StartHook("timetools.focus", Kind.SCHEDULE, () -> FocusScheduler.rescheduleAll(context)));
        h.add(new StartHook("comms.init", Kind.MAIN, () -> CommsModes.init(context)));
        h.add(new StartHook("autoreply.init", Kind.MAIN, () -> com.example.voiceassistant.features.autoreply.AutoReply.init(context)));
        h.add(new StartHook("digest.learning.meetingprep", Kind.MAIN, () -> com.example.voiceassistant.features.digest.DigestHooks.onAppStart(context)));
        h.add(new StartHook("health.reschedule", Kind.SCHEDULE, () -> HealthAlarms.rescheduleAll(context)));
        h.add(new StartHook("places.leaveAlerts", Kind.SCHEDULE, () -> com.example.voiceassistant.features.places.LeaveAlerts.schedule(context)));
        h.add(new StartHook("diary.eveningCheckIn", Kind.SCHEDULE, () -> com.example.voiceassistant.features.diary.EveningCheckIn.schedule(context)));
        h.add(new StartHook("geo.fences", Kind.SCHEDULE, () -> com.example.voiceassistant.features.geo.GeoFeature.onAppStart(context)));
        h.add(new StartHook("meds.reschedule", Kind.SCHEDULE, () -> com.example.voiceassistant.features.meds.MedsAlarms.rescheduleAll(context)));
        h.add(new StartHook("billdue.schedule", Kind.SCHEDULE, () -> com.example.voiceassistant.features.billdue.BillDue.schedule(context)));
        h.add(new StartHook("wordquiz.evening", Kind.SCHEDULE, () -> com.example.voiceassistant.features.wordquiz.WordQuiz.schedule(context)));
        h.add(new StartHook("widget.refresh", Kind.BACKGROUND, () -> com.example.voiceassistant.features.widget.WidgetUpdater.refresh(context)));
        h.add(new StartHook("friend.alarms", Kind.SCHEDULE, () -> com.example.voiceassistant.features.friend.FriendApi.schedule(context))); // 8:40 AM occasions, 7:10 PM follow-ups, 12:40 AM and stretch nudges (boot starts the app too)
        h.add(new StartHook("expenses.schedule", Kind.SCHEDULE, () -> com.example.voiceassistant.features.expenses.ExpenseAlerts.schedule(context))); // 9 AM card bills, 8:45 PM unusual spending (boot starts the app too)
        h.add(new StartHook("wishes.morning", Kind.SCHEDULE, () -> com.example.voiceassistant.features.wishes.WishAlerts.schedule(context))); // 9 AM birthday/anniversary check (boot starts the app too)
        h.add(new StartHook("callnotes.listen", Kind.MAIN, () -> com.example.voiceassistant.features.callnotes.CallNotes.init(context))); // "Anything to remember from that call?" via PhoneEvents.onCallEnded
        h.add(new StartHook("callfollow.init", Kind.MAIN, () -> com.example.voiceassistant.features.callfollow.CallFollow.init(context))); // batch 14b: unknown caller after a call -> save/block/skip (voice, or notification + pop-up)
        h.add(new StartHook("family.evening", Kind.SCHEDULE, () -> com.example.voiceassistant.features.family.FamilyCheck.schedule(context))); // 6 PM family check-in (boot starts the app too)
        h.add(new StartHook("followups.init", Kind.MAIN, () -> com.example.voiceassistant.features.followups.FollowUps.init(context))); // PhoneEvents message/call listeners + next deadline alarm (boot starts the app too)
        h.add(new StartHook("subscriptions.alerts", Kind.SCHEDULE, () -> com.example.voiceassistant.features.subscriptions.SubscriptionAlerts.schedule(context))); // 10:25 AM renewal heads-up, 2 days before (boot starts the app too)
        h.add(new StartHook("invest.dividends", Kind.SCHEDULE, () -> com.example.voiceassistant.features.invest.DividendAlerts.schedule(context))); // 8:40 AM dividend check for watchlist and holdings (boot starts the app too)
        h.add(new StartHook("easy.init", Kind.MAIN, () -> com.example.voiceassistant.features.easy.EasyStore.init(context))); // cached "speak simply" flag
        h.add(new StartHook("trader.clock", Kind.BACKGROUND, () -> com.example.voiceassistant.features.trader.TraderClock.schedule(context))); // next price-alert check / open-close note, trading days and market hours only (boot starts the app too)
        h.add(new StartHook("devkit.clock", Kind.SCHEDULE, () -> com.example.voiceassistant.features.devkit.DevClock.schedule(context))); // deploy/release heads-ups, break reminders, 9:15 task note, on-call start and handover (boot starts the app too)
        h.add(new StartHook("groupmsg.init", Kind.MAIN, () -> com.example.voiceassistant.features.groupmsg.GroupBook.init(context))); // remembers WhatsApp/Telegram group titles via PhoneEvents.onMessage
        h.add(new StartHook("callguard.init", Kind.MAIN, () -> com.example.voiceassistant.features.callguard.CallGuard.init(context))); // missed-unknown-call offer via PhoneEvents.onCallEnded + auto-decline end alarm (boot starts the app too)
        h.add(new StartHook("triggers.warmUp", Kind.BACKGROUND, () -> com.example.voiceassistant.features.triggers.TriggersFeature.onAppStart(context))); // Bluetooth-reminder and paired-device caches for matches()
        h.add(new StartHook("readaloud.init", Kind.MAIN, () -> com.example.voiceassistant.features.readaloud.ReadAloud.init(context))); // PhoneEvents message listener: last day's chat messages in memory for "read Ravi's last message"
        h.add(new StartHook("focusfilter.init", Kind.MAIN, () -> com.example.voiceassistant.features.focusfilter.FocusFilter.init(context))); // message/call log for "what did I miss", screen/DND timestamps, focus end alarm
        h.add(new StartHook("vault.reminders", Kind.BACKGROUND, () -> com.example.voiceassistant.features.vault.VaultReminders.schedule(context))); // next 30/7/1-day document expiry reminder (boot starts the app too)
        h.add(new StartHook("ledger.catchUp", Kind.BACKGROUND, () -> com.example.voiceassistant.features.ledger.LedgerSync.onAppStart(context))); // reads the SMS inbox into the money book off the main thread (first run: last 90 days; later: only what is new, at most every 20 minutes)
        h.add(new StartHook("sheets.refresh", Kind.SCHEDULE, () -> com.example.voiceassistant.features.sheets.SheetsRefresh.schedule(context))); // daily 2:40 AM refresh of the usage history (+ the two Excel files once saved once)
        h.add(new StartHook("shortcuts.init", Kind.MAIN, () -> com.example.voiceassistant.features.shortcuts.Shortcuts.init(context))); // caches saved shortcut phrases so matches()/Shortcuts.isTrigger work without a Context
        h.add(new StartHook("companion.init", Kind.MAIN, () -> com.example.voiceassistant.features.companion.Companion.init(context))); // saves every incoming message notification (encrypted), companion mode switch; registers NotificationReaderService.addListener
        h.add(new StartHook("world.schedule", Kind.SCHEDULE, () -> com.example.voiceassistant.features.world.WorldSchedule.start(context))); // 30-minute news refresh + 9 PM world brief
        h.add(new StartHook("world.markets", Kind.MAIN, () -> com.example.voiceassistant.features.world.MarketsBinding.register()));
        h.add(new StartHook("markets.clock", Kind.SCHEDULE, () -> com.example.voiceassistant.features.markets.MarketsClock.schedule(context))); // rates every 30 min weekdays, breakout scans around sessions
        h.add(new StartHook("delivery.schedule", Kind.SCHEDULE, () -> com.example.voiceassistant.features.delivery.DeliverySchedule.schedule(context)));
        h.add(new StartHook("datareview.warm", Kind.BACKGROUND, () -> com.example.voiceassistant.features.datareview.DataReview.warm(context))); // batch 12 (decision 17): the "what do you know about Ravi" word index
        return h;
    }

    /**
     * Application.onCreate. MAIN hooks run here every time; SCHEDULE hooks (alarm re-booking) only when the
     * schedule epoch says the alarms may be gone (boot, update, force-stop, clock or zone change, or 6 hours
     * since the last full run); BACKGROUND hooks on one background thread. Each hook in its own try/catch.
     */
    public static void onAppStart(Context context) {
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        List<StartHook> hooks = appStartHooks(app);
        String reason = scheduleReason(app);
        int ran = 0;
        int skipped = 0;
        boolean allScheduled = true;
        List<StartHook> background = new ArrayList<>();
        for (StartHook hook : hooks) {
            if (hook.kind == Kind.BACKGROUND) {
                background.add(hook);
            } else if (hook.kind == Kind.SCHEDULE && reason == null) {
                skipped++;
            } else {
                ran++;
                boolean ok = safely(hook.name, hook.body);
                if (hook.kind == Kind.SCHEDULE && !ok) allScheduled = false;
            }
        }
        // A failed SCHEDULE hook leaves the epoch unsaved, so the next start tries them all again.
        if (reason != null && allScheduled) saveEpoch(app);
        ran += background.size();
        synchronized (TIMING) {
            timingHooks = ran;
            timingSkipped = skipped;
            timingReason = reason;
        }
        if (background.isEmpty()) {
            backgroundDone(0);
            return;
        }
        try {
            startExecutor().execute(() -> {
                long t0 = SystemClock.uptimeMillis();
                for (StartHook hook : background) safely(hook.name, hook.body);
                backgroundDone(SystemClock.uptimeMillis() - t0);
            });
        } catch (RuntimeException e) {
            Log.e(TAG, "background start hooks failed to start", e);
        }
    }

    /** ApplicationClass.onCreate's own length, for the one "startup ms" debug line. */
    public static void onAppStartMainDone(long mainMs) {
        report(mainMs, -1);
    }

    // ------------------------------------------------------------------ startup timing

    private static final Object TIMING = new Object();
    private static long timingMain = -1;
    private static long timingBg = -1;
    private static int timingHooks;
    private static int timingSkipped;
    private static String timingReason;
    private static ExecutorService startExecutor;

    private static synchronized ExecutorService startExecutor() {
        if (startExecutor == null) {
            startExecutor = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(() -> {
                    try {
                        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                    } catch (RuntimeException ignored) {
                        // keep the default priority
                    }
                    r.run();
                }, "jarvis-start");
                t.setDaemon(true);
                return t;
            });
        }
        return startExecutor;
    }

    private static void backgroundDone(long bgMs) {
        report(-1, bgMs);
    }

    private static void report(long mainMs, long bgMs) {
        String line = null;
        synchronized (TIMING) {
            if (mainMs >= 0) timingMain = mainMs;
            if (bgMs >= 0) timingBg = bgMs;
            if (timingMain >= 0 && timingBg >= 0) {
                line = StartupPlan.timingLine(timingMain, timingBg, timingHooks, timingSkipped, timingReason);
            }
        }
        if (line == null) return;
        try {
            Log.d(TAG, line);
        } catch (RuntimeException ignored) {
            // no Android log (JVM test)
        }
    }

    // ------------------------------------------------------------------ schedule epoch

    private static final String EPOCH_PREFS = "startup_plan";
    private static final String KEY_EPOCH = "key";
    private static final String KEY_BOOT_WALL = "boot_wall";
    private static final String KEY_AT = "at";
    private static final String ACTION_SENTINEL = "com.example.voiceassistant.action.SCHEDULE_SENTINEL";
    private static final int SENTINEL_REQUEST = 0x5EED15;
    private static final long SENTINEL_AHEAD_MS = 365L * 24 * 60 * 60 * 1000;

    /** Null when the alarm re-booking hooks can be skipped this start; any doubt or error means run them. */
    static String scheduleReason(Context app) {
        try {
            StartupPlan.Epoch now = currentEpoch(app);
            SharedPreferences p = app.getSharedPreferences(EPOCH_PREFS, Context.MODE_PRIVATE);
            StartupPlan.Epoch stored = p.contains(KEY_EPOCH)
                    ? new StartupPlan.Epoch(p.getString(KEY_EPOCH, ""), p.getLong(KEY_BOOT_WALL, 0), p.getLong(KEY_AT, 0))
                    : null;
            String reason = StartupPlan.needReason(stored, now, sentinelAlive(app), false);
            if (reason != null || stored == null) return reason;
            // Only asked when everything else says "skip": a force-stop since the last run cleared the alarms.
            return StartupPlan.needReason(stored, now, true, stoppedSince(app, stored.atMs));
        } catch (RuntimeException | LinkageError e) {
            Log.w(TAG, "schedule epoch unreadable, booking every alarm", e);
            return "error";
        }
    }

    private static StartupPlan.Epoch currentEpoch(Context app) {
        long versionCode = 0;
        long lastUpdate = 0;
        try {
            PackageInfo info = app.getPackageManager().getPackageInfo(app.getPackageName(), 0);
            versionCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
            lastUpdate = info.lastUpdateTime;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            Log.w(TAG, "no package info for the schedule epoch", e);
        }
        int bootCount = -1;
        try {
            bootCount = Settings.Global.getInt(app.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (RuntimeException e) {
            // the boot wall-clock time below still tells a reboot apart
        }
        long wall = System.currentTimeMillis();
        TimeZone tz = TimeZone.getDefault();
        String key = StartupPlan.key(versionCode, lastUpdate, bootCount, tz.getID(), tz.getOffset(wall));
        return new StartupPlan.Epoch(key, wall - SystemClock.elapsedRealtime(), wall);
    }

    private static void saveEpoch(Context app) {
        try {
            StartupPlan.Epoch now = currentEpoch(app);
            app.getSharedPreferences(EPOCH_PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_EPOCH, now.key)
                    .putLong(KEY_BOOT_WALL, now.bootWallMs)
                    .putLong(KEY_AT, now.atMs)
                    .apply();
            AlarmManager am = app.getSystemService(AlarmManager.class);
            if (am != null) am.set(AlarmManager.RTC, now.atMs + SENTINEL_AHEAD_MS, sentinel(app, PendingIntent.FLAG_UPDATE_CURRENT));
        } catch (RuntimeException e) {
            Log.w(TAG, "could not save the schedule epoch", e);
        }
    }

    /**
     * A non-waking alarm a year ahead, booked after each full run. Reboot and force-stop remove it with every other
     * alarm. It targets BootReceiver, which ignores its action, so it does nothing should it ever fire.
     */
    private static PendingIntent sentinel(Context app, int flag) {
        Intent i = new Intent(app, com.example.voiceassistant.receivers.BootReceiver.class).setAction(ACTION_SENTINEL);
        return PendingIntent.getBroadcast(app, SENTINEL_REQUEST, i, flag | PendingIntent.FLAG_IMMUTABLE);
    }

    private static boolean sentinelAlive(Context app) {
        try {
            return sentinel(app, PendingIntent.FLAG_NO_CREATE) != null;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Whether Android recorded a force-stop, user stop or package change of the main process after {@code sinceMs}. */
    private static boolean stoppedSince(Context app, long sinceMs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false;
        try {
            ActivityManager am = app.getSystemService(ActivityManager.class);
            if (am == null) return false;
            for (ApplicationExitInfo i : am.getHistoricalProcessExitReasons(app.getPackageName(), 0, 5)) {
                if (i.getTimestamp() > sinceMs && StartupPlan.exitClearsAlarms(i.getReason())) return true;
            }
            return false;
        } catch (RuntimeException e) {
            return true; // unknown: book the alarms again
        }
    }

    /** VoiceAssistantService.onCreate, once the service runs in the foreground. */
    public static void onServiceStart(Context service) {
        safely("lists.warmUp", () -> MemoryFeature.warmUp(service));
        safely("device.batteryAlerts", () -> BatteryAlerts.registerBatteryAlerts(service));
        safely("comms.init", () -> CommsModes.init(service));
        safely("health.serviceStart", () -> HealthAlarms.onServiceStart(service));
        safely("vocabulary.refresh", () -> com.example.voiceassistant.features.vocabulary.Vocabulary.refreshAsync(service));
        safely("safety.locationKeeper", () -> com.example.voiceassistant.features.safety.LocationKeeper.start(service));
    }

    /** VoiceAssistantService.onDestroy: stop audio the features started and release receivers. */
    public static void onServiceStop(Context service) {
        safely("device.batteryAlerts", () -> BatteryAlerts.unregisterBatteryAlerts(service));
        safely("media.radio", () -> RadioPlayer.get().stop());
        safely("recorder.stop", () -> VoiceRecorder.stop(service, SilenceDetector.Verdict.CONTINUE));
        safely("recorder.player", VoiceNotePlayer::stop);
        safely("safety.locationKeeper", () -> com.example.voiceassistant.features.safety.LocationKeeper.stop(service));
    }
}
