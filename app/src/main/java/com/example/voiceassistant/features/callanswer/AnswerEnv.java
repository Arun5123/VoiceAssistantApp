package com.example.voiceassistant.features.callanswer;

/**
 * The phone, behind small blocking calls, so {@link AnswerFlow} runs in plain JVM tests. Every method must return
 * (never throw) and run on the flow's own background thread.
 */
public interface AnswerEnv {
    final class Spoke {
        public final boolean started;
        public final boolean done;
        public final boolean hungUp;

        public Spoke(boolean started, boolean done, boolean hungUp) {
            this.started = started;
            this.done = done;
            this.hungUp = hungUp;
        }
    }

    final class Heard {
        /** What the recogniser understood, "" when nothing. */
        public final String text;
        /** Sound reached the mic (words understood, or the recogniser said "no match", or the fallback saw loud audio). */
        public final boolean heardSound;
        public final boolean recognizerOk;
        public final boolean hungUp;
        /** Loudest mic level seen while listening (0..32767), 0 when not measured. */
        public final int rms;

        public Heard(String text, boolean heardSound, boolean recognizerOk, boolean hungUp) {
            this(text, heardSound, recognizerOk, hungUp, 0);
        }

        public Heard(String text, boolean heardSound, boolean recognizerOk, boolean hungUp, int rms) {
            this.rms = rms;
            this.text = text == null ? "" : text;
            this.heardSound = heardSound;
            this.recognizerOk = recognizerOk;
            this.hungUp = hungUp;
        }
    }

    long now();

    /** Answers the ringing call and waits (a few seconds) until the phone really is in the call. */
    boolean accept();

    /** The call is still connected. */
    boolean callActive();

    /** Turns the loudspeaker on and checks that it took. */
    boolean speakerOn();

    /** Raises the call volume to about 90 percent and checks. */
    boolean raiseVolume();

    /** Speaks and waits until finished or the caller hangs up. {@code mediaUsage}: the fallback audio route. */
    Spoke speak(String text, boolean mediaUsage);

    /** Listens to the caller for at most {@code maxMs} (ends early after about 2 s of silence). */
    Heard listen(long maxMs);

    boolean endCall();

    /** Puts speaker, volume and audio mode back. */
    void restoreAudio();

    void pauseMic();

    void resumeMic();

    void log(String line);

    /** Private handling: mutes the call's microphone (the caller must not hear the owner or the room). False when it could not be confirmed. */
    default boolean beginPrivate() {
        return true;
    }

    /** Puts the owner's original mute state back. Called on every exit path. */
    default void endPrivate() {}
}
