package com.example.voiceassistant.features.world;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.widget.RemoteViews;

import com.example.voiceassistant.features.api.Jarvis;

import java.util.List;

/**
 * The "Know your world" home-screen widget: the top three headlines, gold 24K in India, USD/INR with an arrow, the number of
 * breakout stocks; a tap opens {@link WorldActivity}. It draws what is on the phone (no network of its own); the news refresh
 * job redraws it after each read. Needs a manifest entry with {@code res/xml/world_widget_info.xml}.
 */
public class WorldWidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        final PendingResult pending = goAsync();
        Thread t = new Thread(() -> {
            try {
                draw(context.getApplicationContext(), manager, ids);
            } finally {
                if (pending != null) pending.finish();
            }
        }, "jarvis-world-widget");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void onEnabled(Context context) {
        WorldSchedule.start(context);
    }

    /** Redraws every placed widget (after a refresh). */
    public static void refreshAll(Context app) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(app);
            int[] ids = m.getAppWidgetIds(new ComponentName(app, WorldWidgetProvider.class));
            if (ids != null && ids.length > 0) draw(app, m, ids);
        } catch (RuntimeException ignored) {
            // no widget placed, or the launcher is not ready
        }
    }

    private static int id(Context app, String name) {
        return res(app, "id", name);
    }

    /** Looked up by name, like the Jarvis widget does, so this class compiles before the resources are merged. */
    private static int res(Context app, String type, String name) {
        return app.getResources().getIdentifier(name, type, app.getPackageName());
    }

    static void draw(Context app, AppWidgetManager manager, int[] ids) {
        try {
            boolean ta = Jarvis.tamil(app);
            List<WorldItem> all = WorldStore.load(app);
            WorldWidgetModel w = WorldWidgetModel.build(all, WorldStore.loadMarkets(app), System.currentTimeMillis(), ta);
            RemoteViews v = new RemoteViews(app.getPackageName(), res(app, "layout", "world_widget"));
            int[] lines = {id(app, "world_w_h1"), id(app, "world_w_h2"), id(app, "world_w_h3")};
            for (int i = 0; i < lines.length; i++) {
                String s = i < w.headlines.size() ? w.headlines.get(i) : (i == 0 ? (ta ? "செய்திகள் இன்னும் வரவில்லை, தட்டிப் பாருங்கள்." : "No headlines yet, tap to open.") : "");
                v.setTextViewText(lines[i], s);
            }
            v.setTextViewText(id(app, "world_w_gold"), w.gold);
            v.setTextViewText(id(app, "world_w_fx"), w.fx);
            v.setTextViewText(id(app, "world_w_breakouts"), w.breakouts);
            v.setTextViewText(id(app, "world_w_asof"), w.asOf);
            PendingIntent open = PendingIntent.getActivity(app, 0x70D1, WorldActivity.intent(app),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            v.setOnClickPendingIntent(id(app, "world_w_root"), open);
            for (int id : ids) manager.updateAppWidget(id, v);
        } catch (RuntimeException ignored) {
            // the widget keeps what it showed
        }
    }
}
