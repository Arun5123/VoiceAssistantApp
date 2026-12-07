package com.example.voiceassistant.features.guard;

import com.example.voiceassistant.features.easy.ScamGuard;
import com.example.voiceassistant.features.friend.Crisis;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The one named protected safety set: crisis reply, scam guard ("should I give my OTP"), emergency numbers, SOS and its
 * countdown, medicine reminders. These run in the first pre-router band (before any pending question) and must never be
 * trimmed by verbosity limits, hidden by usage-based ranking, muted by quiet or focus mode, or answered with "please unlock"
 * on the lock screen. Other classes ask {@link #isProtected} / {@link #isProtectedFeature} before they suppress anything. Pure.
 */
public final class SafetySet {
    private SafetySet() {}

    public enum Kind { CRISIS, CRISIS_CHECK_IN, SCAM, EMERGENCY_NUMBER, SOS }

    /** Feature ids that belong to the set (their replies and reminders are exempt from every suppression rule). */
    public static final Set<String> FEATURE_IDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList("safety_sos", "meds", "friend_crisis", "safety_guard")));

    private static final Pattern EMERGENCY_NUMBER = Pattern.compile(
            "^(?:what(?:'s| is| are)|tell me|give me|say|read|show me|which is|what's)? ?(?:the )?(?:emergency|police|ambulance|fire(?: service| brigade)?|women(?:'s)?|child|cyber ?crime|disaster) (?:helpline )?(?:phone )?numbers?(?: please)?$"
                    + "|^(?:what|which) (?:number|no) (?:do i|should i|to) (?:call|dial)(?: for| in)? (?:an? )?(?:emergency|police|ambulance|fire)$"
                    + "|^(?:number|numbers) (?:for|of) (?:an? |the )?(?:ambulance|police|emergency|fire brigade)$"
                    + "|^(?:அவசர|ஆம்புலன்ஸ்|போலீஸ்|காவல்)\\s?(?:எண்|நம்பர்|போன் நம்பர்)(?:\\s?என்ன)?$"
                    + "|^(?:emergency|ambulance|police) number (?:enna|sollu)$");

    /** The kind of safety phrase this is, or null. {@code original} is the words as spoken (may be null). */
    public static Kind classify(String english, String original) {
        Crisis.Grade g = Crisis.grade(english, original);
        if (g == Crisis.Grade.CLEAR) return Kind.CRISIS;
        if (g == Crisis.Grade.CHECK_IN) return Kind.CRISIS_CHECK_IN;
        if (ScamGuard.spokenKind(english, original) != null) return Kind.SCAM;
        if (isEmergencyNumber(english) || isEmergencyNumber(original)) return Kind.EMERGENCY_NUMBER;
        if (english != null && com.example.voiceassistant.features.safety.SafetyText.isSosCommand(english)) return Kind.SOS;
        return null;
    }

    static boolean isEmergencyNumber(String text) {
        if (text == null) return false;
        String t = text.toLowerCase(Locale.ROOT).replaceAll("[.!?,]", "").trim();
        return !t.isEmpty() && EMERGENCY_NUMBER.matcher(t).find();
    }

    public static boolean isProtected(String english, String original) {
        return classify(english, original) != null;
    }

    public static boolean isProtectedFeature(String featureId) {
        return featureId != null && FEATURE_IDS.contains(featureId);
    }
}
