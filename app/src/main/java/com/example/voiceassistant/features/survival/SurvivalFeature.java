package com.example.voiceassistant.features.survival;

import android.content.Context;

import com.example.voiceassistant.features.Feature;
import com.example.voiceassistant.services.VoiceAssistantService;
import com.example.voiceassistant.utils.ConfigManager;
import com.example.voiceassistant.utils.Conversation;

import java.time.ZoneId;

/**
 * "Are you listening", "Jarvis health check" and "why did you stop": honest answers about whether the
 * wake-word service is alive, and what Android last did to it.
 */
public class SurvivalFeature implements Feature {
    @Override
    public String id() {
        return "survival";
    }

    @Override
    public boolean matches(String command) {
        return SurvivalCommand.parse(command) != null;
    }

    /** "Why did you stop" and "are you listening" would otherwise reach the chat and the built-in small talk. */
    @Override
    public boolean overridesBuiltIns() {
        return true;
    }

    @Override
    public void handle(Conversation c, String command) {
        SurvivalCommand.Kind kind = SurvivalCommand.parse(command);
        Context ctx = c.context().getApplicationContext();
        boolean tamil = c.tamil();
        ZoneId zone = ZoneId.systemDefault();
        long now = System.currentTimeMillis();
        if (kind == SurvivalCommand.Kind.LISTENING) {
            c.reply(SurvivalLogic.listeningAnswer(Survival.tile(ctx), ConfigManager.getWakeWord(ctx), tamil));
        } else if (kind == SurvivalCommand.Kind.WHY_MAYBE) {
            c.reply(SurvivalLogic.whyMaybe(Survival.store(ctx).readRing(), now, VoiceAssistantService.lastCutOffAt(), zone, tamil));
        } else if (kind == SurvivalCommand.Kind.WHY) {
            c.reply(SurvivalLogic.whyStopped(Survival.store(ctx).readRing(), now, zone, tamil));
        } else {
            c.reply(SurvivalLogic.healthReport(Survival.facts(ctx, now, zone), zone, tamil));
        }
    }
}
