package com.example.voiceassistant.features.vault;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.example.voiceassistant.features.api.Jarvis;
import com.example.voiceassistant.features.api.JsonStore;

import org.json.JSONArray;

import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Expiry reminders 30, 7 and 1 day before a saved document runs out (10:20 AM): a notification
 * plus a spoken line when Jarvis is running. One alarm at a time, for the next reminder; booked
 * again at app start, boot (via FeatureHooks) and whenever a document is saved or deleted.
 */
public final class VaultReminders {
    private VaultReminders() {}

    private static final String TAG = "VaultReminders";
    static final String STORE = "vault";
    private static final String KEY_FIRED = "fired";
    private static final int REQUEST = 0x7A01;
    private static final int NOTIFICATION_BASE = 0x7A10;

    /** Background thread for Keystore, disk and alarms. */
    static final ExecutorService WORK = Executors.newSingleThreadExecutor(r -> new Thread(r, "vault"));

    /** Books the next reminder (app start, boot, after a save or delete). Returns at once. */
    public static void schedule(Context context) {
        Context app = context.getApplicationContext();
        WORK.execute(() -> {
            try {
                reschedule(app);
            } catch (RuntimeException e) {
                Log.e(TAG, "Scheduling failed", e);
            }
        });
    }

    /** How long to wait before looking again when the vault couldn't be opened (review S6: locked phone). */
    static final long RETRY_MS = 60 * 60 * 1000L;

    /**
     * Books the next reminder from the vault. When the vault can't be opened (the phone is locked, review S6), the
     * booked alarm is NOT cancelled: a look-again alarm is booked instead, so a locked boot never drops reminders.
     */
    static void reschedule(Context app) {
        VaultStore.Loaded loaded = VaultStore.open(app);
        if (loaded.ok()) scheduleNow(app, loaded.docs);
        else Jarvis.scheduleAt(app, Receiver.class, REQUEST, System.currentTimeMillis() + RETRY_MS, null);
    }

    static void scheduleNow(Context app, List<VaultDoc> docs) {
        long next = ExpiryPlan.next(docs, System.currentTimeMillis(), fired(app), ZoneId.systemDefault());
        if (next < 0) Jarvis.cancel(app, Receiver.class, REQUEST);
        else Jarvis.scheduleAt(app, Receiver.class, REQUEST, next, null);
    }

    static Set<String> fired(Context app) {
        Set<String> out = new HashSet<>();
        JSONArray arr = JsonStore.of(app, STORE).array(KEY_FIRED);
        for (int i = 0; i < arr.length(); i++) out.add(arr.optString(i));
        return out;
    }

    /** Keeps only the keys of documents that still exist, plus the new ones. */
    private static void saveFired(Context app, Set<String> fired, List<VaultDoc> docs) {
        Set<String> ids = new HashSet<>();
        for (VaultDoc d : docs) ids.add(d.id);
        JSONArray arr = new JSONArray();
        for (String k : fired) {
            int colon = k.indexOf(':');
            if (colon > 0 && ids.contains(k.substring(0, colon))) arr.put(k);
        }
        JsonStore.of(app, STORE).put(KEY_FIRED, arr);
    }

    /** Gives the reminders that are due. */
    static void check(Context app) {
        VaultStore.Loaded loaded = VaultStore.open(app);
        if (!loaded.ok()) {
            // Locked (or a Keystore hiccup): the vault stays shut, so look again in an hour; nothing is marked fired.
            Jarvis.scheduleAt(app, Receiver.class, REQUEST, System.currentTimeMillis() + RETRY_MS, null);
            return;
        }
        List<VaultDoc> docs = loaded.docs;
        Set<String> fired = fired(app);
        boolean tamil = Jarvis.tamil(app);
        VaultSpeech.Lang lang = (ta, en) -> tamil ? ta : en;
        List<ExpiryPlan.Due> due = ExpiryPlan.due(docs, System.currentTimeMillis(), fired, ZoneId.systemDefault());
        StringBuilder spoken = new StringBuilder();
        for (ExpiryPlan.Due d : due) {
            String text = ExpiryPlan.text(lang, d);
            String title = d.doc.type == DocType.WARRANTY ? lang.t("வாரண்டி முடிகிறது", "Warranty ending")
                    : lang.t("புதுப்பிக்கும் நேரம்", "Renewal reminder");
            Jarvis.notify(app, NOTIFICATION_BASE + (d.doc.id.hashCode() & 0xFF), title, text);
            if (spoken.length() > 0) spoken.append(' ');
            spoken.append(text);
            fired.add(d.key());
        }
        if (spoken.length() > 0) Jarvis.announce(spoken.toString());
        saveFired(app, fired, docs);
        scheduleNow(app, docs);
    }

    /** The reminder alarm. Registered in the manifest. */
    public static class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            Context app = context.getApplicationContext();
            PendingResult pending = goAsync();
            WORK.execute(() -> {
                try {
                    check(app);
                } catch (RuntimeException e) {
                    Log.e(TAG, "Reminder check failed", e);
                } finally {
                    pending.finish();
                }
            });
        }
    }
}
