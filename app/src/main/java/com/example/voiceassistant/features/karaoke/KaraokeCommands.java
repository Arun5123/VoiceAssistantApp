package com.example.voiceassistant.features.karaoke;

import java.util.regex.Pattern;

/** Pure parse of the karaoke voice commands (English, lower-case, punctuation stripped). */
public final class KaraokeCommands {
    private KaraokeCommands() {
    }

    public enum Kind { DOWNLOAD_MODEL, STATUS, CLEAR_CACHE, MAKE_COPY }

    private static final Pattern DOWNLOAD = Pattern.compile(
            "^(?:please )?(?:download|get|install) (?:the )?(?:ai )?karaoke (?:model|engine)$");
    private static final Pattern STATUS = Pattern.compile("^(?:karaoke status|status of (?:the )?karaoke|is (?:the )?karaoke (?:model )?ready)$");
    private static final Pattern CLEAR = Pattern.compile(
            "^(?:please )?(?:clear|delete|empty|clean) (?:the |my )?karaoke (?:cache|copies|files)$");
    private static final Pattern MAKE = Pattern.compile(
            "^(?:please )?(?:make|create|prepare) (?:a |the )?(?:ai |quick )?karaoke (?:version|copy) (?:of|for) (?:this|the current) (?:song|track)$"
            + "|^(?:please )?(?:make|create|prepare) (?:a |the )?(?:ai |quick )?karaoke (?:version|copy)$");

    public static Kind parse(String command) {
        String c = command == null ? "" : command.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        if (DOWNLOAD.matcher(c).matches()) return Kind.DOWNLOAD_MODEL;
        if (STATUS.matcher(c).matches()) return Kind.STATUS;
        if (CLEAR.matcher(c).matches()) return Kind.CLEAR_CACHE;
        if (MAKE.matcher(c).matches()) return Kind.MAKE_COPY;
        return null;
    }

    /** True when the command asks for the AI version specifically. */
    public static boolean wantsAi(String command) {
        return command != null && command.toLowerCase(java.util.Locale.ROOT).contains("ai karaoke");
    }
}
