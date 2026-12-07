package com.example.voiceassistant.features.world;

import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.api.Jarvis;

/** The two alarms: a news refresh every 30 minutes and the evening brief (default 9 PM). */
public final class WorldSchedule {
    private WorldSchedule() {}

    static final int REQUEST_REFRESH = 0x70C1;
    static final int REQUEST_BRIEF = 0x70C2;
    static final String EXTRA_KIND = "world_kind";
    static final String KIND_REFRESH = "refresh";
    static final String KIND_BRIEF = "brief";
    public static final long EVERY_MS = 30 * 60_000L;

    /** Books both alarms (app start, boot, after a setting change). */
    public static void start(Context ctx) {
        Context app = ctx.getApplicationContext();
        scheduleRefresh(app, 60_000L);
        scheduleBrief(app);
    }

    static void scheduleRefresh(Context app, long inMs) {
        Jarvis.scheduleAt(app, WorldReceiver.class, REQUEST_REFRESH, System.currentTimeMillis() + inMs,
                new Intent().putExtra(EXTRA_KIND, KIND_REFRESH));
    }

    static void scheduleBrief(Context app) {
        if (!WorldStore.briefOn(app)) {
            Jarvis.cancel(app, WorldReceiver.class, REQUEST_BRIEF);
            return;
        }
        Jarvis.scheduleAt(app, WorldReceiver.class, REQUEST_BRIEF, Jarvis.nextDailyReal(WorldStore.briefHour(app), 0),
                new Intent().putExtra(EXTRA_KIND, KIND_BRIEF));
    }
}
