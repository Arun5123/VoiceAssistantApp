package com.example.voiceassistant.utils;

/**
 * Decides which of the speech recogniser's other hypotheses are worth a second look when its
 * best guess makes no sense as a command ("cool ravi" for "call ravi").
 */
public final class Hypotheses {
    private Hypotheses() {}

    /**
     * Whether an alternative is close enough in the recogniser's confidence to be considered.
     * Scores of 0 or less mean "not reported" (many recognisers only score the best guess).
     */
    public static boolean closeEnough(float best, float alternative) {
        if (best <= 0f) return true;
        if (alternative <= 0f) return best < 0.85f;
        return best < 0.5f || alternative >= 0.8f * best;
    }

    /** The confidence at index i, or 0 when not reported. */
    public static float score(float[] scores, int i) {
        return scores == null || i < 0 || i >= scores.length ? 0f : scores[i];
    }

    /** How many words must be inserted, removed or replaced to turn one phrase into the other. */
    public static int wordDistance(String a, String b) {
        String[] x = words(a);
        String[] y = words(b);
        int[] previous = new int[y.length + 1];
        int[] current = new int[y.length + 1];
        for (int j = 0; j <= y.length; j++) previous[j] = j;
        for (int i = 1; i <= x.length; i++) {
            current[0] = i;
            for (int j = 1; j <= y.length; j++) {
                int replace = previous[j - 1] + (x[i - 1].equals(y[j - 1]) ? 0 : 1);
                current[j] = Math.min(replace, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[y.length];
    }

    private static String[] words(String s) {
        String t = s == null ? "" : s.trim().toLowerCase(java.util.Locale.ROOT);
        return t.isEmpty() ? new String[0] : t.split("\\s+");
    }
}
