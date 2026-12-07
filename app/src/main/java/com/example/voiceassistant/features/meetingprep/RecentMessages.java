package com.example.voiceassistant.features.meetingprep;

import android.content.Context;
import android.util.Log;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.services.NotificationReaderService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * A short memory of incoming messages (the last three days, at most 150, on the phone only), so
 * meeting prep can find "Ravi said he'd bring the numbers" even after the notification was read
 * and dismissed. Fed by {@link PhoneEvents#onMessage}; one-time codes are never kept.
 */
public final class RecentMessages {
    private RecentMessages() {}

    private static final String TAG = "RecentMessages";
    static final String STORE = "meetingprep_recent";
    private static final String KEY = "items";
    private static final int MAX = 150;
    private static final int MAX_TEXT = 300;
    static final long KEEP_MS = 3L * 24 * 60 * 60 * 1000;
    private static final Pattern SECRET = Pattern.compile(
            "(?i)\\b(?:otp|one[- ]time (?:password|code)|verification code|passcode|pin)\\b");
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final PhoneEvents.MessageListener LISTENER = RecentMessages::onMessage;

    /** From a FeatureHooks hook (app start). Registering twice is harmless. */
    public static void register() {
        PhoneEvents.onMessage(LISTENER);
    }

    private static void onMessage(Context context, String app, String sender, String text, boolean group, long timeMs) {
        if (text == null || text.trim().isEmpty() || SECRET.matcher(text).find()) return;
        if (!MeetingPrepSchedule.isOn(context)) return;
        Context ctx = context.getApplicationContext();
        String label = appLabel(app);
        EXECUTOR.execute(() -> {
            try {
                add(ctx, label, sender, text, timeMs > 0 ? timeMs : System.currentTimeMillis(), isEmail(app));
            } catch (RuntimeException e) {
                Log.w(TAG, "couldn't keep a message", e);
            }
        });
    }

    private static synchronized void add(Context ctx, String app, String sender, String text, long time, boolean email) {
        JsonStore store = JsonStore.of(ctx, STORE);
        JSONArray old = store.array(KEY);
        JSONArray kept = new JSONArray();
        long cutoff = System.currentTimeMillis() - KEEP_MS;
        int start = Math.max(0, old.length() - (MAX - 1));
        for (int i = start; i < old.length(); i++) {
            JSONObject o = old.optJSONObject(i);
            if (o != null && o.optLong("time") >= cutoff) kept.put(o);
        }
        try {
            String t = text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text;
            kept.put(new JSONObject().put("app", app).put("sender", sender == null ? "" : sender).put("text", t)
                    .put("time", time).put("email", email));
        } catch (JSONException ignored) {
            return;
        }
        store.put(KEY, kept);
    }

    /** Background thread. */
    static synchronized List<MeetingMatcher.Item> all(Context ctx) {
        List<MeetingMatcher.Item> out = new ArrayList<>();
        JSONArray a = JsonStore.of(ctx, STORE).array(KEY);
        long cutoff = System.currentTimeMillis() - KEEP_MS;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || o.optLong("time") < cutoff) continue;
            String sender = o.optString("sender");
            // Group messages come as "Group: Person"; the person is who said it.
            int colon = sender.indexOf(": ");
            if (colon > 0) sender = sender.substring(colon + 2);
            out.add(new MeetingMatcher.Item(o.optString("app"), sender, o.optString("text"), o.optLong("time"), o.optBoolean("email")));
        }
        return out;
    }

    /** "Forget the messages" when meeting prep is turned off. */
    static synchronized void clear(Context ctx) {
        JsonStore.of(ctx, STORE).put(KEY, new JSONArray());
    }

    static boolean isEmail(String pkg) {
        String p = pkg == null ? "" : pkg.toLowerCase(java.util.Locale.ROOT);
        return p.contains("com.google.android.gm") || p.contains("outlook") || p.contains("email") || p.contains("mail");
    }

    static String appLabel(String pkg) {
        String p = pkg == null ? "" : pkg.toLowerCase(java.util.Locale.ROOT);
        if (p.contains("whatsapp")) return "WhatsApp";
        if (p.contains("telegram")) return "Telegram";
        if (p.contains("com.google.android.gm")) return "Gmail";
        if (p.contains("outlook")) return "Outlook";
        if (p.contains("teams")) return "Teams";
        if (p.contains("slack")) return "Slack";
        if (p.contains("instagram")) return "Instagram";
        if (p.contains("messaging") || p.contains("mms") || p.contains("sms")) return "SMS";
        return NotificationReaderService.isMessagingApp(pkg) ? "chat" : "";
    }
}
