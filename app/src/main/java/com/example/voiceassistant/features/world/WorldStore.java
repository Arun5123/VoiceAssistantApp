package com.example.voiceassistant.features.world;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Where the world record lives: the 30-day headline log and the last markets look in files the phone does not back up
 * (it is public news, not worth a backup), and the few settings in the feature's own store.
 */
public final class WorldStore {
    private WorldStore() {}

    static final String STORE = "world";
    private static final String KEY_BREAKING = "breaking_on";
    private static final String KEY_BRIEF = "brief_on";
    private static final String KEY_HOUR = "brief_hour";
    private static final String KEY_NOTIFIED = "notified";
    private static final String KEY_LAST_BRIEF = "last_brief_day";
    private static final String KEY_LAST_REFRESH = "last_refresh";
    private static final Object LOCK = new Object();

    // ------------------------------------------------------------------ files

    private static File dir(Context ctx) {
        File d = ctx.getApplicationContext().getNoBackupFilesDir();
        return d != null ? d : ctx.getApplicationContext().getFilesDir();
    }

    public static List<WorldItem> load(Context ctx) {
        synchronized (LOCK) {
            return WorldLog.decode(read(new File(dir(ctx), "world_log.json")));
        }
    }

    public static void save(Context ctx, List<WorldItem> items) {
        synchronized (LOCK) {
            write(new File(dir(ctx), "world_log.json"), WorldLog.encode(items));
        }
    }

    public static WorldMarkets.Data loadMarkets(Context ctx) {
        synchronized (LOCK) {
            return WorldMarkets.decode(read(new File(dir(ctx), "world_markets.json")));
        }
    }

    public static void saveMarkets(Context ctx, WorldMarkets.Data d) {
        synchronized (LOCK) {
            write(new File(dir(ctx), "world_markets.json"), WorldMarkets.encode(d));
        }
    }

    static String read(File f) {
        try {
            if (!f.exists()) return "";
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            return new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** Writes to a temp file and renames, so a stop in the middle never leaves half a record. */
    static void write(File f, String text) {
        try {
            File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(f)) {
                f.delete();
                tmp.renameTo(f);
            }
        } catch (Exception ignored) {
            // the next refresh writes it again
        }
    }

    // ------------------------------------------------------------------ settings

    public static boolean breakingOn(Context ctx) {
        return JsonStore.of(ctx, STORE).flag(KEY_BREAKING, true);
    }

    public static void setBreaking(Context ctx, boolean on) {
        JsonStore.of(ctx, STORE).put(KEY_BREAKING, on);
    }

    public static boolean briefOn(Context ctx) {
        return JsonStore.of(ctx, STORE).flag(KEY_BRIEF, true);
    }

    public static void setBrief(Context ctx, boolean on) {
        JsonStore.of(ctx, STORE).put(KEY_BRIEF, on);
    }

    public static int briefHour(Context ctx) {
        return (int) JsonStore.of(ctx, STORE).number(KEY_HOUR, 21);
    }

    public static long lastRefresh(Context ctx) {
        return JsonStore.of(ctx, STORE).number(KEY_LAST_REFRESH, 0);
    }

    public static void markRefreshed(Context ctx, long now) {
        JsonStore.of(ctx, STORE).put(KEY_LAST_REFRESH, now);
    }

    /** Day number (epoch day, local) of the last brief that went out, so one day gets one brief. */
    public static long lastBriefDay(Context ctx) {
        return JsonStore.of(ctx, STORE).number(KEY_LAST_BRIEF, -1);
    }

    public static void markBrief(Context ctx, long day) {
        JsonStore.of(ctx, STORE).put(KEY_LAST_BRIEF, day);
    }

    /** Story groups already notified (newest last, at most 200). */
    public static List<String> notified(Context ctx) {
        List<String> out = new ArrayList<>();
        JSONArray a = JsonStore.of(ctx, STORE).array(KEY_NOTIFIED);
        for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    public static void addNotified(Context ctx, List<String> ids) {
        List<String> all = notified(ctx);
        for (String id : ids) if (!all.contains(id)) all.add(id);
        while (all.size() > 200) all.remove(0);
        JsonStore.of(ctx, STORE).put(KEY_NOTIFIED, new JSONArray(all));
    }
}
