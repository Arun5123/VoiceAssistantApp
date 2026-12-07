package com.example.voiceassistant.utils;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Log;

import java.util.List;
import java.util.Locale;

public class AppHelper {
    private static final String TAG = "AppHelper";
    private static final float MIN_LABEL_SIMILARITY = 0.7f;

    /** Launches the app and returns its label, or null when nothing suitable is installed. */
    public static String openAppByName(Context context, String appName) {
        if (appName == null || appName.trim().isEmpty()) return null;
        String query = appName.trim().toLowerCase(Locale.ROOT);
        PackageManager pm = context.getPackageManager();

        // System apps whose package differs per manufacturer are opened by intent instead.
        Intent systemIntent = getSystemAppIntent(query);
        if (systemIntent != null && startActivity(context, systemIntent)) {
            return appName.trim();
        }

        String mappedPkg = getMappedPackageName(query);
        if (mappedPkg != null && launchPackage(context, pm, mappedPkg)) {
            return labelFor(pm, mappedPkg, appName.trim());
        }

        // Best launcher label match (not the first one above a loose threshold).
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> launchables = pm.queryIntentActivities(mainIntent, 0);
        ResolveInfo best = null;
        float bestScore = 0f;
        for (ResolveInfo info : launchables) {
            String label = info.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
            float score;
            if (label.equals(query)) score = 1f;
            else if (label.startsWith(query) || query.startsWith(label)) score = 0.9f;
            else if (label.contains(query) && query.length() >= 3) score = 0.8f;
            else score = IntentClassifier.stringSimilarity(query, label);
            if (score > bestScore) {
                bestScore = score;
                best = info;
            }
        }
        if (best != null && bestScore >= MIN_LABEL_SIMILARITY
                && launchPackage(context, pm, best.activityInfo.packageName)) {
            return best.loadLabel(pm).toString();
        }
        return null;
    }

    private static Intent getSystemAppIntent(String q) {
        String compact = q.replaceAll("\\s+", "");
        if (compact.equals("camera") || compact.contains("கேமரா")) {
            return new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA);
        }
        if (compact.equals("settings") || compact.contains("செட்டிங்ஸ்") || compact.contains("அமைப்பு")) {
            return new Intent(Settings.ACTION_SETTINGS);
        }
        if (compact.equals("phone") || compact.equals("dialer") || compact.equals("போன்")) {
            return new Intent(Intent.ACTION_DIAL);
        }
        return null;
    }

    private static boolean startActivity(Context context, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.w(TAG, "No activity for " + intent.getAction());
            return false;
        }
    }

    private static boolean launchPackage(Context context, PackageManager pm, String packageName) {
        Intent launchIntent = pm.getLaunchIntentForPackage(packageName);
        return launchIntent != null && startActivity(context, launchIntent);
    }

    public static boolean isInstalled(Context context, String packageName) {
        return context.getPackageManager().getLaunchIntentForPackage(packageName) != null;
    }

    private static String labelFor(PackageManager pm, String pkg, String fallback) {
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return fallback;
        }
    }

    public static String getMappedPackageName(String query) {
        if (query == null) return null;
        String q = query.toLowerCase(Locale.ROOT).replaceAll("\\s+", "");
        if (q.contains("whatsapp") || q.contains("வாட்ஸ்அப்") || q.contains("வாட்ஸ்ஆப்")) return "com.whatsapp";
        if (q.contains("youtube") || q.contains("யூடியூப்")) return "com.google.android.youtube";
        if (q.contains("instagram") || q.equals("insta") || q.contains("இன்ஸ்டா")) return "com.instagram.android";
        if (q.contains("chrome") || q.contains("browser") || q.contains("உலாவி")) return "com.android.chrome";
        if (q.contains("maps") || q.contains("வரைபடம்") || q.contains("மேப்ஸ்")) return "com.google.android.apps.maps";
        if (q.contains("telegram") || q.contains("டெலிகிராம்")) return "org.telegram.messenger";
        if (q.contains("spotify")) return "com.spotify.music";
        if (q.contains("facebook") || q.contains("பேஸ்புக்")) return "com.facebook.katana";
        if (q.contains("gmail") || q.contains("ஜிமெயில்")) return "com.google.android.gm";
        if (q.contains("outlook") || q.contains("அவுட்லுக்")) return "com.microsoft.office.outlook";
        if (q.contains("paytm") || q.contains("பேடிஎம்")) return "net.one97.paytm";
        if (q.contains("phonepe") || q.contains("போன்பே")) return "com.phonepe.app";
        if (q.contains("gpay") || q.contains("googlepay") || q.contains("கூகுள்பே")) return "com.google.android.apps.nbu.paisa.user";
        if (q.contains("amazon") || q.contains("அமேசான்")) return "in.amazon.mShop.android.shopping";
        if (q.contains("flipkart") || q.contains("பிளிப்கார்ட்")) return "com.flipkart.android";
        return null;
    }
}
