package com.example.voiceassistant.features.health;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads today's (or yesterday's) foreground time per app from UsageStatsManager. */
final class ScreenTime {
    private ScreenTime() {}

    static final class Result {
        final Map<String, Long> usage;
        final Map<String, String> labels = new HashMap<>();

        Result(Map<String, Long> usage) {
            this.usage = usage;
        }
    }

    static boolean hasAccess(Context ctx) {
        AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
        if (ops == null) return false;
        // unsafeCheckOpNoThrow is API 29+; minSdk is 26.
        int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName())
                : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
        if (mode == AppOpsManager.MODE_DEFAULT) {
            return ctx.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS)
                    == PackageManager.PERMISSION_GRANTED;
        }
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    static Intent settingsIntent(Context ctx) {
        return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** Blocking (can take a moment on a busy day): call off the main thread. */
    static Result load(Context ctx, boolean yesterday) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate day = LocalDate.now().minusDays(yesterday ? 1 : 0);
        long start = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = yesterday ? day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() : System.currentTimeMillis();
        return load(ctx, start, end, !yesterday);
    }

    /** The last seven days, today included (blocking). */
    static Result loadWeek(Context ctx) {
        long start = LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return load(ctx, start, System.currentTimeMillis(), true);
    }

    /** Raw usage events between two moments (blocking). */
    static List<ScreenTimeMath.Event> events(Context ctx, long start, long end) {
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        List<ScreenTimeMath.Event> events = new ArrayList<>();
        if (usm != null) {
            UsageEvents ue = usm.queryEvents(start, end);
            UsageEvents.Event e = new UsageEvents.Event();
            while (ue != null && ue.hasNextEvent()) {
                ue.getNextEvent(e);
                events.add(new ScreenTimeMath.Event(e.getPackageName(), e.getClassName(), e.getEventType(), e.getTimeStamp()));
            }
        }
        return events;
    }

    private static Result load(Context ctx, long start, long end, boolean openAtEnd) {
        List<ScreenTimeMath.Event> events = events(ctx, start, end);
        Map<String, Long> usage = ScreenTimeMath.foreground(events, start, end, openAtEnd);
        // Home screen, system UI and Jarvis itself are not "apps you used".
        for (String pkg : ignored(ctx)) usage.remove(pkg);
        Result r = new Result(usage);
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : usage.keySet()) r.labels.put(pkg, label(pm, pkg));
        return r;
    }

    static Set<String> ignored(Context ctx) {
        Set<String> out = new HashSet<>();
        out.add(ctx.getPackageName());
        out.add("com.android.systemui");
        out.add("android");
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : ctx.getPackageManager().queryIntentActivities(home, 0)) {
            if (ri.activityInfo != null) out.add(ri.activityInfo.packageName);
        }
        return out;
    }

    /** Launchable apps {package -> label}, for names not used today. */
    static Map<String, String> launchableApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Map<String, String> out = new HashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
            if (ri.activityInfo == null) continue;
            out.put(ri.activityInfo.packageName, String.valueOf(ri.loadLabel(pm)));
        }
        return out;
    }

    static String label(PackageManager pm, String pkg) {
        try {
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return String.valueOf(pm.getApplicationLabel(ai));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}
