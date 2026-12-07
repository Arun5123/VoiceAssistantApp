package com.example.voiceassistant.features.survival;

import java.util.regex.Pattern;

/**
 * Anchored phrases for the survival feature (English after translation, plus a few spoken Tamil in
 * English letters).
 * <ul>
 *   <li>LISTENING: "are you listening", "is Jarvis listening", "is the wake word working"</li>
 *   <li>HEALTH: "Jarvis health check", "run a health check", "check yourself"</li>
 *   <li>WHY: "why did you stop listening", "why were you not listening", "when did you stop", "what killed you"</li>
 *   <li>WHY_MAYBE: the bare "why did you stop", "why are you not answering", "why are you silent": a cut-off
 *       or missed reply as often as a stopped service</li>
 * </ul>
 * "Phone health check" and "how's my phone" stay with the phone-health feature.
 */
public final class SurvivalCommand {
    /** WHY_MAYBE: the bare "why did you stop" / "not answering" / "silent", which often mean a cut-off reply. */
    public enum Kind { LISTENING, HEALTH, WHY, WHY_MAYBE }

    private SurvivalCommand() {}

    private static final Pattern LISTENING = Pattern.compile(
            "^(?:hey |ok |okay )?(?:jarvis )?(?:are you|r u|is jarvis|is the assistant) (?:still |even |actually )?(?:listening|awake|alive)(?: right now| now| to me| for me)?(?: jarvis)?$"
                    + "|^(?:is|are) (?:the |my )?(?:hey jarvis|wake ?word|wake word detection|hot ?word) (?:still )?(?:on|working|active|listening|running)(?: right now| now)?$"
                    + "|^(?:jarvis )?(?:ketkutha|kekkutha|kekkudha|ketkudha|nee kekkiriya|nee ketkiriya|nee kekkiriyaa)$");

    private static final Pattern HEALTH = Pattern.compile(
            "^(?:hey |ok |okay )?(?:jarvis )?(?:run |do |give me |start )?(?:a |an |the )?(?:jarvis |assistant |your |jarvis's )?(?:health check|health report|self check|self diagnostics?|diagnostics?|service health|status report)(?: please)?(?: jarvis| of jarvis| on yourself)?$"
                    + "|^(?:check|test|diagnose) (?:yourself|jarvis|the assistant|your health)(?: please)?$"
                    + "|^(?:how are you doing technically|how healthy are you)$");

    /** Said about a reply as often as about the service: answered by {@link SurvivalLogic#whyMaybe}. */
    private static final Pattern WHY_MAYBE = Pattern.compile(
            "^(?:jarvis )?why (?:did|do|have|were|are|was|had) (?:you|jarvis|the assistant) (?:just |suddenly |even )?(?:stop|stopped|quit|not responding|not answering|silent|so quiet|quiet)(?: just now| again)*$");

    private static final Pattern WHY = Pattern.compile(
            "^(?:jarvis )?why (?:did|do|have|were|are|was|had) (?:you|jarvis|the assistant) (?:just |suddenly |even )?(?:stop|stopped|stop listening|stopped listening|stop working|stopped working|go off|went off|turn off|turned off|die|died|quit|shut down|shut off|not listening|not working|not responding|not answering|off|offline|deaf|silent)(?: for a while| earlier| today| yesterday| just now| last night| this morning| again)*$"
                    + "|^(?:jarvis )?(?:when|what time) did you (?:stop|stopped|go off|die|quit)(?: listening| working)?$"
                    + "|^(?:what|who) (?:killed|stopped|closed) (?:you|jarvis|the assistant)$"
                    + "|^(?:jarvis )?what happened to you(?: earlier| today| last night| yesterday)?$"
                    + "|^(?:jarvis )?(?:yen|yean|en) (?:nirutha|niruthina|ninna|ninnu|ninnuta|nindrai)(?:ya|ye)?$");

    /** Null when the phrase isn't one of ours. */
    public static Kind parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(java.util.Locale.ROOT).replace("’", "'").replaceAll("[?!.,]", " ").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) return null;
        if (LISTENING.matcher(c).matches()) return Kind.LISTENING;
        if (HEALTH.matcher(c).matches()) return Kind.HEALTH;
        if (WHY_MAYBE.matcher(c).matches()) return Kind.WHY_MAYBE;
        if (WHY.matcher(c).matches()) return Kind.WHY;
        return null;
    }
}
