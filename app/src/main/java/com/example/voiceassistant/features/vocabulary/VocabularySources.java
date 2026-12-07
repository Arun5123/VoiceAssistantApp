package com.example.voiceassistant.features.vocabulary;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.ContactAliases;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads the phrases the user is likely to say from the phone: taught words, the wake word, the
 * owner's name, nicknames, contacts (favourites and people called often first), list names, saved
 * places and launcher app names. Each source is optional: a missing permission or a broken store
 * just skips it. Background thread only (contacts and the package manager can be slow).
 */
final class VocabularySources {
    private static final String TAG = "Vocabulary";
    private static final long CALL_WINDOW_MS = 60L * 24 * 60 * 60 * 1000;
    private static final int MAX_CALL_ROWS = 1500;
    private static final int MAX_CONTACT_ROWS = 3000;

    private VocabularySources() {}

    /** Fills {@code r}; returns how many of its phrases are taught words. */
    static int collect(Context context, HintRanker r) {
        List<String> custom = VocabularyStore.load(context);
        for (String w : custom) r.add(w, HintRanker.CUSTOM);
        int taught = r.size();
        r.add("Jarvis", HintRanker.WAKE_WORD);
        safely("owner", () -> r.addPerson(ConfigManager.getOwnerName(context), HintRanker.OWNER));
        safely("nicknames", () -> nicknames(context, r));
        safely("contacts", () -> contacts(context, r, callCounts(context)));
        safely("lists", () -> lists(context, r));
        safely("places", () -> places(context, r));
        safely("apps", () -> apps(context, r));
        return taught;
    }

    private static void nicknames(Context context, HintRanker r) {
        for (Map.Entry<String, String> e : ContactAliases.all(context).entrySet()) {
            r.add(Spelling.capitalise(e.getKey()), HintRanker.NICKNAME);
            r.addPerson(e.getValue(), HintRanker.NICKNAME - HintRanker.FIRST_NAME_PENALTY);
        }
    }

    /** How often each contact name appears in the call log over the last 60 days (empty without permission). */
    private static Map<String, Integer> callCounts(Context context) {
        Map<String, Integer> counts = new HashMap<>();
        if (!granted(context, Manifest.permission.READ_CALL_LOG)) return counts;
        String[] projection = {CallLog.Calls.CACHED_NAME};
        long since = System.currentTimeMillis() - CALL_WINDOW_MS;
        try (Cursor cur = context.getContentResolver().query(CallLog.Calls.CONTENT_URI, projection,
                CallLog.Calls.DATE + " > ?", new String[]{String.valueOf(since)}, CallLog.Calls.DATE + " DESC")) {
            if (cur == null) return counts;
            int rows = 0;
            while (cur.moveToNext() && rows++ < MAX_CALL_ROWS) {
                String name = cur.getString(0);
                if (name == null || name.trim().isEmpty()) continue;
                counts.merge(name.trim().toLowerCase(Locale.ROOT), 1, Integer::sum);
            }
        }
        return counts;
    }

    private static void contacts(Context context, HintRanker r, Map<String, Integer> calls) {
        if (!granted(context, Manifest.permission.READ_CONTACTS)) return;
        String[] projection = {
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.STARRED,
                ContactsContract.Contacts.HAS_PHONE_NUMBER
        };
        try (Cursor cur = context.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI, projection, null, null, null)) {
            if (cur == null) return;
            int rows = 0;
            while (cur.moveToNext() && rows++ < MAX_CONTACT_ROWS) {
                String name = cur.getString(0);
                if (name == null) continue;
                boolean starred = cur.getInt(1) != 0;
                boolean phone = cur.getInt(2) != 0;
                Integer n = calls.get(name.trim().toLowerCase(Locale.ROOT));
                int weight = (starred ? HintRanker.FAVOURITE : phone ? HintRanker.CONTACT : HintRanker.CONTACT - 20)
                        + HintRanker.callBonus(n == null ? 0 : n);
                r.addPerson(name, weight);
            }
        }
    }

    /** List names from the lists feature's store ("shopping", "packing"), read only. */
    private static void lists(Context context, HintRanker r) {
        SharedPreferences p = context.getSharedPreferences("feature_lists", Context.MODE_PRIVATE);
        for (String key : p.getAll().keySet()) {
            if (key.startsWith("list:")) r.add(Spelling.capitalise(key.substring(5)), HintRanker.LIST);
        }
    }

    /** Saved place labels (place reminders), the home address's first part and the home city. */
    private static void places(Context context, HintRanker r) {
        JSONObject saved = JsonStore.of(context, "geo").object("places");
        for (Iterator<String> it = saved.keys(); it.hasNext(); ) {
            String key = it.next();
            JSONObject o = saved.optJSONObject(key);
            String label = o == null ? key : o.optString("label", key);
            r.add(Spelling.capitalise(label), HintRanker.PLACE);
        }
        String home = context.getSharedPreferences("feature_places", Context.MODE_PRIVATE).getString("home", "");
        if (home != null && !home.trim().isEmpty()) r.add(home.split(",")[0].trim(), HintRanker.PLACE);
        String city = ConfigManager.getHomeCity(context);
        if (city != null) r.add(city.trim(), HintRanker.PLACE);
    }

    private static void apps(Context context, HintRanker r) {
        PackageManager pm = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            if (info.activityInfo == null || context.getPackageName().equals(info.activityInfo.packageName)) continue;
            CharSequence label = info.loadLabel(pm);
            if (label != null) r.add(label.toString(), HintRanker.APP);
        }
    }

    private static boolean granted(Context context, String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    private static void safely(String source, Runnable read) {
        try {
            read.run();
        } catch (RuntimeException e) {
            Log.w(TAG, "skipped " + source + ": " + e.getMessage());
        }
    }
}
