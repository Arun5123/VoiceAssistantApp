package com.example.voiceassistant.features.callanswer;

/**
 * The answered-call script as a state machine: answer, speaker, volume, greeting, listen, closing, end, restore. Pure
 * apart from the {@link AnswerEnv} it is given. Stops at once when the caller hangs up, never runs past 60 seconds,
 * and always puts the audio and the mic back.
 */
public final class AnswerFlow {
    private AnswerFlow() {}

    public static final long HARD_MS = 60_000L;
    public static final long LISTEN_MS = 15_000L;
    static final long MIN_LISTEN_MS = 4_000L;
    /** Below this peak level the muted mic gave nothing at all. */
    static final int SILENT_RMS = 30;
    /** Kept free at the end for the closing line and hanging up. */
    static final long CLOSING_RESERVE_MS = 9_000L;

    public static final class Result {
        public boolean answered;
        public String said = "";
        public boolean heardSound;
        public boolean hungUp;
        /** The flow could not do a voice call (speaker not confirmed, or the muted mic heard nothing): text the caller. */
        public boolean smsFallback;
        public boolean heardWhileMuted;
        public int rms;
        public final AnswerDiag diag = new AnswerDiag();
    }

    /** What the route decision and the phone's learned abilities ask of the flow. */
    public static final class Options {
        /** The caller must not hear the owner or the room: mute at answer, open the mic only for Jarvis's own speech. */
        public boolean privateMode;
        /** Headset connected: the loudspeaker must be confirmed, else hang up and text. */
        public boolean requireSpeaker;
        /** A call was once heard through the muted mic on this phone, so silence now means a silent caller. */
        public boolean mutedCaptureKnownGood;
        /** Diagnostic notes known before answering (route, reason, noise), copied into the diagnostics line. */
        public final java.util.Map<String, String> notes = new java.util.LinkedHashMap<>();
    }

    public static Result run(AnswerEnv env, String ownerName, boolean ta) {
        return run(env, ownerName, ta, new Options());
    }

    public static Result run(AnswerEnv env, String ownerName, boolean ta, Options opts) {
        Result r = new Result();
        Options o = opts == null ? new Options() : opts;
        AnswerDiag d = r.diag;
        long start = env.now();
        for (java.util.Map.Entry<String, String> e : o.notes.entrySet()) d.note(e.getKey(), e.getValue());
        env.pauseMic();
        try {
            step(env, ownerName, ta, r, start, o);
        } catch (RuntimeException e) {
            d.note("error", e.getClass().getSimpleName());
            if (env.callActive()) d.set("ended", env.endCall());
        } finally {
            env.endPrivate();
            env.restoreAudio();
            env.resumeMic();
            d.setElapsedMs(env.now() - start);
            d.setHungUp(r.hungUp);
            env.log(d.line());
        }
        return r;
    }

    private static void step(AnswerEnv env, String ownerName, boolean ta, Result r, long start, Options o) {
        AnswerDiag d = r.diag;
        r.answered = env.accept();
        d.set("answered", r.answered);
        if (!r.answered) return;
        if (o.privateMode) d.note("muted", env.beginPrivate() ? "ok" : "fail");
        boolean speaker = env.speakerOn();
        d.set("speakerOn", speaker);
        if (!speaker && o.requireSpeaker) {
            d.note("speaker", "unconfirmed");
            r.smsFallback = true;
            d.note("smsFallback", "true");
            if (env.callActive()) d.set("ended", env.endCall());
            return;
        }
        d.set("volumeSet", env.raiseVolume());
        if (!env.callActive()) {
            r.hungUp = true;
            return;
        }

        String greeting = AnswerText.greeting(ownerName, ta);
        AnswerEnv.Spoke s = env.speak(greeting, false);
        boolean media = false;
        if (!s.started && !s.hungUp) {
            media = true;
            s = env.speak(greeting, true);
        }
        d.setTtsPath(media ? "media" : "comm");
        d.set("ttsStarted", s.started);
        d.set("ttsDone", s.done);
        if (s.hungUp || !env.callActive()) {
            r.hungUp = true;
            return;
        }

        long remaining = HARD_MS - (env.now() - start) - CLOSING_RESERVE_MS;
        if (remaining >= MIN_LISTEN_MS) {
            AnswerEnv.Heard h = env.listen(Math.min(LISTEN_MS, remaining));
            String text = AnswerText.clean(h.text);
            boolean echo = !text.isEmpty() && AnswerText.looksLikeEcho(text, greeting);
            if (echo) {
                text = "";
                d.setEchoOnly(true);
            }
            r.said = text;
            r.heardSound = !echo && (h.heardSound || !text.isEmpty());
            d.set("micHeard", r.heardSound);
            if (o.privateMode) {
                r.heardWhileMuted = h.heardSound || !text.isEmpty();
                r.rms = h.rms;
                d.note("micHeardWhileMuted", String.valueOf(r.heardWhileMuted));
                d.note("rms", String.valueOf(h.rms));
                if (!r.heardWhileMuted && h.rms <= SILENT_RMS && !o.mutedCaptureKnownGood && !echo) {
                    r.smsFallback = true;
                    d.note("smsFallback", "true");
                }
            }
            d.setTextLen(text.length());
            if (!h.recognizerOk) d.note("recognizer", "failed");
            if (h.hungUp) {
                r.hungUp = true;
                return;
            }
        } else {
            d.setTimedOut(true);
        }

        if (env.now() - start < HARD_MS - 3_000L) {
            String closing = r.smsFallback ? AnswerText.closingSms(ownerName, ta)
                    : r.said.isEmpty() ? AnswerText.closingNothing(ownerName, ta) : AnswerText.closingHeard(ownerName, ta);
            AnswerEnv.Spoke c = env.speak(closing, media);
            if (c.hungUp) {
                r.hungUp = true;
                return;
            }
        } else {
            d.setTimedOut(true);
        }
        if (env.callActive()) {
            d.set("ended", env.endCall());
        } else {
            r.hungUp = true;
        }
    }
}
