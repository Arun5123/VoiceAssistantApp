package com.example.voiceassistant.features.callanswer;

/**
 * The owner-facing line about the last call Jarvis answered (Settings > Calls). Plain words only; the developer line
 * ("answered=ok speakerOn=ok ...") stays behind the "Show details" tap. Pure, so it is tested on the JVM.
 */
final class LastCallText {
    private LastCallText() {}

    /** "Last answered call: Ravi, 5 minutes ago. They left a message." or the "hasn't answered yet" line. */
    static String summary(String who, long at, long now, boolean heard, String said, String diag, boolean tamil) {
        boolean none = at <= 0 && (diag == null || diag.trim().isEmpty());
        if (none) return tamil ? "இன்னும் எந்த அழைப்புக்கும் Jarvis பதில் சொல்லவில்லை." : "Jarvis hasn't answered a call yet.";
        String name = who == null || who.trim().isEmpty() ? (tamil ? "தெரியாத எண்" : "an unknown number") : who.trim();
        StringBuilder sb = new StringBuilder(tamil ? "கடைசி அழைப்பு: " : "Last answered call: ").append(name);
        String ago = ago(at, now, tamil);
        if (!ago.isEmpty()) sb.append(", ").append(ago);
        sb.append(". ");
        if (said != null && !said.trim().isEmpty()) sb.append(tamil ? "அவர்கள் செய்தி சொன்னார்கள்." : "They left a message.");
        else if (heard) sb.append(tamil ? "அவர்கள் பேசினார்கள், ஆனால் வார்த்தைகள் புரியவில்லை." : "They spoke, but no words were caught.");
        else sb.append(tamil ? "அவர்கள் எதுவும் சொல்லவில்லை." : "They didn't say anything.");
        return sb.toString();
    }

    static boolean hasDetails(String diag) {
        return diag != null && !diag.trim().isEmpty();
    }

    static String ago(long at, long now, boolean tamil) {
        if (at <= 0 || now < at) return "";
        long min = (now - at) / 60_000L;
        if (min < 1) return tamil ? "இப்போது" : "just now";
        if (min < 60) return tamil ? min + " நிமிடங்களுக்கு முன்" : min + (min == 1 ? " minute ago" : " minutes ago");
        long h = min / 60;
        if (h < 24) return tamil ? h + " மணி நேரத்துக்கு முன்" : h + (h == 1 ? " hour ago" : " hours ago");
        long d = h / 24;
        return tamil ? d + " நாட்களுக்கு முன்" : d + (d == 1 ? " day ago" : " days ago");
    }
}
