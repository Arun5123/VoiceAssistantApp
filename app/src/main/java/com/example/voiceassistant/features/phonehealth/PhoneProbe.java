package com.example.voiceassistant.features.phonehealth;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.os.storage.StorageManager;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the phone for the health check: storage, battery, every launchable app's cache/size and
 * usage (needs Usage access), Jarvis's own cache, and the files in Downloads and WhatsApp media
 * (MediaStore; photos with the photo permission, videos/audio when those are granted too).
 * Blocking: background thread only. Never changes anything.
 */
final class PhoneProbe {
    private static final String TAG = "PhoneProbe";
    private static final int MAX_FILES = 20000;
    private static final int MAX_FINGERPRINTS = 400;

    private PhoneProbe() {}

    /** What to read: apps (usage + caches) and/or files. Storage, battery and own cache are always read. */
    static Snapshot read(Context ctx, boolean apps, boolean files) {
        Snapshot s = new Snapshot();
        s.now = System.currentTimeMillis();
        s.ownPackage = ctx.getPackageName();
        s.ignore.add(ctx.getPackageName());
        s.ignore.add("com.android.systemui");
        s.ignore.add("android");
        safely("storage", () -> storage(ctx, s));
        safely("battery", () -> battery(ctx, s));
        safely("ownCache", () -> s.ownCacheBytes = OwnCache.size(ctx.getCacheDir()) + OwnCache.size(ctx.getExternalCacheDir()));
        s.usageAccess = hasUsageAccess(ctx);
        if (apps) safely("apps", () -> apps(ctx, s));
        if (files) safely("files", () -> files(ctx, s));
        return s;
    }

    private interface Step {
        void run() throws Exception;
    }

    private static void safely(String what, Step step) {
        try {
            step.run();
        } catch (Exception | LinkageError e) {
            Log.w(TAG, what + " failed", e);
        }
    }

    // ------------------------------------------------------------------ storage & battery

    private static void storage(Context ctx, Snapshot s) throws Exception {
        StorageStatsManager ssm = ctx.getSystemService(StorageStatsManager.class);
        if (ssm != null) {
            s.totalBytes = ssm.getTotalBytes(StorageManager.UUID_DEFAULT);
            s.freeBytes = ssm.getFreeBytes(StorageManager.UUID_DEFAULT);
            return;
        }
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        s.totalBytes = fs.getTotalBytes();
        s.freeBytes = fs.getAvailableBytes();
    }

