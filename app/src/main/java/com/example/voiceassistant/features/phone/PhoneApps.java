package com.example.voiceassistant.features.phone;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.example.voiceassistant.utils.IntentClassifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds installed apps by spoken name, and the cab and food apps on the phone. */
final class PhoneApps {
    private PhoneApps() {}

    /** An installed app. */
    static final class App {
        final String label;
        final String pkg;

        App(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    /** Ride apps, in the order they're offered. */
    static final String[][] CAB_APPS = {
            {"Uber", "com.ubercab"},
            {"Ola", "com.olacabs.customer"},
            {"Rapido", "com.rapido.passenger"},
            {"Namma Yatri", "in.juspay.nammayatri"},
            {"BluSmart", "com.blusmart.rider"},
    };

    /** Food apps, in the order they're offered. */
    static final String[][] FOOD_APPS = {
            {"Swiggy", "in.swiggy.android"},
            {"Zomato", "com.application.zomato"},
            {"EatSure", "com.done.faasos"},
            {"magicpin", "com.magicpin.local"},
    };

    /** Similarity of a spoken name to an app label (1 exact .. 0 unrelated). Pure, unit-tested. */
    static float score(String spoken, String label) {
        String q = spoken.toLowerCase(Locale.ROOT).trim();
        String l = label.toLowerCase(Locale.ROOT).trim();
        String qc = q.replaceAll("[^a-z0-9]", "");
        String lc = l.replaceAll("[^a-z0-9]", "");
        if (q.isEmpty() || l.isEmpty()) return 0f;
        if (l.equals(q) || (!qc.isEmpty() && lc.equals(qc))) return 1f;
        if (l.startsWith(q) || q.startsWith(l) || (!qc.isEmpty() && (lc.startsWith(qc) || qc.startsWith(lc)))) return 0.9f;
        if (q.length() >= 3 && l.contains(q)) return 0.8f;
        return IntentClassifier.stringSimilarity(q, l);
    }

    /** The best launcher app for the spoken name, or null when none is close enough. */
    static App find(Context ctx, String spoken) {
        PackageManager pm = ctx.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps;
        try {
            apps = pm.queryIntentActivities(main, 0);
        } catch (RuntimeException e) {
            return null;
        }
        App best = null;
        float bestScore = 0f;
        for (ResolveInfo info : apps) {
            String label = String.valueOf(info.loadLabel(pm));
            float s = score(spoken, label);
            if (s > bestScore) {
                bestScore = s;
                best = new App(label, info.activityInfo.packageName);
            }
        }
        return bestScore >= 0.7f ? best : null;
    }

    /** Which of {@code table} are installed (label -> package), in table order. */
    static Map<String, String> installed(Context ctx, String[][] table) {
        Map<String, String> out = new LinkedHashMap<>();
        PackageManager pm = ctx.getPackageManager();
        for (String[] row : table) {
            try {
                if (pm.getLaunchIntentForPackage(row[1]) != null) out.put(row[0], row[1]);
            } catch (RuntimeException ignored) {
                // Not visible or not installed.
            }
        }
        return out;
    }

    /** The table row whose name the user said ("uber", "namma yatri"), or null. */
    static String[] named(String[][] table, String spoken) {
        if (spoken == null || spoken.isEmpty()) return null;
        String s = spoken.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        for (String[] row : table) {
            if (row[0].toLowerCase(Locale.ROOT).replaceAll("\\s+", "").equals(s)) return row;
        }
        return null;
    }

    static List<String> names(Map<String, String> apps) {
        return new ArrayList<>(apps.keySet());
    }
}
