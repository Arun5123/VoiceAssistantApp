package com.example.voiceassistant.features.listenviz;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one place that knows whether Jarvis is listening. VoiceAssistantService feeds it with one-line hooks
 * ({@code ListenState.set(ListenState.S.LISTENING)}); views, the bubble, the notification and the widget read it.
 * Never throws; safe from any thread (listeners are called on the main thread).
 */
public final class ListenState {

    public enum S { IDLE, WAKE_WORD_STANDBY, LISTENING, THINKING, SPEAKING, PAUSED, ERROR }

    public interface Listener {
        /** Main thread. {@code level} is 0..1 and only non-zero while LISTENING. */
        void onListenState(S state, float level);
    }

    private static final ListenMachine MACHINE = new ListenMachine(System::currentTimeMillis);
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile Handler main;

    private ListenState() {}

    public static void set(S next) {
        try {
            S before = MACHINE.state();
            if (MACHINE.set(next)) publish(before);
        } catch (RuntimeException ignored) {
        }
    }

    /** Hook for the service's own State enum name: STOPPED, PAUSED, IDLE, WAKE, LISTENING, BUSY. */
    public static void onService(String serviceState) {
        set(fromService(serviceState));
    }

    static S fromService(String name) {
        if (name == null) return S.IDLE;
        switch (name) {
            case "WAKE": return S.WAKE_WORD_STANDBY;
            case "LISTENING": return S.LISTENING;
            case "BUSY": return S.THINKING;
            case "PAUSED": return S.PAUSED;
            default: return S.IDLE; // STOPPED, IDLE
        }
    }

    /** Mic held off from outside (PayGuard stepping aside, a phone call). */
    public static void setPaused(boolean on) {
        try {
            S before = MACHINE.state();
            if (MACHINE.setPaused(on)) publish(before);
        } catch (RuntimeException ignored) {
        }
    }

    /** SpeechRecognizer.onError code: only real mic faults change the display. */
    public static void recogError(int code) {
        try {
            S before = MACHINE.state();
            if (MACHINE.recogError(code)) publish(before);
        } catch (RuntimeException ignored) {
        }
    }

    /** SpeechRecognizer.onRmsChanged. Cheap: no allocation when nobody is watching. */
    public static void rms(float db) {
        try {
            float level = MACHINE.rms(db);
            if (!LISTENERS.isEmpty()) post(MACHINE.state(), level);
        } catch (RuntimeException ignored) {
        }
    }

    public static S state() {
        return MACHINE.state();
    }

    public static float level() {
        return MACHINE.level();
    }

    public static String errorText() {
        return MACHINE.errorText();
    }

    public static void addListener(Listener l) {
        if (l != null && !LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static void removeListener(Listener l) {
        LISTENERS.remove(l);
    }

    private static void publish(S before) {
        S now = MACHINE.state();
        post(now, MACHINE.level());
        if (ListenLabels.widgetRelevant(before, now)) {
            WidgetHook h = widgetHook;
            if (h != null) h.changed(now);
        }
    }

    private static void post(S s, float level) {
        try {
            Handler h = main;
            if (h == null) h = main = new Handler(Looper.getMainLooper());
            h.post(() -> {
                for (Listener l : LISTENERS) l.onListenState(s, level);
            });
        } catch (RuntimeException ignored) {
        }
    }

    /** Set once at app start by wiring code to refresh the widget / notification on a resting-state change. */
    public interface WidgetHook {
        void changed(S now);
    }

    private static volatile WidgetHook widgetHook;

    public static void setWidgetHook(WidgetHook h) {
        widgetHook = h;
    }
}
