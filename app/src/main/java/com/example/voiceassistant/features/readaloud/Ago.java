package com.example.voiceassistant.features.readaloud;

/** "just now", "5 minutes ago", "2 hours ago", "yesterday". Pure. */
final class Ago {
    private Ago() {}

    static String say(long time, long now, boolean tamil) {
        if (time <= 0 || time > now + 60_000L) return "";
        long min = (now - time) / 60_000L;
        if (min < 1) return tamil ? "இப்போது" : "just now";
        if (min < 60) return tamil ? min + " நிமிடம் முன்பு" : (min == 1 ? "a minute ago" : min + " minutes ago");
        long h = min / 60;
        if (h < 24) return tamil ? h + " மணி நேரம் முன்பு" : (h == 1 ? "an hour ago" : h + " hours ago");
        long d = h / 24;
        if (d == 1) return tamil ? "நேற்று" : "yesterday";
        return tamil ? d + " நாட்கள் முன்பு" : d + " days ago";
    }
}
