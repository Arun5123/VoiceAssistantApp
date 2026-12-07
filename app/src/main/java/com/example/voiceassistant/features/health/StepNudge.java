package com.example.voiceassistant.features.health;

import android.content.Context;

import com.example.voiceassistant.features.api.Jarvis;

import java.time.LocalDate;
import java.util.function.BiConsumer;

/**
 * The 6:50 PM step check: under 60% of the goal → "You're at 4,200 steps today. A 40 minute walk
 * would get you to your 8,000 goal. Fancy a walk now?"; on Sundays the week's summary comes first.
 * Notification instead when Jarvis can't talk now.
 */
final class StepNudge {
    private StepNudge() {}

    static void evening(Context ctx, StepLedger ledger, int goal, boolean sunday, BiConsumer<String, String> fallback) {
        boolean tamil = Jarvis.tamil(ctx);
        long today = LocalDate.now().toEpochDay();
        long steps = ledger.today();
        boolean nudge = !ledger.partial() && StepGoal.shouldNudge(steps, goal);
        String week = sunday ? StepGoal.weekText(StepGoal.week(HealthStore.stepHistory(ctx), today, goal), today, goal, tamil) : null;
        if (!nudge && week == null) return;
        String text = (week == null ? "" : week + " ") + (nudge ? StepGoal.nudge(steps, goal, tamil) : "");
        boolean talking = Jarvis.converse(c -> {
            if (!nudge) {
                c.reply(text);
                return;
            }
            c.ask(text + c.t(" இப்போது ஒரு நடை போகலாமா?", " Fancy a walk now?"), reply -> {
                String r = reply == null ? "" : reply.toLowerCase(java.util.Locale.ROOT);
                if (c.isYes(r) || r.matches(".*\\b(?:going|let's go|lets go|i'll go|will go|on my way)\\b.*")) {
                    c.reply(c.t("அருமை, நன்றாக நடந்து வாருங்கள்! நான் எண்ணிக்கொண்டிருக்கிறேன்.", "Lovely, enjoy the walk! I'll keep counting."));
                } else if (c.isNo(r) || r.matches(".*\\b(?:tired|later|tomorrow|busy|not today)\\b.*")) {
                    c.reply(c.t("சரி, நாளை பார்க்கலாம்.", "Okay, maybe tomorrow then."));
                } else {
                    return false;
                }
                return true;
            });
        });
        if (!talking) fallback.accept(tamil ? "நடை நினைவூட்டல்" : (nudge ? "Time for a walk?" : "Your week in steps"), text.trim());
    }
}
