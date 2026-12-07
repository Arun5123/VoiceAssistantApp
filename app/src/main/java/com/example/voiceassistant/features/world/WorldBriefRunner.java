package com.example.voiceassistant.features.world;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.features.api.Jarvis;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Builds the world brief from the record (reading fresh news first when the record is old) and hands the text on. */
final class WorldBriefRunner {
    private WorldBriefRunner() {}

    private static final String TAG = "WorldBriefRunner";

    /** Background thread: refresh when stale, pick headlines, read the markets, translate for Tamil, compose; text on the main thread. */
    static void prepare(Context ctx, boolean tamil, Consumer<String> done) {
        Context app = ctx.getApplicationContext();
        try {
            WorldRefresh.run(app, false, false);
            long now = System.currentTimeMillis();
            List<WorldItem> all = WorldStore.load(app);
            WorldBrief.Parts parts = WorldBrief.pick(all, now, 2);
            WorldMarkets.Data md = WorldMarkets.load(app);
            if (md.isEmpty()) md = WorldStore.loadMarkets(app);
            WorldMarkets.Data market = md;
            if (!tamil) {
                String text = WorldBrief.compose(parts, market, false);
                MainThread.get().post(() -> done.accept(text));
                return;
            }
            List<String> flat = new ArrayList<>();
            flat.addAll(parts.world);
            flat.addAll(parts.india);
            flat.addAll(parts.tn);
            int w = parts.world.size();
            int i = parts.india.size();
            WorldTranslate.all(flat, lines -> {
                WorldBrief.Parts p = new WorldBrief.Parts();
                p.world.addAll(lines.subList(0, w));
                p.india.addAll(lines.subList(w, w + i));
                p.tn.addAll(lines.subList(w + i, lines.size()));
                done.accept(WorldBrief.compose(p, market, true));
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "brief failed", e);
        }
    }

    /** The 9 PM delivery: speak when Jarvis is idle, else a notification. One brief per day. */
    static void deliver(Context ctx) {
        Context app = ctx.getApplicationContext();
        long today = System.currentTimeMillis() / 86_400_000L;
        boolean tamil = Jarvis.tamil(app);
        prepare(app, tamil, text -> {
            WorldStore.markBrief(app, today);
            boolean talking = Jarvis.converse(c -> c.reply(text));
            if (!talking) WorldNotifier.brief(app, text);
        });
    }
}
