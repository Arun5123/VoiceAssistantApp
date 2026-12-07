package com.example.voiceassistant.features.groupmsg;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.api.PhoneEvents;
import com.example.voiceassistant.services.NotificationReaderService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The groups Jarvis knows: every WhatsApp / Telegram group whose message notification it has
 * seen (kept on the phone, newest 40), the ones in the unread notifications now, and the user's
 * own names for them ("family group means Kutty Family").
 */
public final class GroupBook {
    private GroupBook() {}

    static final String STORE = "groupmsg";
    private static final String KEY_SEEN = "seen";
    private static final String KEY_ALIASES = "aliases";
    private static final int MAX_SEEN = 40;

    private static final PhoneEvents.MessageListener LISTENER = GroupBook::onMessage;

    /** App-start hook: remember group titles as their messages arrive. */
    public static void init(Context context) {
        PhoneEvents.onMessage(LISTENER);
    }

    static boolean supportedApp(String pkg) {
        return GroupCommand.WHATSAPP.equals(pkg) || GroupCommand.WHATSAPP_BUSINESS.equals(pkg) || GroupCommand.TELEGRAM.equals(pkg);
    }

    private static void onMessage(Context context, String app, String sender, String text, boolean group, long timeMs) {
        if (!group || !supportedApp(app) || sender == null) return;
        int colon = sender.indexOf(": ");
        String title = colon > 0 ? sender.substring(0, colon) : sender;
        title = title.replaceAll("\\s*\\(\\d+ (?:new )?messages?\\)\\s*", "").trim();
        if (title.isEmpty()) return;
        Context appCtx = context.getApplicationContext();
        String name = title;
        new Thread(() -> remember(appCtx, name, app, timeMs), "group-book").start();
    }

    static synchronized void remember(Context context, String title, String app, long at) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONArray old = store.array(KEY_SEEN);
        JSONArray out = new JSONArray();
        String key = GroupMatcher.norm(title);
        try {
            out.put(new JSONObject().put("t", title).put("app", app).put("at", at));
            for (int i = 0; i < old.length() && out.length() < MAX_SEEN; i++) {
                JSONObject o = old.optJSONObject(i);
                if (o == null) continue;
                if (GroupMatcher.norm(o.optString("t")).equals(key) && app.equals(o.optString("app"))) continue;
                out.put(o);
            }
        } catch (JSONException e) {
            return;
        }
        store.put(KEY_SEEN, out);
    }

    /** Seen groups plus the ones in today's unread notifications. Background thread. */
    static List<GroupMatcher.Group> known(Context context) {
        List<GroupMatcher.Group> out = new ArrayList<>();
        JSONArray seen = JsonStore.of(context, STORE).array(KEY_SEEN);
        for (int i = 0; i < seen.length(); i++) {
            JSONObject o = seen.optJSONObject(i);
            if (o != null) out.add(new GroupMatcher.Group(o.optString("t"), o.optString("app"), o.optLong("at")));
        }
        if (NotificationReaderService.isEnabled(context)) {
            for (NotificationReaderService.Item item : NotificationReaderService.unread()) {
                if (!supportedApp(item.packageName)) continue;
                String title = liveTitle(item);
                if (title != null && !title.isEmpty()) out.add(new GroupMatcher.Group(title, item.packageName, item.time));
            }
        }
        return out;
    }

    /** The group a notification belongs to, or null for a one-to-one chat. */
    static String liveTitle(NotificationReaderService.Item item) {
        if (item.groupChat && !item.conversationTitle.isEmpty()) {
            return item.conversationTitle.replaceAll("\\s*\\(\\d+ (?:new )?messages?\\)\\s*", "").trim();
        }
        return GroupMatcher.groupFromTitle(item.title);
    }

    static Map<String, String> aliases(Context context) {
        Map<String, String> out = new LinkedHashMap<>();
        JSONObject o = JsonStore.of(context, STORE).object(KEY_ALIASES);
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            out.put(k, o.optString(k));
        }
        return out;
    }

    static synchronized void saveAlias(Context context, String shortName, String title) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONObject o = store.object(KEY_ALIASES);
        try {
            o.put(GroupMatcher.norm(shortName), title.trim());
        } catch (JSONException e) {
            return;
        }
        store.put(KEY_ALIASES, o);
    }

    /** True when a saved name was removed. */
    static synchronized boolean forgetAlias(Context context, String shortName) {
        JsonStore store = JsonStore.of(context, STORE);
        JSONObject o = store.object(KEY_ALIASES);
        if (o.remove(GroupMatcher.norm(shortName)) == null) return false;
        store.put(KEY_ALIASES, o);
        return true;
    }
}
