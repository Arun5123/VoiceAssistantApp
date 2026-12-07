package com.example.voiceassistant.features.guard;

/**
 * Marks a reply as part of the protected safety set while it is being said (decision 11). The call-scoped flag in
 * SpeechProcessor covered only the router's own call; the crisis reply after a check-in "yes", the dialer line and the
 * scam dialer offer are said later, from a pending question. Every safety flow says its lines inside {@link #run}, and
 * SpeechProcessor treats a reply said (or a question asked) while {@link #active} as a safety reply: no tone, no
 * "speak simply" trimming, and the question's answer goes back to the safety flow first. Pure, one flag per thread.
 */
public final class SafetyMark {
    private SafetyMark() {}

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** Runs the lines of a safety flow with the mark on. Nested calls are fine. */
    public static void run(Runnable r) {
        int[] d = DEPTH.get();
        d[0]++;
        try {
            r.run();
        } finally {
            d[0]--;
        }
    }

    /** True while a safety flow is saying something on this thread. */
    public static boolean active() {
        return DEPTH.get()[0] > 0;
    }

    /** {@link #run} for a step that answers whether it took the words. */
    public static boolean call(java.util.function.BooleanSupplier r) {
        boolean[] out = new boolean[1];
        run(() -> out[0] = r.getAsBoolean());
        return out[0];
    }

    /**
     * A safety flow's answer handler with the mark on while it runs, however it is reached (the safety pre-router or an
     * ordinary pending dispatch), so its next line ("Shall I bring up 1 4 4 1 6 on the dialer?") is never trimmed.
     */
    public static com.example.voiceassistant.utils.Conversation.Reply reply(com.example.voiceassistant.utils.Conversation.Reply r) {
        return text -> call(() -> r.handle(text));
    }
}
