package com.example.voiceassistant.features.callanswer;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

/** Saved settings and the last answered call (store "callanswer"). */
public final class AnswerPrefs {
    private AnswerPrefs() {}

    static final String STORE = "callanswer";
    /**
     * New in batch 15 (D1). Older installs have no such key, so they read false: voice answering for unknown numbers is held
     * until the owner says "answer by voice when it's quiet" again. An older saved mode "smart" is not taken as that choice,
     * because {@link #save} always wrote the mode, so "smart" was also written when the owner never picked it.
     */
    static final String KEY_VOICE_OK = "voice_ok";

    private static JsonStore store(Context c) {
        return JsonStore.of(c, STORE);
    }

    public static AnswerConfig config(Context c) {
        JsonStore s = store(c);
        return new AnswerConfig(s.flag("on", false), AnswerWho.fromKey(s.string("who", "")), (int) s.number("delay", AnswerConfig.DEFAULT_DELAY),
                AnswerMode.fromKey(s.string("mode", "")), s.flag(KEY_VOICE_OK, false));
    }

    public static void save(Context c, AnswerConfig cfg) {
        JsonStore s = store(c);
        s.put("who", cfg.who.key);
        s.put("delay", (long) cfg.delaySec);
        s.put("on", cfg.enabled);
        s.put("mode", cfg.mode.key);
        s.put(KEY_VOICE_OK, cfg.voiceOk);
    }

    static void saveLast(Context c, long at, String who, String said, String note, String diagLine, boolean heard) {
        JsonStore s = store(c);
        s.put("last_at", at);
        s.put("last_who", who == null ? "" : who);
        s.put("last_said", said == null ? "" : said);
        s.put("last_note", note == null ? "" : note);
        s.put("last_diag", diagLine == null ? "" : diagLine);
        s.put("last_heard", heard);
        s.put("last_skip", "");
    }

    static void saveSkip(Context c, long at, String number, String reason) {
        JsonStore s = store(c);
        s.put("skip_at", at);
        s.put("last_skip", reason == null ? "" : reason);
    }

    static String lastSkip(Context c) {
        return store(c).string("last_skip", "");
    }

    static long lastAt(Context c) {
        return store(c).number("last_at", 0);
    }

    static String lastDiag(Context c) {
        return store(c).string("last_diag", "");
    }

    static String lastSaid(Context c) {
        return store(c).string("last_said", "");
    }

    static String lastNote(Context c) {
        return store(c).string("last_note", "");
    }

    static String lastWho(Context c) {
        return store(c).string("last_who", "");
    }

    static boolean lastHeard(Context c) {
        return store(c).flag("last_heard", false);
    }

    /** True once a call was heard through the muted mic: this phone lets Jarvis hear while the call is muted. */
    static boolean mutedCaptureWorks(Context c) {
        return store(c).flag("muted_capture_ok", false);
    }

    static void setMutedCaptureWorks(Context c) {
        store(c).put("muted_capture_ok", true);
    }

    static long skipAt(Context c) {
        return store(c).number("skip_at", 0);
    }
}
