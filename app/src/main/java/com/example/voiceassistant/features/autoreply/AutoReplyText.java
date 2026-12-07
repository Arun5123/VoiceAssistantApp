package com.example.voiceassistant.features.autoreply;

/**
 * The words an auto-reply sends: the user's own text when they set one ("change the auto reply
 * message to ..."), else a short human line for what they're doing, in English or Tamil.
 */
final class AutoReplyText {
    private AutoReplyText() {}

    /**
     * @param custom    the user's own text, or "" / null for the default
     * @param state     "driving", "busy", "meeting", "class", "call"
     * @param untilWords "4 PM" when the user said an end time for busy, else ""
     */
    static String text(String custom, String state, boolean tamil, String untilWords) {
        if (custom != null && !custom.trim().isEmpty()) return custom.trim();
        boolean until = untilWords != null && !untilWords.isEmpty() && !"driving".equals(state);
        if (tamil) {
            String core;
            switch (state == null ? "" : state) {
                case "driving": core = "வண்டி ஓட்டிக்கொண்டிருக்கிறேன்"; break;
                case "meeting": core = "மீட்டிங்கில் இருக்கிறேன்"; break;
                case "class": core = "வகுப்பில் இருக்கிறேன்"; break;
                case "call": core = "ஒரு அழைப்பில் இருக்கிறேன்"; break;
                default: core = until ? "பிஸியாக இருக்கிறேன்" : "இப்போது கொஞ்சம் பிஸியாக இருக்கிறேன்"; break;
            }
            return "நான் " + (until ? untilWords + " வரை " : "") + core + ", பிறகு அழைக்கிறேன்.";
        }
        String doing;
        switch (state == null ? "" : state) {
            case "driving": return "I'm driving, will call you back.";
            case "meeting": doing = "I'm in a meeting"; break;
            case "class": doing = "I'm in a class"; break;
            case "call": doing = "I'm on a call"; break;
            default: doing = until ? "I'm busy" : "I'm busy right now"; break;
        }
        if (until) doing += " until " + untilWords;
        return doing + ", will call you back.";
    }

    /** "while you're driving" / "நீங்கள் வண்டி ஓட்டும்போது", for the confirmation question. */
    static String whileWords(String state, boolean tamil) {
        switch (state == null ? "" : state) {
            case "driving": return tamil ? "நீங்கள் வண்டி ஓட்டும்போது" : "while you're driving";
            case "meeting": return tamil ? "நீங்கள் மீட்டிங்கில் இருக்கும்போது" : "while you're in the meeting";
            case "class": return tamil ? "நீங்கள் வகுப்பில் இருக்கும்போது" : "while you're in class";
            case "call": return tamil ? "நீங்கள் அழைப்பில் இருக்கும்போது" : "while you're on the call";
            default: return tamil ? "நீங்கள் பிஸியாக இருக்கும்போது" : "while you're busy";
        }
    }
}
