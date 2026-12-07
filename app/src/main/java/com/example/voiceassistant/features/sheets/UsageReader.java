package com.example.voiceassistant.features.sheets;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * App usage from UsageStatsManager events (the same source as the health feature's screen time, whose helpers are package-private
 * there), kept day by day in a private file so the sheet can reach back further than Android keeps events. Blocking: call off the
 * main thread. Never throws.
 */
public final class UsageReader {
    private UsageReader() {}

    private static final String TAG = "UsageReader";
    static final int RECOMPUTE_DAYS = 7, KEEP_DAYS = 400;

    public static boolean hasAccess(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return ctx.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static Intent settingsIntent() {
        return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    private static File file(Context ctx) {
        return new File(new File(ctx.getApplicationContext().getFilesDir(), "sheets"), "usage.tsv");
    }

    /** What is stored (no refresh). */
    public static synchronized UsageData stored(Context ctx) {
        UsageData d = new UsageData();
        try {
            File f = file(ctx);
            if (f.exists()) UsageMath.decode(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), d.days, d.labels);
        } catch (java.io.IOException | RuntimeException e) {
            Log.w(TAG, "Couldn't read the usage history: " + e.getMessage());
        }
        return d;
    }

    /** Re-reads the last week from Android, merges it into the stored history, saves and returns everything. Empty without access. */
    public static synchronized UsageData refresh(Context ctx) {
        UsageData data = stored(ctx);
        if (!hasAccess(ctx)) return data;
        try {
            ZoneId zone = ZoneId.systemDefault();
            LocalDate today = LocalDate.now(zone);
            LocalDate from = today.minusDays(RECOMPUTE_DAYS - 1);
            long start = from.atStartOfDay(zone).toInstant().toEpochMilli();
            long end = System.currentTimeMillis();
            Map<LocalDate, Map<String, Long>> fresh = UsageMath.perDay(events(ctx, start, end), start, end, zone, ignored(ctx));
            // a day the phone recorded nothing for must not keep an older partial figure
            for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) data.days.remove(d);
            UsageMath.merge(data.days, fresh, today.minusDays(KEEP_DAYS));
            PackageManager pm = ctx.getPackageManager();
            for (Map<String, Long> day : fresh.values()) {
                for (String pkg : day.keySet()) if (!data.labels.containsKey(pkg)) data.labels.put(pkg, label(pm, pkg));
            }
            save(ctx, data);
        } catch (RuntimeException e) {
            Log.w(TAG, "Usage refresh failed: " + e.getMessage());
        }
        return data;
    }

    private static void save(Context ctx, UsageData data) {
        try {
            File f = file(ctx);
            File dir = f.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return;
            File tmp = new File(dir, "usage.tmp");
            Files.write(tmp.toPath(), UsageMath.encode(data.days, data.labels).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException | RuntimeException e) {
            Log.w(TAG, "Couldn't save the usage history: " + e.getMessage());
        }
    }

    private static List<UsageMath.Ev> events(Context ctx, long start, long end) {
        List<UsageMath.Ev> out = new ArrayList<>();
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return out;
        UsageEvents ue = usm.queryEvents(start, end);
        UsageEvents.Event e = new UsageEvents.Event();
        while (ue != null && ue.hasNextEvent()) {
            ue.getNextEvent(e);
            out.add(new UsageMath.Ev(e.getPackageName(), e.getEventType(), e.getTimeStamp()));
        }
        return out;
    }

    /** Home screen, system UI and Jarvis are not "apps you used" (as in the health feature). */
    private static Set<String> ignored(Context ctx) {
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

    private static String label(PackageManager pm, String pkg) {
        try {
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return pkg;
        }
    }
}
