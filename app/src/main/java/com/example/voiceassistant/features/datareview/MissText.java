package com.example.voiceassistant.features.datareview;

import java.util.List;
import java.util.Locale;

/**
 * Batch 12 (decision 16.2): what Jarvis says after a miss, instead of a nonsense web answer for a command-shaped sentence.
 * The router decides when (see NEEDS-owner.md: only for sentences that are not questions); this class only words it. Pure.
 */
public final class MissText {
    private MissText() {}

    /** Below this the nearest intent is not worth suggesting. */
    public static final double SUGGEST_MIN = 0.55;

    /**
     * "I can't do that, but I can call someone. Say: call Ravi." when the nearest intent is close enough, else "I didn't get
     * that. What did you want me to do?". {@code nearest} as from UnderstandData.nearest ("call ravi=0.61").
     */
    public static String afterMiss(List<String> nearest, boolean tamil) {
        String best = null;
        if (nearest != null && !nearest.isEmpty()) {
            String n = nearest.get(0);
            int eq = n.lastIndexOf('=');
            try {
                if (eq > 0 && Double.parseDouble(n.substring(eq + 1)) >= SUGGEST_MIN) best = n.substring(0, eq).trim();
            } catch (NumberFormatException ignored) {
                // no score, no suggestion
            }
        }
        if (best == null || best.isEmpty()) {
            return tamil ? "எனக்குப் புரியவில்லை. நான் என்ன செய்ய வேண்டும்? பின்னர் கற்றுக்கொடுக்க \"teach this\" என்று சொல்லுங்கள்."
                    : "I didn't get that. What did you want me to do? You can also say \"teach this\".";
        }
        String say = best.toLowerCase(Locale.ROOT);
        return tamil ? "அதை என்னால் செய்ய முடியாது, ஆனால் இதைச் செய்ய முடியும். சொல்லுங்கள்: \"" + say + "\"."
                : "I can't do that, but I can do this. Say: \"" + say + "\".";
    }
}
