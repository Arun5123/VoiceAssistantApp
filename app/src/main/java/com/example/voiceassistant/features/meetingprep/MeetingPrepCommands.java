package com.example.voiceassistant.features.meetingprep;

import java.util.Locale;
import java.util.regex.Pattern;

/** The meeting-prep phrases; each names meeting prep or "prep me for my meeting". Pure Java. */
public final class MeetingPrepCommands {
    private MeetingPrepCommands() {}

    public enum Type { ON, OFF, STATUS, NOW }

    private static final Pattern NAMED = Pattern.compile(
            "\\bmeeting (?:prep|preparation|prep alerts?|briefings?|heads[- ]?ups?)\\b|\\bprep(?:are)? me (?:before|for) (?:my |the )?(?:next |upcoming )?(?:meeting|call)s?\\b"
                    + "|\\bbrief me (?:before|for) (?:my |the )?(?:next |upcoming )?meetings?\\b");
    private static final Pattern OFF = Pattern.compile(
            "\\b(?:stop|cancel|turn off|switch off|disable|pause|no more|don't|dont)\\b");
    private static final Pattern ON = Pattern.compile("\\b(?:start|turn on|switch on|enable|resume)\\b|\\bbefore (?:my |each |every )?meetings\\b");
    private static final Pattern STATUS = Pattern.compile("^(?:is|are)\\b.*\\b(?:on|off|enabled|working)\\b");

    public static Type parse(String command) {
        if (command == null) return null;
        String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("[?.!,]+$", "").replaceAll("\\s+", " ");
        if (!NAMED.matcher(c).find()) return null;
        if (OFF.matcher(c).find()) return Type.OFF;
        if (STATUS.matcher(c).find()) return Type.STATUS;
        if (ON.matcher(c).find()) return Type.ON;
        return Type.NOW;
    }
}
