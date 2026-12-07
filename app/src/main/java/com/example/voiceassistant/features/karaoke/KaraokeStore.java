package com.example.voiceassistant.features.karaoke;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Where karaoke files live: app files (not cache), folder "karaoke" (excluded from backup, see NEEDS). */
public final class KaraokeStore {
    private KaraokeStore() {
    }

    public static File root(Context ctx) {
        File d = new File(ctx.getApplicationContext().getFilesDir(), "karaoke");
        d.mkdirs();
        return d;
    }

    public static File copies(Context ctx) {
        File d = new File(root(ctx), "copies");
        d.mkdirs();
        return d;
    }

    public static File modelDir(Context ctx) {
        File d = new File(root(ctx), "model");
        d.mkdirs();
        return d;
    }

    public static File modelFile(Context ctx) {
        return new File(modelDir(ctx), ModelManifest.current().fileName);
    }

    public static boolean modelReady(Context ctx) {
        return ModelManifest.current().matches(modelFile(ctx));
    }

    public static long copiesBytes(Context ctx) {
        long t = 0;
        File[] fs = copies(ctx).listFiles();
        if (fs != null) for (File f : fs) t += f.length();
        return t;
    }

    public static int copiesCount(Context ctx) {
        String[] n = copies(ctx).list((d, name) -> name.endsWith(".wav"));
        return n == null ? 0 : n.length;
    }

    /** Deletes every finished copy and half-made file; returns the bytes freed. */
    public static long clear(Context ctx) {
        long freed = 0;
        File[] fs = copies(ctx).listFiles();
        if (fs != null) {
            for (File f : fs) {
                long s = f.length();
                if (f.delete()) freed += s;
            }
        }
        return freed;
    }

    /** Trims the oldest copies so the folder fits the cap, never touching {@code keep}. */
    public static void trim(Context ctx, String keep) {
        File[] fs = copies(ctx).listFiles((d, name) -> name.endsWith(".wav"));
        if (fs == null) return;
        List<KaraokeCache.Entry> es = new ArrayList<>();
        for (File f : fs) es.add(new KaraokeCache.Entry(f.getName(), f.length(), f.lastModified()));
        for (String n : KaraokeCache.evict(es, KaraokeCache.CAP_BYTES, keep)) new File(copies(ctx), n).delete();
    }
}
