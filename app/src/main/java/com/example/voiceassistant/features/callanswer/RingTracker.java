package com.example.voiceassistant.features.callanswer;

/**
 * Tracks one ringing episode so the answer timer fires once, for the right call, and never after the owner answered.
 * Android sends the ringing broadcast twice (the second one carries the number): the second one only updates the
 * number. Not thread-safe by itself; callers use it from the main thread.
 */
public final class RingTracker {
    private int generation;
    private boolean ringing;
    private String number = "";
    private long since;

    /**
     * The phone started (or kept) ringing. Returns the generation to schedule the timer for, or -1 when this
     * episode already has a timer.
     */
    public int onRinging(String num, long now) {
        if (num != null && !num.trim().isEmpty()) number = num.trim();
        if (ringing) return -1;
        ringing = true;
        since = now;
        generation++;
        return generation;
    }

    /** Offhook (someone answered, even us) or idle (the call ended): the timer for this episode is void. */
    public void onNotRinging() {
        if (!ringing) return;
        ringing = false;
        number = "";
    }

    /** Whether the timer scheduled for {@code gen} may still act. */
    public boolean valid(int gen) {
        return ringing && gen == generation;
    }

    public String number() {
        return number;
    }

    public long since() {
        return since;
    }

    public boolean isRinging() {
        return ringing;
    }
}
