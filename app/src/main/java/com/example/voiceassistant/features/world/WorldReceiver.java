package com.example.voiceassistant.features.world;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** The world-news alarms. Needs a manifest entry (not exported). Work runs on a short background thread. */
public class WorldReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        String kind = intent == null ? null : intent.getStringExtra(WorldSchedule.EXTRA_KIND);
        if (kind == null) kind = WorldSchedule.KIND_REFRESH;
        final PendingResult pending = goAsync();
        final String k = kind;
        Thread t = new Thread(() -> {
            try {
                if (WorldSchedule.KIND_BRIEF.equals(k)) {
                    WorldSchedule.scheduleBrief(app); // tomorrow's
                    long today = System.currentTimeMillis() / 86_400_000L;
                    if (WorldStore.briefOn(app) && WorldStore.lastBriefDay(app) != today) WorldBriefRunner.deliver(app);
                } else {
                    WorldSchedule.scheduleRefresh(app, WorldSchedule.EVERY_MS);
                    WorldRefresh.run(app, true, true);
                }
            } catch (RuntimeException e) {
                Log.w("WorldReceiver", "alarm failed", e);
            } finally {
                if (pending != null) pending.finish();
            }
        }, "jarvis-world");
        t.setDaemon(true);
        t.start();
    }
}
