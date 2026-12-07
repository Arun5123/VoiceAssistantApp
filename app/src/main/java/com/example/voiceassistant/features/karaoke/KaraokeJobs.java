package com.example.voiceassistant.features.karaoke;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.music.FxState;
import com.example.voiceassistant.features.music.MusicApi;
import com.example.voiceassistant.features.music.MusicTrack;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Makes karaoke copies one at a time on the package's single worker thread (not a raw Thread). */
public final class KaraokeJobs {
    private static final String TAG = "KaraokeJobs";
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        java.util.concurrent.ThreadFactory f = Executors.defaultThreadFactory();
        java.lang.Thread t = f.newThread(r);
        t.setName("karaoke-worker");
        t.setDaemon(true);
        return t;
    });
    private static final Set<String> RUNNING = new HashSet<>();
    private static volatile String status = "idle";
    private static volatile String lastFailure = "";
    private static final AtomicBoolean cancel = new AtomicBoolean();

    private KaraokeJobs() {
    }

    /** Runs a task on the package's one worker thread. */
    static void submit(Runnable r) {
        WORKER.execute(r);
    }

    public static String status() {
        return status;
    }

    public static String lastFailure() {
        return lastFailure;
    }

    public static boolean busy() {
        synchronized (RUNNING) {
            return !RUNNING.isEmpty();
        }
    }

    /** Starts the copy unless the same one is already being made. */
    public static void request(Context ctx, MusicTrack track, int mode) {
        Context app = ctx.getApplicationContext();
        String name = KaraokeCache.fileName(track.key(), track.durationMs, mode);
        synchronized (RUNNING) {
            if (!RUNNING.add(name)) return;
        }
        WORKER.execute(() -> {
            boolean ok = false;
            try {
                ok = run(app, track, mode, name);
            } catch (RuntimeException | OutOfMemoryError e) {
                Log.w(TAG, "job failed: " + e);
                fail("something went wrong making it");
            } finally {
                synchronized (RUNNING) {
                    RUNNING.remove(name);
                }
                if (!busy()) status = "idle";
            }
            if (ok) {
                KaraokeStore.trim(app, name);
                Jarvis.announce("The karaoke version of " + track.title + " is ready.");
                MainThread.get().post(() -> MusicApi.setFx(app, MusicApi.fx(app)));
            } else {
                Jarvis.announce("I couldn't make the karaoke version of " + track.title + ": " + lastFailure + ".");
            }
        });
    }

    private static void fail(String why) {
        lastFailure = why;
    }

    private static boolean batteryLow(Context ctx) {
        Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return false;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        int pct = level < 0 || scale <= 0 ? -1 : level * 100 / scale;
        return BatteryGate.shouldPause(pct, plugged != 0);
    }

    private static boolean run(Context ctx, MusicTrack track, int mode, String name) {
        lastFailure = "";
        if (batteryLow(ctx)) {
            fail("the battery is under 20 percent, so I will wait until it charges");
            return false;
        }
        File out = new File(KaraokeStore.copies(ctx), name);
        File part = new File(KaraokeStore.copies(ctx), name + ".part");
        part.delete();
        boolean ok = mode == FxState.VOCAL_AI_KARAOKE ? runAi(ctx, track, part) : runQuick(ctx, track, part);
        if (!ok) {
            part.delete();
            return false;
        }
        out.delete();
        if (!part.renameTo(out)) {
            fail("I could not save the file");
            part.delete();
            return false;
        }
        return true;
    }

    private static boolean runQuick(Context ctx, MusicTrack track, File part) {
        status = "making quick karaoke";
        int[] fmt = KaraokeDecoder.probe(ctx, track.uri);
        if (fmt == null) {
            fail("I cannot read that song");
            return false;
        }
        if (fmt[1] < 2) {
            fail("quick karaoke cannot work on a mono song");
            return false;
        }
        final WavWriter[] w = new WavWriter[1];
        final CentreCancel cc = new CentreCancel(fmt[0]);
        final int[] ch = {fmt[1]};
        boolean ok = KaraokeDecoder.decode(ctx, track.uri, new KaraokeDecoder.Sink() {
            @Override
            public void onFormat(int rate, int channels) {
                ch[0] = channels;
                if (w[0] == null && channels >= 2) w[0] = new WavWriter(part, rate, 2);
            }

            @Override
            public void onPcm(short[] s, int n) {
                if (w[0] == null) return;
                short[] st = KaraokeMix.firstTwo(s, n, ch[0]);
                int cnt = ch[0] == 2 ? n : (n / ch[0]) * 2;
                cc.process(st, cnt);
                w[0].write(st, cnt);
            }
        }, cancel::get);
        if (w[0] == null) {
            fail("quick karaoke cannot work on a mono song");
            return false;
        }
        boolean wrote = w[0].finish();
        if (!ok || !wrote) {
            fail("decoding failed");
            return false;
        }
        if (cc.looksMono()) {
            fail("this song is mono, so quick karaoke has nothing to remove");
            return false;
        }
        return true;
    }

    private static boolean runAi(Context ctx, MusicTrack track, File part) {
        StemEngine engine = KaraokeEngines.get();
        if (engine == null) {
            fail("the AI engine is not installed in this version");
            return false;
        }
        if (!KaraokeStore.modelReady(ctx)) {
            fail("the AI model is not downloaded yet; say download the karaoke model");
            return false;
        }
        if (!engine.load(KaraokeStore.modelFile(ctx))) {
            fail("the AI model cannot run on this phone");
            return false;
        }
        try {
            status = "making AI karaoke 0%";
            int[] fmt = KaraokeDecoder.probe(ctx, track.uri);
            if (fmt == null) {
                fail("I cannot read that song");
                return false;
            }
            Jarvis.announce("Making the AI karaoke version. This takes a few minutes; I'll tell you when it is ready.");
            long guess = Math.max(60_000L, track.durationMs) * fmt[0] / 1000L * 2 + 1_000_000L;
            final KaraokeMix.Buf buf = new KaraokeMix.Buf((int) Math.min(guess, Integer.MAX_VALUE - 8));
            final int[] rate = {fmt[0]};
            final int[] ch = {fmt[1]};
            boolean ok = KaraokeDecoder.decode(ctx, track.uri, new KaraokeDecoder.Sink() {
                @Override
                public void onFormat(int r, int c) {
                    rate[0] = r;
                    ch[0] = c;
                }

                @Override
                public void onPcm(short[] s, int n) {
                    buf.add(KaraokeMix.stereoOf(s, n, ch[0]), ch[0] == 1 ? n * 2 : (n / ch[0]) * 2);
                }
            }, cancel::get);
            if (!ok) {
                fail("decoding failed");
                return false;
            }
            WavWriter w = new WavWriter(part, rate[0], 2);
            final int[] lastSpoken = {0};
            boolean done = AiPipeline.separate(buf.data, buf.size, rate[0], engine, w, pct -> {
                status = "making AI karaoke " + pct + "%";
                if (pct >= 50 && lastSpoken[0] < 50) {
                    lastSpoken[0] = 50;
                    Jarvis.announce("Karaoke is halfway.");
                }
            }, cancel::get);
            boolean wrote = w.finish();
            if (!done || !wrote) {
                fail("the AI model failed on this song");
                return false;
            }
            return true;
        } finally {
            engine.close();
        }
    }

    /** Stops the current job at the next chunk (used when the cache is cleared). */
    public static void cancelAll() {
        cancel.set(true);
        WORKER.execute(() -> cancel.set(false));
    }
}
