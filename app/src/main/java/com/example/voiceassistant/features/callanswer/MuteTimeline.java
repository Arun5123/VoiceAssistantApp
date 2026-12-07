package com.example.voiceassistant.features.callanswer;

import java.util.ArrayList;
import java.util.List;

/**
 * "Private" call handling: the caller must not hear the owner or the room. The call's microphone is muted from the moment Jarvis
 * answers and is open only while Jarvis's own greeting or closing is being spoken (loudspeaker to mic to caller), then the owner's
 * original mute state is put back on every exit path. Pure apart from the {@link Control} it is given; never throws.
 */
public final class MuteTimeline {
    public interface Control {
        boolean isMuted();

        void setMuted(boolean muted);
    }

    public interface Pad {
        void pause(long ms);
    }

    public static final long PAD_MS = 150L;

    private final Control control;
    private final Pad pad;
    private final long padMs;
    private boolean active;
    private boolean original;
    private boolean speaking;
    private final List<String> log = new ArrayList<>();

    public MuteTimeline(Control control, Pad pad, long padMs) {
        this.control = control;
        this.pad = pad;
        this.padMs = padMs;
    }

    /** Remembers the owner's own state, then mutes. Returns whether the mic really reads as muted afterwards. */
    public synchronized boolean begin() {
        if (active) return true;
        try {
            original = control.isMuted();
            active = true;
            control.setMuted(true);
            log.add("begin(original=" + original + ")");
            return control.isMuted();
        } catch (RuntimeException e) {
            log.add("begin failed");
            return false;
        }
    }

    /** The greeting or closing starts: open the mic for it. */
    public synchronized void speakStart() {
        if (!active) return;
        speaking = true;
        try {
            control.setMuted(false);
            log.add("unmute");
        } catch (RuntimeException e) {
            log.add("unmute failed");
        }
    }

    /** The speech is done: a short tail so the last syllable is not clipped, then mute again. */
    public synchronized void speakEnd() {
        if (!active || !speaking) return;
        speaking = false;
        try {
            if (pad != null && padMs > 0) pad.pause(padMs);
            control.setMuted(true);
            log.add("mute");
        } catch (RuntimeException e) {
            log.add("mute failed");
        }
    }

    /** Puts the owner's original state back. Safe to call any number of times, from any exit path. */
    public synchronized void restore() {
        if (!active) return;
        active = false;
        speaking = false;
        try {
            control.setMuted(original);
            log.add("restore(" + original + ")");
        } catch (RuntimeException e) {
            log.add("restore failed");
        }
    }

    public synchronized boolean active() {
        return active;
    }

    public synchronized List<String> log() {
        return new ArrayList<>(log);
    }
}
