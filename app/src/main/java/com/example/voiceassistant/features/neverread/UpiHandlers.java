package com.example.voiceassistant.features.neverread;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * Fills {@link NeverRead}'s cache of UPI pay apps from the phone: every app that opens a UPI pay link (ACTION_VIEW). Loaded once when
 * the accessibility service connects (or payguard first sees a window), and again whenever an app is installed, updated or
 * removed while Jarvis runs. Main thread. Never throws.
 */
public final class UpiHandlers {
    private static final String TAG = "NeverRead";

    /** The seam: who handles UPI pay links on this phone (package names). */
    interface Source {
        List<String> packages(Context context);
    }

    static Source source = UpiHandlers::query;
    private static BroadcastReceiver receiver;
    private static boolean loaded;

    private UpiHandlers() {}

    /** Loads the cache once and starts listening for app installs and removals. Cheap after the first call. */
    public static void ensure(Context context) {
        if (context == null || loaded) return;
        refresh(context);
        listen(context);
    }

    /** Asks the phone again and replaces the cache. */
    public static void refresh(Context context) {
        try {
            Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            NeverRead.setUpiHandlers(NeverRead.mergeUpiHandlers(source.packages(app), app.getPackageName()));
            loaded = true;
            Log.i(TAG, "upi handlers: " + NeverRead.upiHandlers().size());
        } catch (RuntimeException e) {
            Log.w(TAG, "upi handlers: " + e.getClass().getSimpleName());
        }
    }

    private static void listen(Context context) {
        if (receiver != null) return;
        try {
            Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
            BroadcastReceiver r = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    refresh(c);
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(Intent.ACTION_PACKAGE_ADDED);
            f.addAction(Intent.ACTION_PACKAGE_REMOVED);
            f.addAction(Intent.ACTION_PACKAGE_REPLACED);
            f.addDataScheme("package");
            ContextCompat.registerReceiver(app, r, f, ContextCompat.RECEIVER_NOT_EXPORTED);
            receiver = r;
        } catch (RuntimeException e) {
            Log.w(TAG, "package listener: " + e.getClass().getSimpleName());
        }
    }

    private static List<String> query(Context context) {
        List<String> out = new ArrayList<>();
        Intent upi = new Intent(Intent.ACTION_VIEW, new Uri.Builder().scheme("upi").authority("pay").build());
        for (ResolveInfo ri : context.getPackageManager().queryIntentActivities(upi, 0)) {
            if (ri.activityInfo != null && ri.activityInfo.packageName != null) out.add(ri.activityInfo.packageName);
        }
        return out;
    }
}
