package com.example.voiceassistant.features.timetools;

/**
 * Stopwatch state as plain numbers so it can be saved in SharedPreferences and survive the
 * assistant being restarted. Uses wall-clock millis because it must survive a reboot too.
 */
public final class StopwatchState {
    /** When the current running stretch began, or 0 when not running. */
    public final long runningSince;
    /** Time banked from earlier stretches (before pauses). */
    public final long bankedMillis;
    /** Whether a stopwatch exists at all (running or paused). */
    public final boolean active;

    public StopwatchState(long runningSince, long bankedMillis, boolean active) {
        this.runningSince = runningSince;
        this.bankedMillis = bankedMillis;
        this.active = active;
    }

    public static StopwatchState idle() {
        return new StopwatchState(0, 0, false);
    }

    public boolean running() {
        return active && runningSince > 0;
    }

    public boolean paused() {
        return active && runningSince == 0;
    }

    public long elapsed(long now) {
        if (!active) return 0;
        return bankedMillis + (runningSince > 0 ? Math.max(0, now - runningSince) : 0);
    }

    public StopwatchState start(long now) {
        return new StopwatchState(now, 0, true);
    }

    public StopwatchState pause(long now) {
        if (!running()) return this;
        return new StopwatchState(0, elapsed(now), true);
    }

    public StopwatchState resume(long now) {
        if (!paused()) return this;
        return new StopwatchState(now, bankedMillis, true);
    }

    /** Stopping returns to idle; the caller reads {@link #elapsed} first. */
    public StopwatchState stop() {
        return idle();
    }

    public enum Action { START, STOP, PAUSE, RESUME, RESET, STATUS }

    /**
     * Classifies a stopwatch command. "how long has it been" alone counts as STATUS only when
     * {@code stopwatchActive}, so the phrase stays free for other features otherwise.
     */
    public static Action parse(String command, boolean stopwatchActive) {
        if (command == null) return null;
        String c = command.toLowerCase().replace("stop watch", "stopwatch").trim();
        boolean named = c.matches(".*\\bstopwatch(?:es)?\\b.*");
        if (named) {
            // "open the stopwatch app" is for the open-app command (the phone's Clock app).
            if (c.matches(".*\\b(?:open|launch|app)\\b.*")) return null;
            // General questions ("what is a stopwatch", "who invented the stopwatch") go to web answers.
            if (c.matches("(?:what is|what's|whats|what are|who|why|how does|how do|how to|meaning|define|history)\\b.*")
                    && !c.matches(".*\\b(?:my|the) stopwatch (?:at|say|show|reading)\\b.*")
                    && !c.matches(".*\\b(?:time|how long|elapsed|status)\\b.*")) {
                return null;
            }
            if (c.matches(".*\\b(?:reset|restart|start over|start again|clear)\\b.*")) return Action.RESET;
            if (c.matches(".*\\b(?:pause|hold)\\b.*")) return Action.PAUSE;
            if (c.matches(".*\\b(?:resume|continue|unpause)\\b.*")) return Action.RESUME;
            if (c.matches(".*\\b(?:stop|end|finish|halt|turn off|switch off|cancel)\\b.*")) return Action.STOP;
            if (c.matches(".*\\b(?:start|begin|set|run|launch|open|turn on|switch on|new)\\b.*")) return Action.START;
            if (c.matches(".*\\b(?:how long|how much|time|status|check|read|elapsed|show|tell|what)\\b.*")) {
                return Action.STATUS;
            }
            return c.matches("(?:the |a )?stopwatch") ? Action.STATUS : null;
        }
        if (!stopwatchActive) return null;
        if (c.matches("(?:how long has it been|how long has it been running|how much time has passed|"
                + "how much time has gone|how much time is gone|how long since i started|how long since we started|"
                + "how long have i been going|how long have i been|how long is it running|elapsed time|"
                + "time elapsed|how much time elapsed)(?: now| so far| sir| jarvis)?")) {
            return Action.STATUS;
        }
        return null;
    }
}