    private static void battery(Context ctx, Snapshot s) {
        Intent b = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return;
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level >= 0 && scale > 0) s.batteryPct = Math.round(level * 100f / scale);
        s.batteryHealth = b.getIntExtra(BatteryManager.EXTRA_HEALTH, 1);
        int temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Integer.MIN_VALUE);
        if (temp != Integer.MIN_VALUE && temp > -400) s.batteryTempC = temp / 10.0;
        s.charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (Build.VERSION.SDK_INT >= 34) s.cycles = b.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1);
    }

    // ------------------------------------------------------------------ apps

    static boolean hasUsageAccess(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) return false;
            int mode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            if (mode == AppOpsManager.MODE_DEFAULT) {
                return ctx.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED;
            }
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void apps(Context ctx, Snapshot s) {
        PackageManager pm = ctx.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : pm.queryIntentActivities(home, 0)) {
            if (ri.activityInfo != null) s.ignore.add(ri.activityInfo.packageName);
        }
        Map<String, String> labels = new HashMap<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(launcher, 0)) {
            if (ri.activityInfo == null) continue;
            labels.put(ri.activityInfo.packageName, String.valueOf(ri.loadLabel(pm)));
        }
        Map<String, UsageStats> history = new HashMap<>(), today = new HashMap<>();
        StorageStatsManager ssm = ctx.getSystemService(StorageStatsManager.class);
        if (s.usageAccess) {
            UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm != null) {
                Map<String, UsageStats> h = usm.queryAndAggregateUsageStats(s.now - 180L * AppPicks.DAY, s.now);
                if (h != null) history.putAll(h);
                long start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
                Map<String, UsageStats> t = usm.queryAndAggregateUsageStats(start, s.now);
                if (t != null) today.putAll(t);
            }
        }
        for (Map.Entry<String, String> e : labels.entrySet()) {
            String pkg = e.getKey();
            boolean system = false;
            long installed = 0;
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                installed = pi.firstInstallTime;
                ApplicationInfo ai = pi.applicationInfo;
                system = ai != null && (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            } catch (PackageManager.NameNotFoundException ex) {
                continue;
            }
            long last = 0, fg = 0, svc = 0, cache = -1, total = -1;
            UsageStats h = history.get(pkg);
            if (h != null) {
                last = h.getLastTimeUsed();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) last = Math.max(last, h.getLastTimeVisible());
            }
            UsageStats t = today.get(pkg);
            if (t != null) {
                fg = t.getTotalTimeInForeground();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) svc = t.getTotalTimeForegroundServiceUsed();
            }
            if (s.usageAccess && ssm != null) {
                try {
                    StorageStats st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle());
                    cache = st.getCacheBytes();
                    total = st.getAppBytes() + st.getDataBytes();
                } catch (Exception ex) {
                    // no access for this one
                }
            }
            // A last-used date older than the history window, from a long-ago bucket, is not trusted as "recent".
            if (last > s.now) last = 0;
            s.apps.add(new AppStat(pkg, e.getValue(), system, installed, last, fg, svc, cache, total));
        }
    }

    // ------------------------------------------------------------------ files

    private static boolean granted(Context ctx, String perm) {
        return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private static void files(Context ctx, Snapshot s) {
        if (Build.VERSION.SDK_INT >= 33) {
            s.filesVisible = granted(ctx, Manifest.permission.READ_MEDIA_IMAGES)
                    || (Build.VERSION.SDK_INT >= 34 && granted(ctx, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED));
            s.allMediaVisible = granted(ctx, Manifest.permission.READ_MEDIA_VIDEO) && granted(ctx, Manifest.permission.READ_MEDIA_AUDIO);
        } else {
            s.filesVisible = granted(ctx, Manifest.permission.READ_EXTERNAL_STORAGE);
            s.allMediaVisible = s.filesVisible;
        }
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
            s.filesVisible = true;
            s.allMediaVisible = true;
        }
        if (!s.filesVisible) return;
        ContentResolver cr = ctx.getContentResolver();
        Uri files = MediaStore.Files.getContentUri("external");
        boolean q = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
        String folderCol = q ? MediaStore.MediaColumns.RELATIVE_PATH : MediaStore.MediaColumns.DATA;
        String[] cols = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, folderCol,
                MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.Files.FileColumns.MEDIA_TYPE};
        String sel = "(" + folderCol + " LIKE ? OR " + folderCol + " LIKE ?) AND " + MediaStore.MediaColumns.SIZE + " > 0";
        String[] args = q ? new String[]{"Download/%", "%WhatsApp%/Media/%"} : new String[]{"%/Download/%", "%/WhatsApp%/Media/%"};
        String root = Environment.getExternalStorageDirectory().getAbsolutePath() + "/";
        try (Cursor cur = cr.query(files, cols, sel, args, MediaStore.MediaColumns.SIZE + " DESC")) {
            if (cur == null) return;
            while (cur.moveToNext() && s.files.size() < MAX_FILES) {
                long id = cur.getLong(0);
                String name = cur.getString(1);
                String folder = cur.getString(2);
                if (!q && folder != null) {
                    String rel = folder.startsWith(root) ? folder.substring(root.length()) : folder;
                    int slash = rel.lastIndexOf('/');
                    folder = slash >= 0 ? rel.substring(0, slash + 1) : "";
                }
                long size = cur.getLong(3);
                long modified = cur.getLong(4) * 1000L;
                Uri uri = ContentUris.withAppendedId(collection(cur.getInt(5), folder), id);
                s.files.add(new MediaFile(uri.toString(), name, folder, size, modified));
            }
        }
        List<MediaFile> candidates = FileFinder.duplicateCandidates(s.files);
        int done = 0;
        Set<String> seen = new HashSet<>();
        for (MediaFile f : candidates) {
            if (done++ >= MAX_FINGERPRINTS || !seen.add(f.uri)) continue;
            try (InputStream in = cr.openInputStream(Uri.parse(f.uri))) {
                if (in != null) f.fingerprint = Fingerprint.of(in, f.size);
            } catch (Exception e) {
                // unreadable: never called a duplicate
            }
        }
        s.duplicates.addAll(FileFinder.duplicates(s.files));
    }

    /** The MediaStore collection a delete/trash request accepts for this kind of file. */
    private static Uri collection(int mediaType, String folder) {
        switch (mediaType) {
            case MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE: return MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            case MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO: return MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            case MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO: return MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
            default:
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && folder != null && folder.startsWith("Download/")) {
                    return MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                }
                return MediaStore.Files.getContentUri("external");
        }
    }

    /** Jarvis's cache folders, for "clear your own cache". */
    static File[] ownCacheDirs(Context ctx) {
        return new File[]{ctx.getCacheDir(), ctx.getExternalCacheDir()};
    }
}
