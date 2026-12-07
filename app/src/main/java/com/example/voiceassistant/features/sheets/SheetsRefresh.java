package com.example.voiceassistant.features.sheets;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;

/**
 * The once-a-day refresh (about 2:40 AM): always tops up the private usage history (when Usage access is on), and rewrites the two
 * Excel files in Downloads/Jarvis once the owner has saved them once. Booked by {@link #schedule}; the receiver books the next day.
 */
public class SheetsRefresh extends BroadcastReceiver {
    private static final String TAG = "SheetsRefresh";
    static final int REQUEST_CODE = 0x5E7;
    static final int HOUR = 2, MINUTE = 40;

    /** Books the next run. Call at app start (and it re-books itself after every run). */
    public static void schedule(Context ctx) {
        try {
            Jarvis.scheduleDaily(ctx.getApplicationContext(), SheetsRefresh.class, REQUEST_CODE, HOUR, MINUTE);
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't book the refresh: " + e.getMessage());
        }
    }

    /** One refresh now (blocking). */
    public static void refreshNow(Context ctx) {
        try {
            if (UsageReader.hasAccess(ctx)) {
                if (SheetsData.auto(ctx)) SheetsData.saveUsage(ctx);
                else UsageReader.refresh(ctx);
            }
            if (SheetsData.auto(ctx)) SheetsData.saveMoney(ctx);
        } catch (RuntimeException e) {
            Log.w(TAG, "Refresh failed: " + e.getMessage());
        }
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        Context app = context.getApplicationContext();
        schedule(app);
        final PendingResult pending = goAsync();
        SheetsData.WORK.execute(() -> {
            try {
                refreshNow(app);
            } finally {
                pending.finish();
            }
        });
    }
}
