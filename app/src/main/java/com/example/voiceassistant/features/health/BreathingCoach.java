package com.example.voiceassistant.features.health;

import android.os.Handler;
import android.os.Looper;

import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.Conversation;

import java.util.List;

/**
 * Speaks the 4-7-8 breathing session step by step with timed silences. Each step closes the turn
 * (so the microphone isn't listening to the user breathe); if the user wakes the assistant during
 * a pause, the session stops quietly.
 */
final class BreathingCoach {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int session;

    private BreathingCoach() {}

    static void start(Conversation c) {
        int id = ++session;
        List<HealthText.Step> steps = HealthText.breathing(c.tamil());
        speak(c, steps, 0, id);
    }

    private static void speak(Conversation c, List<HealthText.Step> steps, int index, int id) {
        HealthText.Step step = steps.get(index);
        boolean last = index == steps.size() - 1;
        if (last) {
            c.say(step.text, false, null);
            return;
        }
        c.say(step.text, false, () -> MAIN.postDelayed(() -> {
            if (id != session || userTookOver()) return;
            speak(c, steps, index + 1, id);
        }, step.pauseMs));
    }

    /** The user started another conversation during a pause. */
    private static boolean userTookOver() {
        VoiceAssistantService.State s = VoiceAssistantService.getState();
        return VoiceAssistantService.isRunning()
                && (s == VoiceAssistantService.State.LISTENING || s == VoiceAssistantService.State.BUSY);
    }
}
