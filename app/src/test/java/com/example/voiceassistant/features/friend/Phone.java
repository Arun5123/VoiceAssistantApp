package com.example.voiceassistant.features.friend;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.voiceassistant.assist.FakeConversation;
import com.example.voiceassistant.features.FeatureRegistry;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

/**
 * A pure-JVM stand-in for the phone: an in-memory Context (no Robolectric) and a scripted user who is routed like
 * SpeechProcessor does it: the pending question first, then the early features, then the normal ones.
 */
public final class Phone {
    /** Context without the stub constructor (which throws): allocated with Unsafe, prefs kept in memory. */
    public static class MemContext extends android.content.ContextWrapper {
        MemContext() { super(null); }
        final Map<String, MemPrefs> prefs = new HashMap<>();

        @Override public Context getApplicationContext() { return this; }

        @Override
        public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
            return prefs.computeIfAbsent(name, k -> new MemPrefs());
        }
    }

    static final class MemPrefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String k, String d) { Object v = map.get(k); return v instanceof String ? (String) v : d; }
        @Override public Set<String> getStringSet(String k, Set<String> d) { Object v = map.get(k); return v instanceof Set ? (Set<String>) v : d; }
        @Override public int getInt(String k, int d) { Object v = map.get(k); return v instanceof Integer ? (Integer) v : d; }
        @Override public long getLong(String k, long d) { Object v = map.get(k); return v instanceof Long ? (Long) v : d; }
        @Override public float getFloat(String k, float d) { Object v = map.get(k); return v instanceof Float ? (Float) v : d; }
        @Override public boolean getBoolean(String k, boolean d) { Object v = map.get(k); return v instanceof Boolean ? (Boolean) v : d; }
        @Override public boolean contains(String k) { return map.containsKey(k); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }

        @Override
        public Editor edit() {
            return new Editor() {
                final Map<String, Object> pending = new HashMap<>();
                boolean clear;

                @Override public Editor putString(String k, String v) { pending.put(k, v); return this; }
                @Override public Editor putStringSet(String k, Set<String> v) { pending.put(k, v); return this; }
                @Override public Editor putInt(String k, int v) { pending.put(k, v); return this; }
                @Override public Editor putLong(String k, long v) { pending.put(k, v); return this; }
                @Override public Editor putFloat(String k, float v) { pending.put(k, v); return this; }
                @Override public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
                @Override public Editor remove(String k) { pending.put(k, null); return this; }
                @Override public Editor clear() { clear = true; return this; }
                @Override public boolean commit() { apply(); return true; }

                @Override
                public void apply() {
                    if (clear) map.clear();
                    for (Map.Entry<String, Object> e : pending.entrySet()) {
                        if (e.getValue() == null) map.remove(e.getKey()); else map.put(e.getKey(), e.getValue());
                    }
                }
            };
        }
    }

    public final MemContext ctx;
    public final FakeConversation conv;
    /** Sentences that no pending question took and no feature claimed (the real app would answer them itself). */
    public final java.util.List<String> unclaimed = new java.util.ArrayList<>();

    public Phone() {
        try {
            // By reflection: sun.misc is not on the Android compile classpath of the Gradle test build.
            Class<?> unsafe = Class.forName("sun.misc.Unsafe");
            Field f = unsafe.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            ctx = (MemContext) unsafe.getMethod("allocateInstance", Class.class).invoke(f.get(null), MemContext.class);
            java.lang.reflect.Field prefs = MemContext.class.getDeclaredField("prefs");
            prefs.setAccessible(true);
            prefs.set(ctx, new HashMap<String, MemPrefs>());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        conv = new FakeConversation(ctx);
    }

    /** The user says it; returns Jarvis's last line after everything has settled. */
    public String say(String text) {
        drain();
        String r = sayNoWait(text);
        drain();
        return conv.last();
    }

    /** The same, without waiting for the chat's background work (to say something while it is still thinking). */
    public String sayNoWait(String text) {
        String normalized = text.toLowerCase(java.util.Locale.ROOT).replaceAll("[.!?]+$", "").trim();
        boolean handled = conv.user(normalized);
        if (!handled) {
            int before = conv.said.size();
            boolean ok = FeatureRegistry.dispatch(conv, normalized, true) || FeatureRegistry.dispatch(conv, normalized, false);
            if (!ok && conv.said.size() == before) unclaimed.add(text);
        }
        return conv.last();
    }

    /** Waits for the friend feature's background work (the chat's replies). */
    public static void drain() {
        try {
            Future<?> f = FriendNudges.WORK.submit(() -> { });
            f.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
