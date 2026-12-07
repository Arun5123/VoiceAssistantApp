package com.example.voiceassistant.assist;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Recent exchanges with Jarvis, shown as a chat on the home screen. Kept on the device only. */
public final class ConversationLog {
    private static final String PREFS = "ConversationLog";
    private static final String KEY = "lines";
    private static final int MAX_LINES = 30;

    public static final class Line {
        public final boolean fromUser;
        public final String text;
        public final long time;

        Line(boolean fromUser, String text, long time) {
            this.fromUser = fromUser;
            this.text = text;
            this.time = time;
        }
    }

    private ConversationLog() {}

    public static synchronized void add(Context context, boolean fromUser, String text) {
        if (text == null || text.trim().isEmpty()) return;
        // BUG-33: a card or login secret is never written to the chat history in clear text (the service logs the user's line before routing).
        text = com.example.voiceassistant.utils.Secrets.mask(text);
        JSONArray arr = load(context);
        try {
            arr.put(new JSONObject().put("u", fromUser).put("t", text.trim()).put("at", System.currentTimeMillis()));
        } catch (JSONException e) {
            return;
        }
        while (arr.length() > MAX_LINES) arr.remove(0);
        prefs(context).edit().putString(KEY, arr.toString()).apply();
    }

    /** Oldest first. */
    public static synchronized List<Line> lines(Context context) {
        JSONArray arr = load(context);
        List<Line> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o != null) out.add(new Line(o.optBoolean("u"), o.optString("t"), o.optLong("at")));
        }
        return out;
    }

    public static synchronized void clear(Context context) {
        prefs(context).edit().remove(KEY).apply();
    }

    private static JSONArray load(Context context) {
        try {
            return new JSONArray(prefs(context).getString(KEY, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
