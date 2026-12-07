package com.example.voiceassistant.features.devkit;

import android.content.Context;

import com.example.voiceassistant.features.api.JsonStore;

import java.util.List;

/** What the developer features remember on the phone (JsonStore "devkit", part of the app's backup). */
public final class DevStore {
    private DevStore() {}

    static final String STORE = "devkit";
    private static final String KEY_LOG = "worklog", KEY_TASKS = "tasks", KEY_EVENTS = "events", KEY_NEXT_ID = "next_id",
            KEY_MORNING_ON = "morning_on", KEY_MORNING_NEXT = "morning_next",
            KEY_BREAKS_ON = "breaks_on", KEY_BREAKS_MIN = "breaks_min", KEY_BREAKS_NEXT = "breaks_next", KEY_BREAKS_IDX = "breaks_idx",
            KEY_ONCALL_FROM = "oncall_from", KEY_ONCALL_TO = "oncall_to", KEY_ONCALL_START_DONE = "oncall_start_done", KEY_ONCALL_END_DONE = "oncall_end_done";

    private static JsonStore store(Context c) {
        return JsonStore.of(c, STORE);
    }

    public static synchronized long nextId(Context c) {
        long id = store(c).number(KEY_NEXT_ID, 1);
        store(c).put(KEY_NEXT_ID, id + 1);
        return id;
    }

    // ------------------------------------------------------------------ work log

    public static synchronized List<WorkLog.Entry> log(Context c) {
        return WorkLog.decode(store(c).string(KEY_LOG, ""));
    }

    public static synchronized void setLog(Context c, List<WorkLog.Entry> entries) {
        // a year of entries is plenty; keeps the preference small
        int from = Math.max(0, entries.size() - 2000);
        store(c).put(KEY_LOG, WorkLog.encode(entries.subList(from, entries.size())));
    }

    // ------------------------------------------------------------------ tasks and blockers

    public static synchronized List<Tasks.Task> tasks(Context c) {
        return Tasks.decode(store(c).string(KEY_TASKS, ""));
    }

    public static synchronized void setTasks(Context c, List<Tasks.Task> tasks) {
        store(c).put(KEY_TASKS, Tasks.encode(tasks));
    }

    // ------------------------------------------------------------------ events

    public static synchronized List<DevEvents.Event> events(Context c) {
        return DevEvents.decode(store(c).string(KEY_EVENTS, ""));
    }

    public static synchronized void setEvents(Context c, List<DevEvents.Event> events) {
        store(c).put(KEY_EVENTS, DevEvents.encode(events));
    }

    // ------------------------------------------------------------------ morning task note

    public static boolean morningOn(Context c) {
        return store(c).flag(KEY_MORNING_ON, true);
    }

    public static void setMorningOn(Context c, boolean on) {
        store(c).put(KEY_MORNING_ON, on);
    }

    public static long morningNext(Context c) {
        return store(c).number(KEY_MORNING_NEXT, 0);
    }

    public static void setMorningNext(Context c, long at) {
        store(c).put(KEY_MORNING_NEXT, at);
    }

    // ------------------------------------------------------------------ break reminders

    public static boolean breaksOn(Context c) {
        return store(c).flag(KEY_BREAKS_ON, false);
    }

    public static int breaksMinutes(Context c) {
        return (int) store(c).number(KEY_BREAKS_MIN, 50);
    }

    public static long breaksNext(Context c) {
        return store(c).number(KEY_BREAKS_NEXT, 0);
    }

    public static int breaksIndex(Context c) {
        return (int) store(c).number(KEY_BREAKS_IDX, 0);
    }

    public static void setBreaks(Context c, boolean on, int minutes, long next, int index) {
        JsonStore s = store(c);
        s.put(KEY_BREAKS_ON, on);
        s.put(KEY_BREAKS_MIN, (long) minutes);
        s.put(KEY_BREAKS_NEXT, next);
        s.put(KEY_BREAKS_IDX, (long) index);
    }

    // ------------------------------------------------------------------ on call (epoch days; -1 for none)

    public static long onCallFrom(Context c) {
        return store(c).number(KEY_ONCALL_FROM, -1);
    }

    public static long onCallTo(Context c) {
        return store(c).number(KEY_ONCALL_TO, -1);
    }

    public static void setOnCall(Context c, long from, long to) {
        JsonStore s = store(c);
        s.put(KEY_ONCALL_FROM, from);
        s.put(KEY_ONCALL_TO, to);
        s.put(KEY_ONCALL_START_DONE, -1L);
        s.put(KEY_ONCALL_END_DONE, -1L);
    }

    public static long onCallStartDone(Context c) {
        return store(c).number(KEY_ONCALL_START_DONE, -1);
    }

    public static long onCallEndDone(Context c) {
        return store(c).number(KEY_ONCALL_END_DONE, -1);
    }

    public static void setOnCallDone(Context c, long startDone, long endDone) {
        store(c).put(KEY_ONCALL_START_DONE, startDone);
        store(c).put(KEY_ONCALL_END_DONE, endDone);
    }
}
