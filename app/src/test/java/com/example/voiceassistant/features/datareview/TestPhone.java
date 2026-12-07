package com.example.voiceassistant.features.datareview;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** A pure-JVM Context for the data-review tests: preferences in memory, a temp files folder (the money book). */
public final class TestPhone {
    private TestPhone() {}

    public static class Ctx extends android.content.ContextWrapper {
        Ctx() { super(null); }
        Map<String, Prefs> prefs;
        File files;

        @Override public Context getApplicationContext() { return this; }
        @Override public File getFilesDir() { return files; }

        @Override
        public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
            return prefs.computeIfAbsent(name, k -> new Prefs());
        }

        public boolean hasPrefsFile(String name) {
            return prefs.containsKey(name);
        }
    }

    static final class Prefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return new HashMap<>(map); }
        @Override public String getString(String k, String d) { Object v = map.get(k); return v instanceof String ? (String) v : d; }
        @SuppressWarnings("unchecked")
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

    /** A fresh phone (allocated without the stub constructor, which throws on the JVM). */
    public static Ctx fresh() {
        try {
            Class<?> unsafe = Class.forName("sun.misc.Unsafe");
            Field f = unsafe.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            Ctx ctx = (Ctx) unsafe.getMethod("allocateInstance", Class.class).invoke(f.get(null), Ctx.class);
            ctx.prefs = new HashMap<>();
            ctx.files = Files.createTempDirectory("jarvis-datareview").toFile();
            ctx.files.deleteOnExit();
            return ctx;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** True when real org.json is on the classpath (the Android stub throws); JSON-backed stores are tested only then. */
    public static boolean jsonWorks() {
        try {
            return new org.json.JSONObject().put("a", 1).optInt("a") == 1;
        } catch (Throwable t) {
            return false;
        }
    }
}
