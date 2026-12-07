package com.example.voiceassistant.features.widget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * The "Jarvis" home-screen widget: a big Talk button (starts listening, tap again to stop), the
 * next reminder, today's water and the date; tapping the rest opens Jarvis. Add it from the
 * launcher's widget list or say "add the Jarvis widget to my home screen".
 */
public class JarvisWidgetProvider extends AppWidgetProvider {
    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (WidgetUpdater.ACTION_PINNED.equals(action)) {
            // The launcher placed the widget the user asked for. Said only while Jarvis is idle, so it
            // never talks over the user; the widget on screen says the same otherwise.
            WidgetUpdater.refresh(context, async());
            Jarvis.converse(WidgetFlow::pinned);
            return;
        }
        if (Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            // The clock or time zone moved: the date, "Today/Tomorrow" and the redraw alarm are stale.
            WidgetUpdater.refresh(context, async());
            return;
        }
        if (action == null && intent.getBooleanExtra(WidgetUpdater.EXTRA_TICK, false)) {
            // Our own alarm: a reminder has rung or the day changed.
            WidgetUpdater.refresh(context, async());
            return;
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        WidgetUpdater.refresh(context, async());
    }

    @Override
    public void onEnabled(Context context) {
        WidgetUpdater.refresh(context, async());
    }

    @Override
    public void onDisabled(Context context) {
        Jarvis.cancel(context, JarvisWidgetProvider.class, WidgetUpdater.TICK_REQUEST);
    }

    /** Keeps the process alive until the background redraw finishes. */
    private Runnable async() {
        PendingResult pending = goAsync();
        return pending == null ? null : pending::finish;
    }
}
