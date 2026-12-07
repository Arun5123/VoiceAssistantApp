package com.example.voiceassistant.features.listenviz;

import com.example.voiceassistant.features.listenviz.ListenState.S;

/**
 * Pure state machine behind {@link ListenState}: no Android, clock injected. Timeouts are applied lazily when the
 * state is read (no timers, nothing runs while the screen is off).
 */
public final class ListenMachine {


    public interface Clock {
        long now();
    }

    /** A state that is not refreshed for this long is stale and falls back to the resting state. */
    public static final long LISTEN_STALE_MS = 25_000L;
    public static final long THINK_STALE_MS = 60_000L;
    public static final long SPEAK_STALE_MS = 180_000L;
    public static final long ERROR_SHOW_MS = 6_000L;

    private final Clock clock;
    private S state = S.IDLE;
    private S resting = S.IDLE;
    private long since;
    private long touched;
    private float level;
    private boolean paused;
    private String errorText = "";

    public ListenMachine(Clock clock) {
        this.clock = clock;
        this.since = clock.now();
        this.touched = since;
    }

    /** The resting state is what we fall back to when a busy state goes stale or an error clears. */
    public synchronized boolean set(S next) {
        if (next == null) return false;
        long now = clock.now();
        settle(now);
        if (next == S.IDLE || next == S.WAKE_WORD_STANDBY) resting = next;
        if (next == S.PAUSED) paused = true;
        if (next == state) {
            touched = now;
            return false;
        }
        if (next != S.ERROR) errorText = "";
        if (next != S.LISTENING) level = 0f;
        state = next;
        since = now;
        touched = now;
        return true;
    }

    /** Mic held off from outside (PayGuard, a call): shows PAUSED until cleared, whatever else is reported. */
    public synchronized boolean setPaused(boolean on) {
        settle(clock.now());
        if (paused == on) return false;
        paused = on;
        return true;
    }

    /** A recogniser error code. Normal "heard nothing" codes are ignored; mic/permission faults show ERROR. */
    public synchronized boolean recogError(int code) {
        String text = errorLabel(code);
        if (text == null) return false;
        errorText = text;
        long now = clock.now();
        state = S.ERROR;
        since = now;
        touched = now;
        level = 0f;
        return true;
    }

    /** Mic level in dB (SpeechRecognizer onRmsChanged); only counts while LISTENING. Returns the new 0..1 level. */
    public synchronized float rms(float db) {
        long now = clock.now();
        settle(now);
        if (state != S.LISTENING) return 0f;
        level = Pulse.smooth(level, Pulse.fromDb(db));
        touched = now;
        return level;
    }

    public synchronized S state() {
        settle(clock.now());
        return paused ? S.PAUSED : state;
    }

    public synchronized float level() {
        settle(clock.now());
        return state == S.LISTENING && !paused ? level : 0f;
    }

    public synchronized long since() {
        return since;
    }

    public synchronized String errorText() {
        settle(clock.now());
        return state == S.ERROR ? errorText : "";
    }

    private void settle(long now) {
        long age = now - touched;
        boolean stale = (state == S.LISTENING && age > LISTEN_STALE_MS)
                || (state == S.THINKING && age > THINK_STALE_MS)
                || (state == S.SPEAKING && age > SPEAK_STALE_MS)
                || (state == S.ERROR && now - since > ERROR_SHOW_MS);
        if (stale) {
            state = resting;
            since = now;
            touched = now;
            level = 0f;
            errorText = "";
        }
    }

    /** Label for a SpeechRecognizer error, or null when it just means "nothing heard". */
    static String errorLabel(int code) {
        switch (code) {
            case 3: return "Microphone problem";      // ERROR_AUDIO
            case 9: return "Microphone permission off"; // ERROR_INSUFFICIENT_PERMISSIONS
            case 12:
            case 13: return "Speech language not available";
            default: return null; // timeout, no match, busy, client, network: normal churn
        }
    }
}
