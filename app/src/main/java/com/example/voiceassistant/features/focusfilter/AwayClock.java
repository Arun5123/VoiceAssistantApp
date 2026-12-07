package com.example.voiceassistant.features.focusfilter;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.example.voiceassistant.features.api.JsonStore;
import com.example.voiceassistant.features.timetools.FocusPlan;
import com.example.voiceassistant.features.timetools.FocusScheduler;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Remembers when the user was away: screen off for over half an hour, Do Not Disturb on, focus
 * filter periods; and reads the driving/busy mode (comms) and pomodoro (timetools) state. Screen and
 * DND changes arrive through a receiver registered at app start (SCREEN_OFF can't be declared in the
 * manifest), so they're seen while Jarvis's service keeps the app alive.
 */
public final class AwayClock {
    private AwayClock() {}

    private static final String TAG = "AwayClock";
    private static final String KEY_PERIODS = "periods";
    private static final String KEY_SCREEN_OFF = "screen_off_at";
    private static final String KEY_DND = "dnd_at";
    private static final int MAX_PERIODS = 20;

    /** comms driving/busy mode: SharedPreferences "feature_comms", ModeState.encode() lines. */
    private static final String COMMS_PREFS = "feature_comms";

    private static BroadcastReceiver receiver;

    /** Registers the screen / DND receiver once (app start). */
    static synchronized void register(Context context) {
        if (receiver != null) return;
        Context app = context.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                String a = intent == null ? null : intent.getAction();
                if (a == null) return;
                try {
                    onEvent(c.getApplicationContext(), a);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Couldn't record " + a, e);
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED);
        ContextCompat.registerReceiver(app, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED);
        onEvent(app, NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED); // DND may already be on
    }

    private static void onEvent(Context ctx, String action) {
        JsonStore s = JsonStore.of(ctx, MessageLog.STORE);
        long now = System.currentTimeMillis();
        switch (action) {
            case Intent.ACTION_SCREEN_OFF:
                if (s.number(KEY_SCREEN_OFF, 0) <= 0) s.put(KEY_SCREEN_OFF, now);
                break;
            case Intent.ACTION_SCREEN_ON:
            case Intent.ACTION_USER_PRESENT: {
                long off = s.number(KEY_SCREEN_OFF, 0);
                if (off > 0 && now - off >= AwayWindow.MIN_SCREEN_OFF_MS) add(ctx, AwayWindow.SCREEN_OFF, off, now);
                if (off > 0) s.put(KEY_SCREEN_OFF, 0L);
                break;
            }
            default: { // DND changed
                NotificationManager nm = ctx.getSystemService(NotificationManager.class);
                if (nm == null) return;
                boolean dnd = nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                long since = s.number(KEY_DND, 0);
                if (dnd && since <= 0) s.put(KEY_DND, now);
                if (!dnd && since > 0) {
                    add(ctx, AwayWindow.DND, since, now);
                    s.put(KEY_DND, 0L);
                }
                break;
            }
        }
    }

    /** Stores an ended period. */
    static synchronized void add(Context ctx, String kind, long start, long end) {
        JsonStore s = JsonStore.of(ctx, MessageLog.STORE);
        JSONArray old = s.array(KEY_PERIODS), out = new JSONArray();
        int skip = Math.max(0, old.length() + 1 - MAX_PERIODS);
        for (int i = skip; i < old.length(); i++) out.put(old.opt(i));
        try {
            out.put(new JSONObject().put("k", kind).put("s", start).put("e", end));
        } catch (JSONException ignored) {
            // not reachable with longs
        }
        s.put(KEY_PERIODS, out);
    }

    /** Every known away period, ended and ongoing. */
    public static List<AwayWindow.Period> periods(Context ctx) {
        JsonStore s = JsonStore.of(ctx, MessageLog.STORE);
        List<AwayWindow.Period> out = new ArrayList<>();
        JSONArray a = s.array(KEY_PERIODS);
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(new AwayWindow.Period(o.optString("k"), o.optLong("s"), o.optLong("e")));
        }
        long off = s.number(KEY_SCREEN_OFF, 0);
        if (off > 0) out.add(new AwayWindow.Period(AwayWindow.SCREEN_OFF, off, 0));
        long dnd = s.number(KEY_DND, 0);
        if (dnd > 0) out.add(new AwayWindow.Period(AwayWindow.DND, dnd, 0));
        FocusState focus = FocusState.load(ctx);
        if (focus.on) out.add(new AwayWindow.Period(AwayWindow.FOCUS, focus.start, 0));
        addComms(ctx, out);
        try {
            FocusPlan plan = FocusScheduler.load(ctx);
            if (plan != null) out.add(new AwayWindow.Period(AwayWindow.FOCUS, plan.startMillis, 0));
        } catch (RuntimeException e) {
            Log.w(TAG, "Couldn't read the focus session", e);
        }
        return out;
    }

    /** The period "what did I miss" covers, or null for "today". */
    public static AwayWindow.Period window(Context ctx, String hint) {
        return AwayWindow.pick(periods(ctx), hint, System.currentTimeMillis());
    }

    /** Whether driving or busy mode (comms) is on right now, and since when (0 when off). */
    static long commsSince(Context ctx) {
        String[] st = commsState(ctx.getSharedPreferences(COMMS_PREFS, Context.MODE_PRIVATE).getString("mode_state", ""));
        return st == null ? 0 : parse(st[1]);
    }

    private static void addComms(Context ctx, List<AwayWindow.Period> out) {
        android.content.SharedPreferences p = ctx.getSharedPreferences(COMMS_PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        String[] on = commsState(p.getString("mode_state", ""));
        if (on != null) out.add(new AwayWindow.Period(kindOf(on[0]), parse(on[1]), 0));
        String[] last = commsState(p.getString("last_mode_state", ""));
        // The last ended mode keeps its planned end; it may have been switched off earlier.
        if (last != null) out.add(new AwayWindow.Period(kindOf(last[0]), parse(last[1]), Math.min(now, parse(last[2]))));
    }

    private static String kindOf(String mode) {
        return "driving".equals(mode) ? AwayWindow.DRIVING : AwayWindow.MEETING;
    }

    /** {mode, started, until} from ModeState's tab-separated lines, or null when no mode. */
    static String[] commsState(String encoded) {
        if (encoded == null || encoded.isEmpty()) return null;
        String mode = "", started = "0", until = "0";
        for (String line : encoded.split("\n")) {
            String[] f = line.split("\t", -1);
            if (f.length < 2) continue;
            if (f[0].equals("mode")) mode = f[1];
            else if (f[0].equals("started")) started = f[1];
            else if (f[0].equals("until")) until = f[1];
        }
        return mode.isEmpty() ? null : new String[]{mode, started, until};
    }

    private static long parse(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
