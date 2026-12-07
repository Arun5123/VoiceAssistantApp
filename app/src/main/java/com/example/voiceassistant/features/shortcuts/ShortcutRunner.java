package com.example.voiceassistant.features.shortcuts;

import android.util.Log;

import com.example.voiceassistant.features.MainThread;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;
import com.example.voiceassistant.utils.SpeechProcessor;

/**
 * Runs a shortcut's steps one after another through the normal command pipeline
 * ({@link VoiceAssistantService#submitText}, the same entry point typed and debug commands use), so
 * every step keeps its own checks: a step that would send or call still asks "yes?" and the next
 * step waits until that is answered. Main thread only.
 */
final class ShortcutRunner {
    private ShortcutRunner() {}

    private static final String TAG = "ShortcutRunner";
    static final long FIRST_CHECK_MS = 900;
    static final long POLL_MS = 500;
    /** A step that is still busy or unanswered after this long stops the shortcut. */
    static final long STEP_TIMEOUT_MS = 120_000;

    enum Decision { WAIT, NEXT, ABORT }

    private static int generation;
    private static boolean active;

    static boolean isRunning() {
        return active;
    }

    /** "Stop the shortcut": the steps not yet started are dropped. */
    static void stop() {
        generation++;
        active = false;
    }

    static void start(Conversation c, Shortcuts.Shortcut sc) {
        int run = ++generation;
        active = true;
        c.progress(c.t("சரி, " + sc.trigger + " செய்கிறேன்.", "Okay, running your " + sc.trigger + " shortcut."),
                () -> MainThread.get().postDelayed(() -> step(c, sc, 0, run), 300));
    }

    private static void step(Conversation c, Shortcuts.Shortcut sc, int i, int run) {
        if (run != generation) return;
        if (i >= sc.steps.size()) {
            active = false;
            return;
        }
        String s = sc.steps.get(i);
        if (Shortcuts.isTrigger(s)) { // a shortcut inside a shortcut could loop forever
            step(c, sc, i + 1, run);
            return;
        }
        Log.i(TAG, sc.trigger + " step " + (i + 1) + ": " + s);
        if (!VoiceAssistantService.submitText(s)) {
            if (c instanceof SpeechProcessor) {
                ((SpeechProcessor) c).processCommand(s);
            } else {
                active = false;
                return;
            }
        }
        long started = System.currentTimeMillis();
        MainThread.get().postDelayed(() -> await(c, sc, i, run, started), FIRST_CHECK_MS);
    }

    private static void await(Conversation c, Shortcuts.Shortcut sc, int i, int run, long started) {
        if (run != generation) return;
        boolean pending = c instanceof SpeechProcessor && ((SpeechProcessor) c).hasPendingQuestion();
        switch (decide(VoiceAssistantService.getState(), pending, System.currentTimeMillis() - started)) {
            case WAIT:
                MainThread.get().postDelayed(() -> await(c, sc, i, run, started), POLL_MS);
                break;
            case NEXT:
                step(c, sc, i + 1, run);
                break;
            default:
                Log.i(TAG, sc.trigger + " stopped at step " + (i + 1));
                active = false;
        }
    }

    /**
     * Whether the step is finished: still talking or working (BUSY) or waiting for the user's
     * answer means wait; a question left unanswered when the conversation closed, the assistant
     * being paused, or a step stuck for two minutes stops the rest.
     */
    static Decision decide(VoiceAssistantService.State state, boolean pendingQuestion, long elapsedMs) {
        if (state == VoiceAssistantService.State.STOPPED || state == VoiceAssistantService.State.PAUSED) return Decision.ABORT;
        if (elapsedMs > STEP_TIMEOUT_MS) return Decision.ABORT;
        if (state == VoiceAssistantService.State.BUSY) return Decision.WAIT;
        if (pendingQuestion) {
            return state == VoiceAssistantService.State.LISTENING ? Decision.WAIT : Decision.ABORT;
        }
        return Decision.NEXT;
    }
}
