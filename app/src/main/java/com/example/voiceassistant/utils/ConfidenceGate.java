package com.example.voiceassistant.utils;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * When to ask "Did you say '...'?" before acting: the recogniser was unsure of what it heard
 * (it reported a low confidence for its best guess) and the command does something hard to undo
 * (send, call, pay, delete, cancel, reject a call, turn off something that protects the user).
 * Informational commands, harmless toggles that are undone in a second (torch, Wi-Fi, Bluetooth,
 * volume, brightness, music), and recognisers that don't report confidence at all, run as before.
 */
public final class ConfidenceGate {
    private ConfidenceGate() {}

    /** No confidence known: typed commands, partial results, recognisers that don't score. */
    public static final float UNKNOWN = -1f;
    /** Below this the best guess counts as unsure (Google's recogniser gives ~0.85-0.95 for clear speech). */
    static final float LOW = 0.6f;

    /** Questions are informational: "how do I delete an app" is not a delete. */
    private static final Pattern QUESTION = Pattern.compile(
            "^(?:what|what's|whats|how|why|when|where|who|whom|whose|which|is|are|was|were|does|do|did|"
                    + "has|have|tell me (?:about|how|what|why))\\b");
    /** Reading or checking messages is safe; writing one is not. */
    private static final Pattern READ_ONLY = Pattern.compile(
            "^(?:read|check|show|list|any|open my|do i have|have i got)\\b");
    private static final Pattern RISKY_ACTION = Pattern.compile("\\b(?:send|forward|reply|call|dial|ring|phone|"
            + "pay|payment|transfer|cancel|delete|remove|erase|wipe|clear|uninstall|reject|decline|hang up|cut the call|"
            + "end the call|block|shut down|shutdown|power off|restart|reboot)\\b");
    /** Turning something off is only risky when the thing protects the user: an alarm, call screening, a lock. */
    private static final Pattern TURN_OFF = Pattern.compile("\\b(?:turn off|switch off|turn it off|disable|deactivate|stop)\\b|\\boff$");
    private static final Pattern PROTECTIVE = Pattern.compile("\\b(?:alarms?|reminders?|call screening|screening|"
            + "call assistant|auto ?(?:decline|reject|reply)|voice lock|app lock|lock|vault|sos|emergency|"
            + "check ?ins?|medicine|tablet|driving mode)\\b");
    /** Writing a message: risky unless it's a request to read them (see READ_ONLY). */
    private static final Pattern MESSAGE = Pattern.compile("\\b(?:message|msg|text|sms|whatsapp|email|mail)\\b");
    /** Tamil and Tanglish: send, call, delete, reject/cut, turn off, money. */
    private static final Pattern RISKY_OTHER = Pattern.compile("அனுப்பு|அழை|கால்|அழி|நீக்கு|டெலீட்|நிராகரி|கட் பண்ணு|ரத்து|"
            + "பணம்|anuppu|anupu|azhai|delete pannu|cut pannu|panam");

    /** The best guess's confidence, or {@link #UNKNOWN} when the recogniser didn't report any (all -1 or 0). */
    public static float topScore(float[] scores) {
        return scoreAt(scores, 0);
    }

    /** The confidence of hypothesis {@code i}, or {@link #UNKNOWN} when none were reported. */
    public static float scoreAt(float[] scores, int i) {
        if (!reported(scores) || i < 0 || i >= scores.length) return UNKNOWN;
        return Math.max(0f, scores[i]);
    }

    /** Scores were really reported: not missing, and not all "unknown" (-1) or 0. */
    static boolean reported(float[] scores) {
        if (scores == null) return false;
        for (float s : scores) if (s > 0f) return true;
        return false;
    }

    /** A reported confidence that is too low to act on a risky command without asking. */
    public static boolean isLow(float confidence) {
        return confidence >= 0f && confidence < LOW;
    }

    /** A command that sends, calls, pays, deletes, rejects or turns something off. */
    public static boolean isRisky(String command) {
        if (command == null) return false;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("[.,!?]", "");
        if (c.isEmpty() || QUESTION.matcher(c).find()) return false;
        if (RISKY_ACTION.matcher(c).find() || RISKY_OTHER.matcher(c).find()) return true;
        if (TURN_OFF.matcher(c).find() && PROTECTIVE.matcher(c).find()) return true;
        return MESSAGE.matcher(c).find() && !READ_ONLY.matcher(c).find();
    }

    /** Ask "Did you say ...?" first. */
    public static boolean shouldConfirm(float confidence, String command) {
        return isLow(confidence) && isRisky(command);
    }
}
