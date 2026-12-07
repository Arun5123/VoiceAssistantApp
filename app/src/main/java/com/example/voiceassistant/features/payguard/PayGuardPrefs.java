package com.example.voiceassistant.features.payguard;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** The owner's payment-app settings, kept on the phone. Every read and write is guarded. */
public final class PayGuardPrefs {
    private static final String PREFS = "payguard_prefs";
    private static final String KEY_STEP_ASIDE = "step_aside";
    private static final String KEY_AUTO_REENABLE = "auto_reenable";
    private static final String KEY_USER_PACKAGES = "user_pay_packages";

    private PayGuardPrefs() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** "Step aside for payment apps": Jarvis also switches off its own screen reading while a payment app is open. */
    public static boolean isStepAside(Context context) {
        try {
            return prefs(context).getBoolean(KEY_STEP_ASIDE, true); // default ON (owner, 2026-12-01: GPay blocks while screen reading is on)
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static void setStepAside(Context context, boolean on) {
        try {
            prefs(context).edit().putBoolean(KEY_STEP_ASIDE, on).apply();
        } catch (RuntimeException e) {
            // Keep the old value; the next try will overwrite it.
        }
    }

    /** "Turn screen reading back on automatically" after a payment app (works only with WRITE_SECURE_SETTINGS and Usage access). Default ON. */
    public static boolean isAutoReenable(Context context) {
        try {
            return prefs(context).getBoolean(KEY_AUTO_REENABLE, true);
        } catch (RuntimeException e) {
            return true;
        }
    }

    public static void setAutoReenable(Context context, boolean on) {
        try {
            prefs(context).edit().putBoolean(KEY_AUTO_REENABLE, on).apply();
        } catch (RuntimeException e) {
            // Keep the old value; the next try will overwrite it.
        }
    }

    /** Packages the owner added by voice ("that app is a payment app"). */
    public static Set<String> userPackages(Context context) {
        try {
            Set<String> stored = prefs(context).getStringSet(KEY_USER_PACKAGES, null);
            return stored == null ? new HashSet<>() : new HashSet<>(stored);
        } catch (RuntimeException e) {
            return new HashSet<>();
        }
    }

    public static void addUserPackage(Context context, String pkg) {
        if (pkg == null || pkg.trim().isEmpty()) return;
        try {
            Set<String> packages = userPackages(context);
            packages.add(pkg.trim());
            prefs(context).edit().putStringSet(KEY_USER_PACKAGES, packages).apply();
            com.example.voiceassistant.features.neverread.NeverRead.setUserPackages(packages); // never read from now on
        } catch (RuntimeException e) {
            // Not saved; the owner can say it again.
        }
    }
}
