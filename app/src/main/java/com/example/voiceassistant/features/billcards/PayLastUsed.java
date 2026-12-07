package com.example.voiceassistant.features.billcards;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.features.payguard.PayApps;
import com.example.voiceassistant.features.payguard.PayGuardPrefs;

/**
 * When each payment app was last in the foreground, so the "Pay with" list can put the owner's usual app first.
 * Written from {@code PayGuard.onForeground} (one NEEDS line) and when Jarvis opens an app from a bill card.
 * Only package names and times are kept, nothing from inside the apps.
 */
public final class PayLastUsed {
    private PayLastUsed() {}

    private static final String PREFS = "billcards_lastused";
    /** A write is skipped when the stored time is this recent: window events come in bursts. */
    private static final long MIN_GAP_MS = 60_000L;

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Called with every foreground package from PayGuard; records it when it is a payment app or a biller app we offer. Never throws. */
    public static void noteForeground(Context context, String pkg) {
        try {
            if (context == null || pkg == null || pkg.isEmpty()) return;
            if (!isOffered(context, pkg)) return;
            note(context, pkg, System.currentTimeMillis());
        } catch (RuntimeException e) {
            // ordering is a convenience; ignore
        }
    }

    /** Records {@code pkg} as used at {@code at}. Never throws. */
    public static void note(Context context, String pkg, long at) {
        try {
            SharedPreferences p = prefs(context);
            if (at - p.getLong(pkg, 0) < MIN_GAP_MS) return;
            p.edit().putLong(pkg, at).apply();
        } catch (RuntimeException e) {
            // ignore
        }
    }

    /** The last time {@code pkg} was seen in the foreground, 0 when never. */
    public static long get(Context context, String pkg) {
        try {
            return prefs(context).getLong(pkg, 0);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    static boolean isOffered(Context context, String pkg) {
        if (PayChoice.AMAZON.equals(pkg) || PayApps.isPaymentApp(pkg, PayGuardPrefs.userPackages(context))) return true;
        for (String[] row : PayAppList.BILLER_APPS) if (row[0].equals(pkg)) return true;
        return false;
    }
}
